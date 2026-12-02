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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.domain.model.SmartBulbSettings
import com.riyadm.wakenudge.engine.bulb.BulbDispatchResult
import com.riyadm.wakenudge.engine.bulb.BulbPhase
import com.riyadm.wakenudge.engine.bulb.SmartBulbController
import com.riyadm.wakenudge.ui.components.rememberReduceMotion
import com.riyadm.wakenudge.ui.theme.WakeMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

private val PHASE_PRESET_HEXES = listOf(
    "#FF9E44", // Warm Amber
    "#FF3B30", // Alarm Red
    "#A855F7", // Aurora Violet
    "#34D399", // Fresh Emerald
    "#38BDF8", // Daylight Sky
    "#F472B6", // Coral Rose
    "#FACC15", // Solar Gold
    "#FFFFFF", // Pure Daylight
)

private data class BulbScenePreset(
    val id: String,
    val labelRes: Int,
    val brightness: Int,
    val sunriseHex: String,
    val ringHex: String,
    val drowsyHex: String,
    val awakeHex: String,
)

private val BULB_SCENES = listOf(
    BulbScenePreset("sunrise", R.string.bulb_scene_sunrise, 85, "#FF9E44", "#FF3B30", "#A855F7", "#34D399"),
    BulbScenePreset("daylight", R.string.bulb_scene_daylight, 100, "#FACC15", "#38BDF8", "#A855F7", "#FFFFFF"),
    BulbScenePreset("alert", R.string.bulb_scene_alert, 100, "#FF9E44", "#FF3B30", "#FF3B30", "#38BDF8"),
    BulbScenePreset("relax", R.string.bulb_scene_relax, 60, "#F472B6", "#FF9E44", "#A855F7", "#34D399"),
)

private val HUB_TEMPLATES = listOf(
    "Home Assistant" to "https://home.example/api/webhook/wakenudge_bulb",
    "IFTTT" to "https://maker.ifttt.com/trigger/wakenudge_bulb/with/key/YOUR_KEY",
    "Cosy Life Relay" to "https://relay.example/cosylife/v1/bulb",
)

@Composable
fun SmartBulbScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SmartBulbViewModel = hiltViewModel(),
) {
    val cfg by viewModel.bulbSettings.collectAsStateWithLifecycle()
    val live by viewModel.liveState.collectAsStateWithLifecycle()
    var autoDemo by remember { mutableStateOf(false) }
    var copiedPayload by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(autoDemo) {
        if (!autoDemo) return@LaunchedEffect
        val cycle = listOf(BulbPhase.SUNRISE, BulbPhase.RINGING, BulbPhase.DROWSY_ALERT, BulbPhase.WAKE_COMPLETE)
        var idx = 0
        while (autoDemo) {
            viewModel.previewPhase(cycle[idx % cycle.size])
            idx++
            delay(1_700)
        }
    }

    LaunchedEffect(copiedPayload) {
        if (copiedPayload) {
            delay(2_000)
            copiedPayload = false
        }
    }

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
                    autoDemo = autoDemo,
                    onToggleAutoDemo = { autoDemo = !autoDemo },
                    onSelectPhase = {
                        autoDemo = false
                        viewModel.previewPhase(it)
                    },
                )
            }
            item(key = "scenes") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().testTag("bulb_scenes_card"),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(stringResource(R.string.bulb_scenes_title), style = MaterialTheme.typography.titleMedium)
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(BULB_SCENES, key = { it.id }) { scene ->
                                AssistChip(
                                    onClick = {
                                        viewModel.update {
                                            it.copy(
                                                brightnessPercent = scene.brightness,
                                                sunriseHex = scene.sunriseHex,
                                                ringHex = scene.ringHex,
                                                drowsyHex = scene.drowsyHex,
                                                awakeHex = scene.awakeHex,
                                            )
                                        }
                                    },
                                    label = { Text(stringResource(scene.labelRes)) },
                                    modifier = Modifier.testTag("bulb_scene_${scene.id}"),
                                )
                            }
                        }
                    }
                }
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
                        Text(
                            text = stringResource(R.string.bulb_hub_templates),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(HUB_TEMPLATES, key = { it.first }) { (name, templateUrl) ->
                                AssistChip(
                                    onClick = { viewModel.update { it.copy(webhookUrl = templateUrl) } },
                                    label = { Text(name) },
                                )
                            }
                        }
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
            item(key = "payload") {
                var showJson by remember { mutableStateOf(false) }
                val samplePayload = remember(live.phase, live.colorHex, live.brightnessPercent) {
                    SmartBulbController.buildPayloadJson(
                        phase = live.phase,
                        colorHex = live.colorHex,
                        brightness = live.brightnessPercent,
                        alarmLabel = "Morning Alarm",
                        timestamp = 1_700_000_000_000L,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().testTag("bulb_payload_card"),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(R.string.bulb_payload_title), style = MaterialTheme.typography.titleSmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { showJson = !showJson }) {
                                    Text(stringResource(if (showJson) R.string.cat_collapse else R.string.cat_expand))
                                }
                                if (showJson) {
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(samplePayload))
                                            copiedPayload = true
                                        },
                                        modifier = Modifier.testTag("bulb_copy_payload"),
                                    ) {
                                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.size(4.dp))
                                        Text(stringResource(if (copiedPayload) R.string.bulb_payload_copied else R.string.bulb_payload_copy))
                                    }
                                }
                            }
                        }
                        if (showJson) {
                            Text(
                                text = samplePayload,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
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
    autoDemo: Boolean,
    onToggleAutoDemo: () -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.bulb_simulator_title), style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(
                    onClick = onToggleAutoDemo,
                    modifier = Modifier.testTag("bulb_auto_demo_btn"),
                ) {
                    Icon(if (autoDemo) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(4.dp))
                    Text(stringResource(if (autoDemo) R.string.bulb_demo_stop else R.string.bulb_demo_start))
                }
            }
            Box(Modifier.size(172.dp), contentAlignment = Alignment.Center) {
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
                        val rayCount = 12
                        val innerR = size.minDimension * 0.30f
                        val outerR = size.minDimension * (0.37f + 0.06f * level)
                        for (i in 0 until rayCount) {
                            val angle = (i * 2.0 * PI / rayCount)
                            val start = Offset(
                                center.x + (cos(angle) * innerR).toFloat(),
                                center.y + (sin(angle) * innerR).toFloat(),
                            )
                            val end = Offset(
                                center.x + (cos(angle) * outerR).toFloat(),
                                center.y + (sin(angle) * outerR).toFloat(),
                            )
                            drawLine(
                                color = animatedColor.copy(alpha = 0.55f * level),
                                start = start,
                                end = end,
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                    drawCircle(
                        color = if (phase == BulbPhase.OFF) Color(0xFF374151) else animatedColor,
                        radius = size.minDimension * 0.24f,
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
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(PHASE_PRESET_HEXES, key = { it }) { hex ->
                val selected = selectedHex.equals(hex, ignoreCase = true)
                Surface(
                    onClick = { onPick(hex) },
                    shape = CircleShape,
                    color = parseHexColor(hex),
                    border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
