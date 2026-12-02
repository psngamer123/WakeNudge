package com.riyadm.wakenudge.missions.sensors

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.os.SystemClock
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.SensorsOff
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import com.riyadm.wakenudge.missions.camera.CameraAnalysisView
import com.riyadm.wakenudge.missions.ui.LocalExpectSystemDialog
import com.riyadm.wakenudge.missions.ui.MissionAccessibility
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.domain.model.MissionType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.riyadm.wakenudge.missions.FallbackReason
import com.riyadm.wakenudge.missions.MissionInfo
import com.riyadm.wakenudge.missions.ui.ReportFallback
import com.riyadm.wakenudge.missions.ui.MissionButton
import com.riyadm.wakenudge.missions.ui.MissionButtonKind
import com.riyadm.wakenudge.missions.ui.MissionNotice
import com.riyadm.wakenudge.missions.ui.MissionPrompt
import com.riyadm.wakenudge.missions.ui.MissionScaffold
import com.riyadm.wakenudge.missions.ui.PermissionGate
import com.riyadm.wakenudge.missions.ui.PulsingBadge
import com.riyadm.wakenudge.missions.ui.SensorEventsEffect
import com.riyadm.wakenudge.missions.ui.hasSensor
import com.riyadm.wakenudge.missions.ui.isPermissionGranted
import com.riyadm.wakenudge.ui.components.WavyCircularProgress
import com.riyadm.wakenudge.ui.components.rememberReduceMotion
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A big wavy ring with the running count in the middle; announced to screen readers as "n of total". */
@Composable
private fun CounterRing(count: Int, total: Int, caption: String, icon: ImageVector, iconRotation: Float = 0f, size: Dp = 248.dp) {
    val progress by animateFloatAsState((count.toFloat() / total).coerceIn(0f, 1f), WakeMotion.defaultSpatial(), label = "counterRing")
    val description = stringResource(R.string.mission_counter_description, count, total)
    Box(
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        contentAlignment = Alignment.Center,
    ) {
        WavyCircularProgress(progress, size, strokeWidth = 12.dp, amplitude = 5.dp, waves = 16)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp).graphicsLayer { rotationZ = iconRotation },
            )
            Text("$count", style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(caption, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SensorMissingNotice(type: MissionType) {
    ReportFallback(FallbackReason.UNSUPPORTED)
    MissionScaffold {
        MissionNotice(Icons.Filled.SensorsOff, stringResource(MissionInfo.titleRes(type)), stringResource(MissionInfo.unsupportedReasonRes(type)))
    }
}

/**
 * Watches the sensor a mission depends on while the screen is in front: when it has said nothing for half a minute (see
 * [SensorLiveness]) the phone cannot do the mission, and during a ring the backup mission takes over.
 */
@Composable
private fun rememberSensorLiveness(active: Boolean, gated: Boolean = false): SensorLiveness {
    val liveness = remember(gated) { SensorLiveness(gated) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var silent by remember { mutableStateOf(false) }
    LaunchedEffect(active, liveness) {
        while (active && !silent) {
            delay(1_000)
            // Time behind another app or with the screen off says nothing about the sensor: the listener is off then.
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && liveness.tick(SystemClock.elapsedRealtime())) silent = true
        }
    }
    if (silent) ReportFallback(FallbackReason.SENSOR_SILENT)
    return liveness
}

/** Shake the phone [MissionConfig.count] times; harder levels need harder shakes. */
@Composable
internal fun ShakeMission(config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val context = LocalContext.current
    if (!context.hasSensor(Sensor.TYPE_ACCELEROMETER)) return SensorMissingNotice(MissionType.SHAKE)
    val haptics = LocalWakeHaptics.current
    val reduceMotion = rememberReduceMotion()
    val scope = rememberCoroutineScope()
    val total = config.count.coerceAtLeast(1)
    var shakes by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var mechanicalWarning by remember { mutableStateOf(false) }
    val detector = remember(config.difficulty) { ShakeDetector.forDifficulty(config.difficulty) }
    val wobble = remember { Animatable(0f) }
    val liveness = rememberSensorLiveness(active = !finished)

    SensorEventsEffect(Sensor.TYPE_ACCELEROMETER, enabled = !finished) { event ->
        liveness.onReading()
        val (x, y, z) = event.values
        // Any real movement shows the user is awake and trying, even if it is too gentle to count yet.
        if (abs(sqrt(x * x + y * y + z * z) - STANDARD_GRAVITY) > MOVEMENT_THRESHOLD_MS2) onInteraction()
        val counted = detector.onSample(event.timestamp, x, y, z)
        mechanicalWarning = detector.mechanicalRejected
        if (counted) {
            shakes++
            onInteraction()
            if (shakes >= total) {
                haptics.confirm()
                finished = true
            } else {
                haptics.tick()
            }
            if (!reduceMotion) scope.launch {
                wobble.snapTo(if (shakes % 2 == 0) 16f else -16f)
                wobble.animateTo(0f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium))
            }
        }
    }
    LaunchedEffect(finished) {
        if (finished) {
            delay(450)
            onComplete()
        }
    }

    MissionScaffold(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        MissionPrompt(stringResource(R.string.mission_shake_prompt), body = stringResource(R.string.mission_shake_hint))
        CounterRing(shakes.coerceAtMost(total), total, pluralStringResource(R.plurals.mission_shake_caption, total, total), Icons.Filled.Vibration, wobble.value)
        AntiCheatBanner(visible = mechanicalWarning && !finished, text = stringResource(R.string.mission_anticheat_mechanical))
    }
}

private val TrackerSaver = listSaver<StepCounterTracker, Float>(save = { it.toSaved() }, restore = { StepCounterTracker.restore(it) })

/**
 * Walk [MissionConfig.count] steps. Uses the hardware step counter when the phone has one and the user allowed
 * activity recognition; otherwise the step detector, and finally a pure-accelerometer pedometer that needs no
 * permission. The user can pick the motion sensor right away instead of granting the permission.
 */
@Composable
internal fun StepsMission(config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val context = LocalContext.current
    val hasCounter = context.hasSensor(Sensor.TYPE_STEP_COUNTER)
    val hasDetector = context.hasSensor(Sensor.TYPE_STEP_DETECTOR)
    val hasAccelerometer = context.hasSensor(Sensor.TYPE_ACCELEROMETER)
    val permission = MissionInfo.requiredPermission(MissionType.STEPS)
    var preferAccelerometer by rememberSaveable { mutableStateOf(false) }

    if (permission != null && (hasCounter || hasDetector) && !preferAccelerometer) {
        PermissionGate(
            permission = permission,
            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
            title = stringResource(R.string.mission_steps_permission_title),
            rationale = stringResource(R.string.mission_steps_permission_rationale),
            extraActions = {
                if (hasAccelerometer) {
                    MissionButton(
                        stringResource(R.string.mission_steps_use_motion),
                        { preferAccelerometer = true },
                        Modifier.fillMaxWidth(),
                        kind = MissionButtonKind.Tonal,
                    )
                }
            },
        ) {
            StepsCounting(StepSensorAvailability(hasCounter, hasDetector, hasAccelerometer, permissionGranted = true), config, onInteraction, onComplete)
        }
    } else {
        val granted = permission == null || isPermissionGranted(context, permission)
        StepsCounting(StepSensorAvailability(hasCounter, hasDetector, hasAccelerometer, granted, preferAccelerometer), config, onInteraction, onComplete)
    }
}

@Composable
private fun StepsCounting(availability: StepSensorAvailability, config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val source = availability.choose()
    if (source == StepSource.NONE) return SensorMissingNotice(MissionType.STEPS)
    val context = LocalContext.current
    val haptics = LocalWakeHaptics.current
    val expectSystemDialog = LocalExpectSystemDialog.current
    val strictBed by MissionAccessibility.strictBedAntiCheat.collectAsState()
    val defaultCameraAssist by MissionAccessibility.cameraAssistAntiCheat.collectAsState()
    val camLightThreshold by MissionAccessibility.cameraLightThreshold.collectAsState()
    val camMotionThreshold by MissionAccessibility.cameraMotionThreshold.collectAsState()
    val camAutoTorch by MissionAccessibility.cameraAutoTorch.collectAsState()
    val hasCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var cameraAssist by rememberSaveable { mutableStateOf(defaultCameraAssist && hasCamera) }
    var cameraPermissionGranted by remember { mutableStateOf(isPermissionGranted(context, Manifest.permission.CAMERA)) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraPermissionGranted = granted
        cameraAssist = granted
    }
    val total = config.count.coerceAtLeast(1)
    val tracker = rememberSaveable(saver = TrackerSaver) { StepCounterTracker() }
    var steps by rememberSaveable { mutableIntStateOf(tracker.steps) }
    var finished by rememberSaveable { mutableStateOf(false) }
    var mechanicalWarning by remember { mutableStateOf(false) }
    var burstWarning by remember { mutableStateOf(false) }
    val accelerometerPedometer = remember { StepDetector() }
    val bedGuard = remember { BedPostureGuard() }
    val cameraSampler = remember { CameraMotionSampler() }
    var guardStatus by remember { mutableStateOf(BedGuardStatus.OK) }
    var liveLuma by remember { mutableIntStateOf(0) }
    var liveMotion by remember { mutableStateOf(0f) }
    LaunchedEffect(camLightThreshold, camMotionThreshold) {
        bedGuard.updateCalibration(camLightThreshold, camMotionThreshold)
    }
    val cameraActive = cameraAssist && hasCamera && cameraPermissionGranted && !finished
    // A step sensor only speaks while someone walks, so it is judged only while the phone moves.
    val gated = source != StepSource.ACCELEROMETER && availability.hasAccelerometer
    val liveness = rememberSensorLiveness(active = !finished, gated = gated)

    fun refreshGuard(): Boolean {
        val st = bedGuard.status(strictPosture = strictBed, cameraAssistActive = cameraActive, nowMs = SystemClock.elapsedRealtime())
        guardStatus = st
        return st == BedGuardStatus.OK
    }

    fun update(newSteps: Int) {
        liveness.onReading()
        if (newSteps == steps || finished) return
        steps = newSteps
        onInteraction()
        if (steps >= total) {
            haptics.confirm()
            finished = true
        } else {
            haptics.tick()
        }
    }

    SensorEventsEffect(Sensor.TYPE_PROXIMITY, enabled = !finished, samplingPeriodUs = SensorManager.SENSOR_DELAY_NORMAL) { event ->
        bedGuard.onProximity(event.values[0], event.sensor.maximumRange)
        refreshGuard()
    }
    SensorEventsEffect(Sensor.TYPE_STEP_COUNTER, enabled = source == StepSource.COUNTER && !finished, samplingPeriodUs = SensorManager.SENSOR_DELAY_UI) {
        val allowed = refreshGuard()
        val updated = tracker.onCounter(it.values[0], SystemClock.elapsedRealtime(), allowCredit = allowed)
        burstWarning = tracker.burstClamped
        update(updated)
    }
    SensorEventsEffect(Sensor.TYPE_STEP_DETECTOR, enabled = source == StepSource.DETECTOR && !finished, samplingPeriodUs = SensorManager.SENSOR_DELAY_UI) {
        val allowed = refreshGuard()
        val updated = tracker.onDetectorStep(SystemClock.elapsedRealtime(), allowCredit = allowed)
        burstWarning = tracker.burstClamped
        update(updated)
    }
    SensorEventsEffect(Sensor.TYPE_ACCELEROMETER, enabled = availability.hasAccelerometer && source != StepSource.ACCELEROMETER && !finished) { event ->
        val (x, y, z) = event.values
        bedGuard.onAccelerometer(x, y, z)
        refreshGuard()
        if (abs(sqrt(x * x + y * y + z * z) - STANDARD_GRAVITY) > MOVEMENT_THRESHOLD_MS2) liveness.onMotion(SystemClock.elapsedRealtime())
    }
    SensorEventsEffect(Sensor.TYPE_ACCELEROMETER, enabled = source == StepSource.ACCELEROMETER && !finished) { event ->
        liveness.onReading()
        val (x, y, z) = event.values
        bedGuard.onAccelerometer(x, y, z)
        val allowed = refreshGuard()
        val credited = accelerometerPedometer.onSample(event.timestamp, x, y, z)
        mechanicalWarning = accelerometerPedometer.mechanicalRejected
        if (credited > 0 && allowed) update(tracker.add(credited.coerceAtMost(2)))
    }
    LaunchedEffect(finished) {
        if (finished) {
            delay(450)
            onComplete()
        }
    }

    MissionScaffold(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionPrompt(
            pluralStringResource(R.plurals.mission_steps_prompt, total, total),
            body = stringResource(
                when (source) {
                    StepSource.COUNTER -> R.string.mission_steps_source_counter
                    StepSource.DETECTOR -> R.string.mission_steps_source_detector
                    else -> R.string.mission_steps_source_motion
                },
            ),
        )
        CounterRing(steps.coerceAtMost(total), total, pluralStringResource(R.plurals.mission_steps_caption, total, total), Icons.AutoMirrored.Filled.DirectionsWalk, size = 220.dp)
        PostureAntiCheatCard(
            status = guardStatus,
            strictEnabled = strictBed,
            cameraActive = cameraActive,
            hasCamera = hasCamera,
            autoTorch = camAutoTorch,
            telemetryText = if (cameraActive) stringResource(R.string.cam_cal_sensor_telemetry, liveLuma, liveMotion) else null,
            onToggleCamera = {
                if (!cameraAssist) {
                    if (isPermissionGranted(context, Manifest.permission.CAMERA)) {
                        cameraPermissionGranted = true
                        bedGuard.resetCamera(SystemClock.elapsedRealtime())
                        cameraAssist = true
                    } else {
                        expectSystemDialog()
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                } else {
                    cameraAssist = false
                    refreshGuard()
                }
            },
            onCameraFrame = { image ->
                val sample = cameraSampler.analyze(image)
                liveLuma = sample.meanLuma.toInt()
                liveMotion = sample.frameDiff.toFloat()
                bedGuard.onCameraSample(SystemClock.elapsedRealtime(), sample.meanLuma, sample.stdDev, sample.frameDiff)
            },
        )
        AntiCheatBanner(
            visible = (mechanicalWarning || burstWarning) && !finished,
            text = stringResource(if (burstWarning) R.string.mission_anticheat_step_burst else R.string.mission_anticheat_mechanical),
        )
    }
}

/**
 * Do [MissionConfig.count] squats with the phone held against the chest or in both hands. The accelerometer cannot
 * see your legs, so the screen coaches the rhythm (down, then up) and shows when the "down" part was registered.
 */
@Composable
internal fun SquatsMission(config: MissionConfig, onInteraction: () -> Unit, onComplete: () -> Unit) {
    val context = LocalContext.current
    if (!context.hasSensor(Sensor.TYPE_ACCELEROMETER)) return SensorMissingNotice(MissionType.SQUATS)
    val haptics = LocalWakeHaptics.current
    val reduceMotion = rememberReduceMotion()
    val expectSystemDialog = LocalExpectSystemDialog.current
    val strictBed by MissionAccessibility.strictBedAntiCheat.collectAsState()
    val defaultCameraAssist by MissionAccessibility.cameraAssistAntiCheat.collectAsState()
    val camLightThreshold by MissionAccessibility.cameraLightThreshold.collectAsState()
    val camMotionThreshold by MissionAccessibility.cameraMotionThreshold.collectAsState()
    val camAutoTorch by MissionAccessibility.cameraAutoTorch.collectAsState()
    val hasCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var cameraAssist by rememberSaveable { mutableStateOf(defaultCameraAssist && hasCamera) }
    var cameraPermissionGranted by remember { mutableStateOf(isPermissionGranted(context, Manifest.permission.CAMERA)) }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraPermissionGranted = granted
        cameraAssist = granted
    }
    val total = config.count.coerceAtLeast(1)
    var reps by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }
    val detector = remember(config.difficulty) { SquatDetector.forDifficulty(config.difficulty) }
    val bedGuard = remember { BedPostureGuard() }
    val cameraSampler = remember { CameraMotionSampler() }
    var guardStatus by remember { mutableStateOf(BedGuardStatus.OK) }
    var liveLuma by remember { mutableIntStateOf(0) }
    var liveMotion by remember { mutableStateOf(0f) }
    LaunchedEffect(camLightThreshold, camMotionThreshold) {
        bedGuard.updateCalibration(camLightThreshold, camMotionThreshold)
    }
    val cameraActive = cameraAssist && hasCamera && cameraPermissionGranted && !finished
    var phase by remember { mutableStateOf(SquatDetector.Phase.READY) }
    var firstSampleNs by remember { mutableLongStateOf(-1L) }
    var calibrated by remember { mutableStateOf(false) }
    val liveness = rememberSensorLiveness(active = !finished)

    fun refreshGuard(): Boolean {
        val st = bedGuard.status(strictPosture = strictBed, cameraAssistActive = cameraActive, nowMs = SystemClock.elapsedRealtime())
        guardStatus = st
        return st == BedGuardStatus.OK
    }

    SensorEventsEffect(Sensor.TYPE_PROXIMITY, enabled = !finished, samplingPeriodUs = SensorManager.SENSOR_DELAY_NORMAL) { event ->
        bedGuard.onProximity(event.values[0], event.sensor.maximumRange)
        refreshGuard()
    }
    SensorEventsEffect(Sensor.TYPE_ACCELEROMETER, enabled = !finished) { event ->
        liveness.onReading()
        if (firstSampleNs < 0) firstSampleNs = event.timestamp
        if (!calibrated && event.timestamp - firstSampleNs > CALIBRATION_NS) calibrated = true
        val (x, y, z) = event.values
        bedGuard.onAccelerometer(x, y, z)
        val allowed = refreshGuard()
        val repDone = detector.onSample(event.timestamp, x, y, z)
        if (detector.phase != phase) {
            phase = detector.phase
            if (phase == SquatDetector.Phase.AT_BOTTOM && allowed) {
                haptics.tick()
                onInteraction()
            }
        }
        if (repDone && allowed) {
            reps++
            onInteraction()
            if (reps >= total) {
                haptics.confirm()
                finished = true
            } else {
                haptics.threshold()
            }
        } else if (repDone && !allowed) {
            haptics.reject()
        }
    }
    LaunchedEffect(finished) {
        if (finished) {
            delay(450)
            onComplete()
        }
    }

    val cue = when {
        finished -> SquatCue.Done
        !calibrated -> SquatCue.GetReady
        phase == SquatDetector.Phase.AT_BOTTOM -> SquatCue.Up
        else -> SquatCue.Down
    }
    MissionScaffold(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MissionPrompt(stringResource(R.string.mission_squats_prompt), body = stringResource(R.string.mission_squats_hint))
        CounterRing(reps.coerceAtMost(total), total, pluralStringResource(R.plurals.mission_squats_caption, total, total), Icons.Filled.FitnessCenter, size = 200.dp)
        AnimatedContent(
            targetState = cue,
            transitionSpec = { (scaleIn(WakeMotion.fastSpatial(), initialScale = 0.7f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.7f) + fadeOut()) },
            label = "squatCue",
        ) { current ->
            Column(
                Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PulsingBadge(
                    icon = when (current) {
                        SquatCue.Down -> Icons.Filled.ArrowDownward
                        SquatCue.Up -> Icons.Filled.ArrowUpward
                        SquatCue.GetReady -> Icons.Filled.HourglassTop
                        SquatCue.Done -> Icons.Filled.ArrowUpward
                    },
                    size = 76.dp,
                    pulsing = !reduceMotion && current != SquatCue.Done,
                    container = if (current == SquatCue.Up) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    content = if (current == SquatCue.Up) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    stringResource(
                        when (current) {
                            SquatCue.Down -> R.string.mission_squats_cue_down
                            SquatCue.Up -> R.string.mission_squats_cue_up
                            SquatCue.GetReady -> R.string.mission_squats_cue_ready
                            SquatCue.Done -> R.string.mission_squats_cue_done
                        },
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        PostureAntiCheatCard(
            status = guardStatus,
            strictEnabled = strictBed,
            cameraActive = cameraActive,
            hasCamera = hasCamera,
            autoTorch = camAutoTorch,
            telemetryText = if (cameraActive) stringResource(R.string.cam_cal_sensor_telemetry, liveLuma, liveMotion) else null,
            onToggleCamera = {
                if (!cameraAssist) {
                    if (isPermissionGranted(context, Manifest.permission.CAMERA)) {
                        cameraPermissionGranted = true
                        bedGuard.resetCamera(SystemClock.elapsedRealtime())
                        cameraAssist = true
                    } else {
                        expectSystemDialog()
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                } else {
                    cameraAssist = false
                    refreshGuard()
                }
            },
            onCameraFrame = { image ->
                val sample = cameraSampler.analyze(image)
                liveLuma = sample.meanLuma.toInt()
                liveMotion = sample.frameDiff.toFloat()
                bedGuard.onCameraSample(SystemClock.elapsedRealtime(), sample.meanLuma, sample.stdDev, sample.frameDiff)
            },
        )
        AntiCheatBanner(visible = calibrated && !finished && guardStatus == BedGuardStatus.OK, text = stringResource(R.string.mission_anticheat_squat_depth))
    }
}

@Composable
private fun PostureAntiCheatCard(
    status: BedGuardStatus,
    strictEnabled: Boolean,
    cameraActive: Boolean,
    hasCamera: Boolean,
    autoTorch: Boolean = true,
    telemetryText: String? = null,
    onToggleCamera: () -> Unit,
    onCameraFrame: (androidx.camera.core.ImageProxy) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isWarning = status != BedGuardStatus.OK
    val container by animateColorAsState(
        if (isWarning) scheme.errorContainer else scheme.surfaceContainerHigh,
        label = "guardContainer",
    )
    val content by animateColorAsState(
        if (isWarning) scheme.onErrorContainer else scheme.onSurface,
        label = "guardContent",
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = container,
        border = if (isWarning) BorderStroke(1.5.dp, scheme.error) else null,
        modifier = Modifier.fillMaxWidth().testTag("posture_anticheat_card"),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isWarning) Icons.Outlined.WarningAmber else Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = if (isWarning) scheme.error else scheme.primary,
                )
                Text(
                    text = stringResource(
                        when (status) {
                            BedGuardStatus.FLAT_IN_BED -> R.string.mission_anticheat_flat_in_bed
                            BedGuardStatus.COVERED_BLANKET -> R.string.mission_anticheat_covered_blanket
                            BedGuardStatus.CAMERA_STATIC_OR_DARK -> R.string.mission_anticheat_camera_static
                            BedGuardStatus.OK -> if (strictEnabled) R.string.mission_anticheat_posture_ok else R.string.mission_anticheat_standard_mode
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                    modifier = Modifier.weight(1f),
                )
                if (hasCamera) {
                    FilterChip(
                        selected = cameraActive,
                        onClick = onToggleCamera,
                        leadingIcon = {
                            Icon(
                                if (cameraActive) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(stringResource(R.string.mission_anticheat_camera_chip), maxLines = 1) },
                        modifier = Modifier.testTag("camera_anticheat_toggle"),
                    )
                }
            }
            if (cameraActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CameraAnalysisView(
                        modifier = Modifier.width(104.dp).height(62.dp).clip(RoundedCornerShape(14.dp)),
                        autoTorch = autoTorch,
                        onFrame = onCameraFrame,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.mission_anticheat_camera_active_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = content.copy(alpha = 0.85f),
                        )
                        if (telemetryText != null) {
                            Text(
                                text = telemetryText,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AntiCheatBanner(visible: Boolean, text: String) {
    AnimatedVisibility(visible = visible) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

private enum class SquatCue { GetReady, Down, Up, Done }

private const val CALIBRATION_NS = 1_700_000_000L

/** Acceleration beyond resting gravity that counts as deliberate movement (the phone's own vibration is far below this). */
private const val MOVEMENT_THRESHOLD_MS2 = 4f
