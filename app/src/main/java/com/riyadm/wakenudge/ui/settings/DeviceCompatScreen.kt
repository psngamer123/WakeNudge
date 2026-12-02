package com.riyadm.wakenudge.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Accessible
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.core.DeviceCompat
import com.riyadm.wakenudge.domain.model.Alarm
import com.riyadm.wakenudge.domain.model.AppSettings
import com.riyadm.wakenudge.domain.repository.AlarmRepository
import com.riyadm.wakenudge.domain.repository.SettingsRepository
import com.riyadm.wakenudge.ui.components.SectionTitle
import com.riyadm.wakenudge.ui.components.SettingsGroup
import com.riyadm.wakenudge.ui.components.SwitchRow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class DeviceCompatViewModel @Inject constructor(
    private val settingsRepo: SettingsRepository,
    alarmsRepo: AlarmRepository,
) : ViewModel() {
    val settings: StateFlow<AppSettings?> =
        settingsRepo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val alarms: StateFlow<List<Alarm>> =
        alarmsRepo.observeAlarms().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun updateSettings(block: (AppSettings) -> AppSettings) = viewModelScope.launch {
        settingsRepo.update(block)
    }
}

@Composable
fun DeviceCompatScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DeviceCompatViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val s = viewModel.settings.collectAsStateWithLifecycle().value ?: return
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val profile = remember(context) { DeviceCompat.inspect(context) }
    var showCameraCalibration by remember { mutableStateOf(false) }

    val exportIcsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/calendar"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching {
            val ics = DeviceCompat.buildPortableIcs(alarms)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(ics.toByteArray(Charsets.UTF_8))
            } != null
        }.getOrDefault(false)
        Toast.makeText(
            context,
            context.getString(if (ok) R.string.compat_export_ok else R.string.compat_export_err),
            Toast.LENGTH_SHORT,
        ).show()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compat_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionTitle(stringResource(R.string.compat_profile_title))
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().testTag("compat_profile_card"),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "${profile.manufacturer} ${profile.model}".trim(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.compat_profile_android,
                                profile.androidVersion,
                                profile.apiLevel,
                                profile.totalRamMb,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(
                                R.string.compat_profile_screen,
                                profile.smallestWidthDp,
                                stringResource(if (profile.isTabletOrFoldable) R.string.compat_screen_tablet else R.string.compat_screen_phone),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (profile.recommendLegacyMode) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.compat_legacy_recommended),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionTitle(stringResource(R.string.compat_hardware_title))
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HardwareCapabilityRow(stringResource(R.string.compat_hw_camera), profile.hasCamera)
                        HardwareCapabilityRow(stringResource(R.string.compat_hw_nfc), profile.hasNfc)
                        HardwareCapabilityRow(stringResource(R.string.compat_hw_accel), profile.hasAccelerometer)
                        HardwareCapabilityRow(stringResource(R.string.compat_hw_steps), profile.hasStepSensor)
                        HardwareCapabilityRow(stringResource(R.string.compat_hw_vibrator), profile.hasVibrator)
                        if (profile.hasCamera) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = stringResource(R.string.cam_cal_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.cam_cal_card_hint,
                                            s.cameraLightThreshold,
                                            s.cameraMotionThreshold,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    FilledTonalButton(
                                        onClick = { showCameraCalibration = true },
                                        modifier = Modifier.fillMaxWidth().testTag("compat_camera_cal_btn"),
                                    ) {
                                        Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(8.dp))
                                        Text(stringResource(R.string.cam_cal_open_btn))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                SectionTitle(stringResource(R.string.compat_modes_title))
                SettingsGroup {
                    item { shape ->
                        SwitchRow(
                            title = stringResource(R.string.compat_low_spec),
                            subtitle = stringResource(R.string.compat_low_spec_hint),
                            icon = Icons.Outlined.SlowMotionVideo,
                            checked = s.lowSpecLegacyMode,
                            onCheckedChange = { on -> viewModel.updateSettings { it.copy(lowSpecLegacyMode = on) } },
                            shape = shape,
                        )
                    }
                    item { shape ->
                        SwitchRow(
                            title = stringResource(R.string.compat_universal),
                            subtitle = stringResource(R.string.compat_universal_hint),
                            icon = Icons.Outlined.Accessible,
                            checked = s.universalNoSensorMode,
                            onCheckedChange = { on -> viewModel.updateSettings { it.copy(universalNoSensorMode = on) } },
                            shape = shape,
                        )
                    }
                }
            }

            item {
                SectionTitle(stringResource(R.string.compat_cross_title))
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().testTag("compat_cross_card"),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(R.string.compat_cross_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { exportIcsLauncher.launch("wakenudge-alarms.ics") },
                            modifier = Modifier.fillMaxWidth().testTag("compat_export_ics_btn"),
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(stringResource(R.string.compat_export_ics))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    val summary = DeviceCompat.buildPortableSummary(alarms)
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, summary)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, null))
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                                Text(stringResource(R.string.compat_share_text), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm?.setPrimaryClip(
                                        ClipData.newPlainText("WakeNudge Schedule", DeviceCompat.buildPortableSummary(alarms)),
                                    )
                                    Toast.makeText(context, context.getString(R.string.compat_copied), Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                                Text(stringResource(R.string.compat_copy_text), maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCameraCalibration) {
        CameraCalibrationSheet(onDismiss = { showCameraCalibration = false })
    }
}

@Composable
private fun HardwareCapabilityRow(label: String, available: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = if (available) Icons.Outlined.CheckCircle else Icons.Outlined.RemoveCircleOutline,
                contentDescription = null,
                tint = if (available) scheme.primary else scheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(if (available) R.string.compat_hw_available else R.string.compat_hw_unavailable),
                style = MaterialTheme.typography.labelMedium,
                color = if (available) scheme.primary else scheme.onSurfaceVariant,
            )
        }
    }
}
