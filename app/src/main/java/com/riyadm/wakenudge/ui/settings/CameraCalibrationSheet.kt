@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.riyadm.wakenudge.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.missions.camera.CameraAnalysisView
import com.riyadm.wakenudge.missions.camera.CameraCalibration
import com.riyadm.wakenudge.missions.camera.CameraCalibrationProfile
import com.riyadm.wakenudge.missions.camera.LightQuality
import com.riyadm.wakenudge.missions.sensors.CameraMotionSampler
import com.riyadm.wakenudge.missions.ui.MissionAccessibility
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Interactive Camera Detection Calibration sheet: shows live CameraX Luminance, Contrast, and Motion meters,
 * provides 1-tap Room Auto-Calibration, and lets users fine-tune detection sensitivity and photo match tolerance.
 */
@Composable
fun CameraCalibrationSheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalWakeHaptics.current
    val scheme = MaterialTheme.colorScheme
    val hasCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
    }

    val savedLight by MissionAccessibility.cameraLightThreshold.collectAsState()
    val savedMotion by MissionAccessibility.cameraMotionThreshold.collectAsState()
    val savedPhotoOffset by MissionAccessibility.photoMatchOffset.collectAsState()
    val savedAutoTorch by MissionAccessibility.cameraAutoTorch.collectAsState()

    var lightThreshold by remember(savedLight) { mutableIntStateOf(savedLight) }
    var motionThreshold by remember(savedMotion) { mutableFloatStateOf(savedMotion) }
    var photoOffset by remember(savedPhotoOffset) { mutableFloatStateOf(savedPhotoOffset) }
    var autoTorch by remember(savedAutoTorch) { mutableStateOf(savedAutoTorch) }

    val sampler = remember { CameraMotionSampler() }
    var liveLuma by remember { mutableFloatStateOf(0f) }
    var liveStdDev by remember { mutableFloatStateOf(0f) }
    var liveMotion by remember { mutableFloatStateOf(0f) }
    var autoCalibrating by remember { mutableStateOf(false) }
    var autoCalibratedDone by remember { mutableStateOf(false) }

    val samplesLuma = remember { mutableListOf<Double>() }
    val samplesStd = remember { mutableListOf<Double>() }
    val samplesMotion = remember { mutableListOf<Double>() }

    fun persist(l: Int = lightThreshold, m: Float = motionThreshold, p: Float = photoOffset, t: Boolean = autoTorch, ambient: Int = liveLuma.roundToInt()) {
        MissionAccessibility.onSaveCalibration?.invoke(l, m, p, t, ambient)
    }

    LaunchedEffect(autoCalibrating) {
        if (!autoCalibrating) return@LaunchedEffect
        samplesLuma.clear()
        samplesStd.clear()
        samplesMotion.clear()
        delay(1_150L)
        val avgLuma = if (samplesLuma.isNotEmpty()) samplesLuma.average() else liveLuma.toDouble()
        val avgStd = if (samplesStd.isNotEmpty()) samplesStd.average() else liveStdDev.toDouble()
        val avgNoise = if (samplesMotion.isNotEmpty()) samplesMotion.average() else liveMotion.toDouble()
        val profile = CameraCalibration.autoCalibrateFromRoom(avgLuma, avgStd, avgNoise)
        lightThreshold = profile.lightThreshold
        motionThreshold = profile.motionThreshold
        photoOffset = profile.photoMatchOffset
        autoTorch = profile.autoTorch
        persist(profile.lightThreshold, profile.motionThreshold, profile.photoMatchOffset, profile.autoTorch, profile.ambientLuma)
        haptics.confirm()
        autoCalibrating = false
        autoCalibratedDone = true
    }

    val lightQuality = CameraCalibration.classifyLight(liveLuma.toDouble(), lightThreshold)
    val qualityLabelRes = when (lightQuality) {
        LightQuality.TOO_DARK -> R.string.cam_cal_quality_dark
        LightQuality.DIM -> R.string.cam_cal_quality_dim
        LightQuality.OPTIMAL -> R.string.cam_cal_quality_optimal
        LightQuality.BRIGHT -> R.string.cam_cal_quality_bright
    }
    val qualityColor = when (lightQuality) {
        LightQuality.TOO_DARK -> scheme.error
        LightQuality.DIM -> scheme.tertiary
        LightQuality.OPTIMAL -> scheme.primary
        LightQuality.BRIGHT -> scheme.secondary
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.cam_cal_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.cam_cal_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )

            // Live preview & telemetry
            if (hasCamera && permissionGranted) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Black),
                ) {
                    CameraAnalysisView(
                        modifier = Modifier.fillMaxWidth().height(176.dp),
                        autoTorch = autoTorch,
                        onFrame = { image ->
                            val s = sampler.analyze(image)
                            liveLuma = s.meanLuma.toFloat()
                            liveStdDev = s.stdDev.toFloat()
                            liveMotion = s.frameDiff.toFloat()
                            if (autoCalibrating) {
                                synchronized(samplesLuma) {
                                    samplesLuma.add(s.meanLuma)
                                    samplesStd.add(s.stdDev)
                                    samplesMotion.add(s.frameDiff)
                                }
                            }
                        },
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                    ) {
                        Text(
                            text = stringResource(qualityLabelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = qualityColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }

                // Real-time meters
                Surface(shape = RoundedCornerShape(22.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TelemetryMeterRow(
                            label = stringResource(R.string.cam_cal_meter_luma),
                            valueLabel = "${liveLuma.roundToInt()} / 255",
                            progress = (liveLuma / 255f).coerceIn(0f, 1f),
                            color = qualityColor,
                        )
                        TelemetryMeterRow(
                            label = stringResource(R.string.cam_cal_meter_contrast),
                            valueLabel = "${liveStdDev.roundToInt()}",
                            progress = (liveStdDev / 80f).coerceIn(0f, 1f),
                            color = scheme.secondary,
                        )
                        TelemetryMeterRow(
                            label = stringResource(R.string.cam_cal_meter_motion),
                            valueLabel = "%.1f".format(liveMotion),
                            progress = (liveMotion / 12f).coerceIn(0f, 1f),
                            color = scheme.tertiary,
                        )
                    }
                }

                Button(
                    onClick = {
                        autoCalibratedDone = false
                        autoCalibrating = true
                    },
                    enabled = !autoCalibrating,
                    modifier = Modifier.fillMaxWidth().testTag("cam_cal_auto_btn"),
                ) {
                    Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        stringResource(
                            when {
                                autoCalibrating -> R.string.cam_cal_auto_running
                                autoCalibratedDone -> R.string.cam_cal_auto_done
                                else -> R.string.cam_cal_auto_btn
                            },
                        ),
                    )
                }
            } else if (hasCamera) {
                Surface(shape = RoundedCornerShape(22.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.cam_cal_permission_hint), style = MaterialTheme.typography.bodyMedium)
                        FilledTonalButton(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier.fillMaxWidth().testTag("cam_cal_grant_btn"),
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.cam_cal_enable_preview))
                        }
                    }
                }
            }

            // Manual sensitivity controls
            Surface(shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.cam_cal_light_threshold), style = MaterialTheme.typography.titleSmall)
                            Text("$lightThreshold", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                        }
                        Slider(
                            value = lightThreshold.toFloat(),
                            onValueChange = { v ->
                                lightThreshold = v.roundToInt()
                                persist(l = lightThreshold)
                            },
                            valueRange = CameraCalibrationProfile.MIN_LIGHT_THRESHOLD.toFloat()..CameraCalibrationProfile.MAX_LIGHT_THRESHOLD.toFloat(),
                            modifier = Modifier.testTag("cam_cal_light_slider"),
                        )
                    }

                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.cam_cal_motion_threshold), style = MaterialTheme.typography.titleSmall)
                            Text("%.1f".format(motionThreshold), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                        }
                        Slider(
                            value = motionThreshold,
                            onValueChange = { v ->
                                motionThreshold = ((v * 10f).roundToInt() / 10f)
                                persist(m = motionThreshold)
                            },
                            valueRange = CameraCalibrationProfile.MIN_MOTION_THRESHOLD..CameraCalibrationProfile.MAX_MOTION_THRESHOLD,
                            modifier = Modifier.testTag("cam_cal_motion_slider"),
                        )
                    }

                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.cam_cal_photo_tolerance), style = MaterialTheme.typography.titleSmall)
                            val pct = (photoOffset * 100).roundToInt()
                            Text(if (pct > 0) "+$pct%" else "$pct%", style = MaterialTheme.typography.labelLarge, color = scheme.primary)
                        }
                        Slider(
                            value = photoOffset,
                            onValueChange = { v ->
                                photoOffset = ((v * 100f).roundToInt() / 100f)
                                persist(p = photoOffset)
                            },
                            valueRange = CameraCalibrationProfile.MIN_PHOTO_OFFSET..CameraCalibrationProfile.MAX_PHOTO_OFFSET,
                            modifier = Modifier.testTag("cam_cal_photo_slider"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(stringResource(R.string.cam_cal_auto_torch), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(R.string.cam_cal_auto_torch_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = autoTorch,
                            onCheckedChange = { on ->
                                autoTorch = on
                                persist(t = on)
                            },
                            modifier = Modifier.testTag("cam_cal_autotorch_switch"),
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    haptics.tick()
                    lightThreshold = CameraCalibrationProfile.DEFAULT_LIGHT_THRESHOLD
                    motionThreshold = CameraCalibrationProfile.DEFAULT_MOTION_THRESHOLD
                    photoOffset = CameraCalibrationProfile.DEFAULT_PHOTO_MATCH_OFFSET
                    autoTorch = true
                    autoCalibratedDone = false
                    persist(lightThreshold, motionThreshold, photoOffset, autoTorch, -1)
                },
                modifier = Modifier.fillMaxWidth().testTag("cam_cal_reset_btn"),
            ) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.cam_cal_reset))
            }
        }
    }
}

@Composable
private fun TelemetryMeterRow(
    label: String,
    valueLabel: String,
    progress: Float,
    color: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color)
        }
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
        )
    }
}
