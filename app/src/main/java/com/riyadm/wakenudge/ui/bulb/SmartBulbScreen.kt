package com.riyadm.wakenudge.ui.bulb

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.SmartBulbSettings
import com.riyadm.wakenudge.engine.bulb.BulbDispatchResult
import com.riyadm.wakenudge.engine.bulb.BulbPhase
import com.riyadm.wakenudge.ui.components.rememberReduceMotion
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlin.math.roundToInt

private val PHASE_PRESET_HEXES = listOf(
    "#FF9E44", // Warm Amber
    "#FF3B30", // Alarm Red
    "#A855F7", // Aurora Violet
    "#34D399", // Fresh Emerald
    "#38BDF8", // Daylight Sky
    "#F472B6", // Coral Rose
)

@Composable
fun SmartBulbScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SmartBulbViewModel = hiltViewModel(),
) {
    val cfg by viewModel.bulbSettings.collectAsStateWithLifecycle()
    val live by viewModel.liveState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.bulb_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("bulb_back")) {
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
            item(key = "simulator") {
                BulbSimulatorCard(
                    phase = live.phase,
                    colorHex = live.colorHex,
                    brightness = live.brightnessPercent,
                    onSelectPhase = viewModel::previewPhase,
                )
            }
            item(key = "enable") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(stringResource(R.string.bulb_enable), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.bulb_enable_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = cfg.enabled,
                            onCheckedChange = { enabled -> viewModel.update { it.copy(enabled = enabled) } },
                            modifier = Modifier.testTag("bulb_enable_switch"),
                        )
                    }
                }
            }
            item(key = "webhook") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = cfg.webhookUrl,
                            onValueChange = { url -> viewModel.update { it.copy(webhookUrl = url) } },
                            label = { Text(stringResource(R.string.bulb_webhook_url)) },
                            placeholder = { Text(stringResource(R.string.bulb_webhook_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("bulb_webhook_input"),
                        )
                        OutlinedTextField(
                            value = cfg.authToken,
                            onValueChange = { tok -> viewModel.update { it.copy(authToken = tok) } },
                            label = { Text(stringResource(R.string.bulb_auth_token)) },
                            placeholder = { Text(stringResource(R.string.bulb_auth_hint)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().testTag("bulb_token_input"),
                        )
                        Column {
                            Text(
                                stringResource(R.string.bulb_brightness, cfg.brightnessPercent),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Slider(
                                value = cfg.brightnessPercent.toFloat(),
                                onValueChange = { v ->
                                    val p = ((v / 5f).roundToInt() * 5).coerceIn(10, 100)
                                    viewModel.update { it.copy(brightnessPercent = p) }
                                },
                                valueRange = 10f..100f,
                                steps = 17,
                                modifier = Modifier.testTag("bulb_brightness_slider"),
                            )
                        }
                        Button(
                            onClick = { viewModel.testWebhook() },
                            enabled = live.lastResult !is BulbDispatchResult.Sending,
                            modifier = Modifier.fillMaxWidth().testTag("bulb_test_button"),
                        ) {
                            Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(
                                stringResource(
                                    if (live.lastResult is BulbDispatchResult.Sending) R.string.bulb_testing
                                    else R.string.bulb_test_webhook,
                                ),
                            )
                        }
                        Text(
                            text = dispatchStatusText(live.lastResult),
                            style = MaterialTheme.typography.bodySmall,
                            color = when (live.lastResult) {
                                is BulbDispatchResult.Success -> MaterialTheme.colorScheme.primary
                                is BulbDispatchResult.Error -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.testTag("bulb_dispatch_status"),
                        )
                    }
                }
            }
            item(key = "colors") {
                PhaseColorsCard(cfg = cfg, onUpdate = viewModel::update)
            }
            item(key = "guide") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        Text(
                            text = stringResource(R.string.bulb_cosy_life_guide),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BulbSimulatorCard(
    phase: BulbPhase,
    colorHex: String,
    brightness: Int,
    onSelectPhase: (BulbPhase) -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    val rawColor = parseHexColor(colorHex)
    val animatedColor by animateColorAsState(rawColor, WakeMotion.defaultEffects(), label = "bulbColor")
    val level by animateFloatAsState(
        targetValue = if (phase == BulbPhase.OFF) 0.12f else (brightness / 100f).coerceIn(0.25f, 1f),
        animationSpec = WakeMotion.defaultEffects(),
        label = "bulbLevel",
    )
    val pulse by rememberInfiniteTransition(label = "bulb-pulse").animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(if (phase == BulbPhase.RINGING || phase == BulbPhase.DROWSY_ALERT) 550 else 1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bulbPulse",
    )
    val glowFactor = if (reduceMotion || phase == BulbPhase.OFF) 1f else pulse

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.bulb_simulator_title), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.size(160.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = (size.minDimension / 2f) * glowFactor.coerceAtMost(1.05f)
                    if (phase != BulbPhase.OFF) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    animatedColor.copy(alpha = 0.72f * level),
                                    animatedColor.copy(alpha = 0.24f * level),
                                    Color.Transparent,
                                ),
                                center = center,
                                radius = radius,
                            ),
                            center = center,
                            radius = radius,
                        )
                    }
                    drawCircle(
                        color = if (phase == BulbPhase.OFF) Color(0xFF374151) else animatedColor,
                        radius = size.minDimension * 0.25f,
                        center = center,
                    )
                }
                Icon(
                    Icons.Outlined.Lightbulb,
                    contentDescription = stringResource(phaseLabelRes(phase)),
                    tint = Color.White,
                    modifier = Modifier.size(36.dp),
                )
            }
            Text(
                text = "${stringResource(phaseLabelRes(phase))} · $colorHex · $brightness%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BulbPhase.entries, key = { it.name }) { p ->
                    FilterChip(
                        selected = phase == p,
                        onClick = { onSelectPhase(p) },
                        label = { Text(stringResource(phaseLabelRes(p))) },
                        modifier = Modifier.testTag("bulb_phase_${p.name.lowercase()}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun PhaseColorsCard(
    cfg: SmartBulbSettings,
    onUpdate: ((SmartBulbSettings) -> SmartBulbSettings) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.bulb_colors_title), style = MaterialTheme.typography.titleMedium)
            ColorSwatchRow(
                label = stringResource(R.string.bulb_phase_sunrise),
                selectedHex = cfg.sunriseHex,
                onPick = { hex -> onUpdate { it.copy(sunriseHex = hex) } },
            )
            ColorSwatchRow(
                label = stringResource(R.string.bulb_phase_ringing),
                selectedHex = cfg.ringHex,
                onPick = { hex -> onUpdate { it.copy(ringHex = hex) } },
            )
            ColorSwatchRow(
                label = stringResource(R.string.bulb_phase_drowsy),
                selectedHex = cfg.drowsyHex,
                onPick = { hex -> onUpdate { it.copy(drowsyHex = hex) } },
            )
            ColorSwatchRow(
                label = stringResource(R.string.bulb_phase_awake),
                selectedHex = cfg.awakeHex,
                onPick = { hex -> onUpdate { it.copy(awakeHex = hex) } },
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    label: String,
    selectedHex: String,
    onPick: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PHASE_PRESET_HEXES.forEach { hex ->
                val selected = selectedHex.equals(hex, ignoreCase = true)
                Surface(
                    onClick = { onPick(hex) },
                    shape = CircleShape,
                    color = parseHexColor(hex),
                    border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                    modifier = Modifier.size(32.dp).clip(CircleShape),
                ) {}
            }
        }
    }
}

@Composable
private fun dispatchStatusText(result: BulbDispatchResult): String = when (result) {
    BulbDispatchResult.Idle -> stringResource(R.string.bulb_status_idle)
    BulbDispatchResult.Sending -> stringResource(R.string.bulb_testing)
    is BulbDispatchResult.Success -> stringResource(R.string.bulb_status_ok, result.code)
    is BulbDispatchResult.Error -> when (result.reason) {
        "NO_URL" -> stringResource(R.string.bulb_status_no_url)
        "HTTPS_REQUIRED" -> stringResource(R.string.bulb_status_https_only)
        else -> stringResource(R.string.bulb_status_error, result.reason)
    }
}

private fun phaseLabelRes(phase: BulbPhase): Int = when (phase) {
    BulbPhase.OFF -> R.string.bulb_phase_off
    BulbPhase.SUNRISE -> R.string.bulb_phase_sunrise
    BulbPhase.RINGING -> R.string.bulb_phase_ringing
    BulbPhase.DROWSY_ALERT -> R.string.bulb_phase_drowsy
    BulbPhase.WAKE_COMPLETE -> R.string.bulb_phase_awake
}

private fun parseHexColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrElse { Color(0xFFFF9E44) }
