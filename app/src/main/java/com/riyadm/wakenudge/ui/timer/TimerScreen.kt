@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.riyadm.wakenudge.ui.timer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.core.TimeText
import com.riyadm.wakenudge.domain.model.AppSettings
import com.riyadm.wakenudge.domain.model.CountdownTimer
import com.riyadm.wakenudge.domain.model.TimerAccent
import com.riyadm.wakenudge.domain.model.TimerState
import com.riyadm.wakenudge.domain.model.TimerVisualStyle
import com.riyadm.wakenudge.ui.components.AnimatedClockText
import com.riyadm.wakenudge.ui.components.WavyCircularProgress
import com.riyadm.wakenudge.ui.components.topLevelInsets
import com.riyadm.wakenudge.ui.theme.Blobs
import com.riyadm.wakenudge.ui.theme.ClockType
import com.riyadm.wakenudge.ui.theme.LocalWakeHaptics
import com.riyadm.wakenudge.ui.theme.PolygonShape
import com.riyadm.wakenudge.ui.theme.WakeMotion
import com.riyadm.wakenudge.ui.util.rememberIs24Hour
import com.riyadm.wakenudge.ui.util.spokenDuration
import com.riyadm.wakenudge.ui.components.ConfirmDialog
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

private data class QuickTimerPreset(val label: String, val durationMs: Long)

private val QuickPresets = listOf(
    QuickTimerPreset("10s", 10_000L),
    QuickTimerPreset("30s", 30_000L),
    QuickTimerPreset("1m", 60_000L),
    QuickTimerPreset("3m", 180_000L),
    QuickTimerPreset("5m", 300_000L),
    QuickTimerPreset("10m", 600_000L),
    QuickTimerPreset("25m", 1_500_000L),
    QuickTimerPreset("45m", 2_700_000L),
    QuickTimerPreset("60m", 3_600_000L),
)

@Composable
fun TimerScreen(modifier: Modifier = Modifier, viewModel: TimerViewModel = hiltViewModel()) {
    val timers by viewModel.timers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val is24 = rememberIs24Hour(settings.timeFormat)
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var creating by remember { mutableStateOf(false) }
    var customizing by remember { mutableStateOf(false) }
    // A timer that is counting (or paused part-way) is asked about before it goes: Delete sits right under Pause.
    var confirmDelete by remember { mutableStateOf<CountdownTimer?>(null) }
    val list = timers

    // Tick at 33ms when milliseconds are displayed so the .000 suffix is silky smooth; 100ms otherwise.
    val anyRunning = list?.any { it.state == TimerState.RUNNING } == true
    val tickMs = if (settings.timerShowMilliseconds) 33L else 100L
    val now by produceState(System.currentTimeMillis(), anyRunning, tickMs) {
        while (anyRunning) {
            value = System.currentTimeMillis()
            delay(tickMs)
        }
        value = System.currentTimeMillis()
    }

    Scaffold(
        modifier = modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = topLevelInsets(),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.timer_title)) },
                actions = {
                    FilterChip(
                        selected = settings.timerShowMilliseconds,
                        onClick = { viewModel.updateSettings { it.copy(timerShowMilliseconds = !it.timerShowMilliseconds) } },
                        label = { Text(stringResource(R.string.timer_ms_chip), style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.padding(end = 4.dp).testTag("timer_ms_toggle_chip"),
                    )
                    IconButton(
                        onClick = { customizing = true },
                        modifier = Modifier.testTag("timer_customize_btn"),
                    ) {
                        Icon(Icons.Outlined.Palette, contentDescription = stringResource(R.string.timer_customize_title))
                    }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { creating = true },
                shape = PolygonShape(Blobs.Cookie),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(84.dp).testTag("timer_new_fab"),
            ) { Icon(Icons.Filled.Add, stringResource(R.string.timer_new), Modifier.size(32.dp)) }
        },
    ) { padding ->
        if (list == null) {
            Box(Modifier.fillMaxSize())
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "quick-presets-strip") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.timer_quick_start),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        TextButton(
                            onClick = { customizing = true },
                            modifier = Modifier.testTag("timer_style_badge_btn"),
                        ) {
                            Text(
                                text = stringResource(visualStyleLabel(settings.timerVisualStyle)),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QuickPresets, key = { it.label }) { preset ->
                            AssistChip(
                                onClick = { viewModel.create(preset.durationMs, "", true) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("timer_preset_${preset.label}"),
                            )
                        }
                    }
                }
            }
            if (list.isEmpty()) {
                item(key = "empty-guide") {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.timer_empty_headline),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.timer_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(list, key = { it.id }) { timer ->
                TimerCard(
                    timer = timer,
                    now = now,
                    settings = settings,
                    is24 = is24,
                    onStart = { viewModel.start(timer.id) },
                    onPause = { viewModel.pause(timer.id) },
                    onReset = { viewModel.reset(timer.id) },
                    onAddDuration = { delta -> viewModel.addDuration(timer.id, delta) },
                    onDelete = { if (timer.state == TimerState.IDLE) viewModel.delete(timer.id) else confirmDelete = timer },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
    confirmDelete?.let { timer ->
        val left = ((timer.remainingAt(System.currentTimeMillis()) + 999) / 1000) * 1000
        ConfirmDialog(
            title = stringResource(R.string.timer_delete_title),
            text = stringResource(R.string.timer_delete_body, TimeText.clockDuration(left)),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { viewModel.delete(timer.id); confirmDelete = null },
            onDismiss = { confirmDelete = null },
            destructive = true,
        )
    }
    if (creating) {
        NewTimerSheet(
            showMillisOption = settings.timerShowMilliseconds,
            onCreate = { ms, label, start -> viewModel.create(ms, label, start); creating = false },
            onDismiss = { creating = false },
        )
    }
    if (customizing) {
        TimerCustomizationSheet(
            settings = settings,
            onUpdate = viewModel::updateSettings,
            onDismiss = { customizing = false },
        )
    }
}

@Composable
private fun resolveTimerAccent(accent: TimerAccent): Color {
    val scheme = MaterialTheme.colorScheme
    return when (accent) {
        TimerAccent.THEME_PRIMARY -> scheme.primary
        TimerAccent.ELECTRIC_CYAN -> Color(0xFF00B4D8)
        TimerAccent.SUNSET_AMBER -> Color(0xFFF59E0B)
        TimerAccent.EMERALD_PULSE -> Color(0xFF10B981)
        TimerAccent.CRIMSON_FOCUS -> Color(0xFFEF4444)
    }
}

@Composable
private fun TimerCard(
    timer: CountdownTimer,
    now: Long,
    settings: AppSettings,
    is24: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onReset: () -> Unit,
    onAddDuration: (Long) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalWakeHaptics.current
    val remaining = timer.remainingAt(now)
    val running = timer.state == TimerState.RUNNING
    val showMillis = settings.timerShowMilliseconds
    val progress = if (timer.durationMs > 0) (remaining.toFloat() / timer.durationMs).coerceIn(0f, 1f) else 0f
    val accent = resolveTimerAccent(settings.timerAccent)
    val activeAccent by animateColorAsState(if (running) accent else scheme.outline, WakeMotion.fastEffects(), label = "timerAccent")

    val shownWhole = ((remaining + 999) / 1000) * 1000
    val (mainDigits, msSuffix) = if (showMillis) {
        TimeText.clockDurationParts(remaining, threeDigitMillis = true)
    } else {
        TimeText.clockDuration(shownWhole) to ""
    }
    val resources = LocalResources.current
    val spoken = spokenDuration(resources, shownWhole)
    val fresh = !running && remaining >= timer.durationMs
    val endsAtText = if (running && timer.endsAtMillis > 0L) {
        val localEnd = Instant.ofEpochMilli(timer.endsAtMillis).atZone(ZoneId.systemDefault()).toLocalTime()
        stringResource(R.string.timer_ends_at, TimeText.formatWithSeconds(localEnd, is24))
    } else null

    val cardColor = when (settings.timerVisualStyle) {
        TimerVisualStyle.NEON_DIGITAL -> if (running) Color(0xFF0E1424) else scheme.surfaceContainerHighest
        TimerVisualStyle.MINIMAL_CARD -> if (running) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh
        else -> if (running) scheme.primaryContainer else scheme.surfaceContainerHigh
    }
    val cardTextColor = when (settings.timerVisualStyle) {
        TimerVisualStyle.NEON_DIGITAL -> if (running) Color(0xFFF1F5F9) else scheme.onSurface
        else -> scheme.onSurface
    }
    val cardBorder = if (settings.timerVisualStyle == TimerVisualStyle.NEON_DIGITAL && running) {
        BorderStroke(1.5.dp, accent.copy(alpha = 0.75f))
    } else null

    Surface(
        modifier = modifier.fillMaxWidth().testTag("timer_card_${timer.id}"),
        shape = RoundedCornerShape(34.dp),
        color = cardColor,
        border = cardBorder,
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (endsAtText != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                        Text(endsAtText, style = MaterialTheme.typography.labelMedium, color = cardTextColor)
                    }
                }
            }

            when (settings.timerVisualStyle) {
                TimerVisualStyle.WAVY_RING -> {
                    Box(contentAlignment = Alignment.Center) {
                        WavyCircularProgress(
                            progress = progress,
                            size = 240.dp,
                            color = activeAccent,
                            trackColor = scheme.surface.copy(alpha = 0.45f),
                            animate = running,
                        )
                        TimerReadoutBlock(
                            mainDigits = mainDigits,
                            msSuffix = msSuffix,
                            label = timer.label,
                            spoken = spoken,
                            textColor = cardTextColor,
                            accentColor = accent,
                            largeFont = !showMillis,
                        )
                    }
                }
                TimerVisualStyle.SEGMENTED_DIAL -> {
                    Box(Modifier.size(236.dp), contentAlignment = Alignment.Center) {
                        SegmentedDialCanvas(
                            progress = progress,
                            activeColor = activeAccent,
                            trackColor = scheme.onSurface.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxSize(),
                        )
                        TimerReadoutBlock(
                            mainDigits = mainDigits,
                            msSuffix = msSuffix,
                            label = timer.label,
                            spoken = spoken,
                            textColor = cardTextColor,
                            accentColor = accent,
                            largeFont = !showMillis,
                        )
                    }
                }
                TimerVisualStyle.NEON_DIGITAL -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(accent.copy(alpha = 0.16f), accent.copy(alpha = 0.05f)),
                                ),
                            )
                            .padding(horizontal = 18.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        TimerReadoutBlock(
                            mainDigits = mainDigits,
                            msSuffix = msSuffix,
                            label = timer.label,
                            spoken = spoken,
                            textColor = cardTextColor,
                            accentColor = accent,
                            largeFont = true,
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = activeAccent,
                            trackColor = cardTextColor.copy(alpha = 0.16f),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                        )
                    }
                }
                TimerVisualStyle.MINIMAL_CARD -> {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TimerReadoutBlock(
                            mainDigits = mainDigits,
                            msSuffix = msSuffix,
                            label = timer.label,
                            spoken = spoken,
                            textColor = cardTextColor,
                            accentColor = accent,
                            largeFont = true,
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            color = activeAccent,
                            trackColor = scheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                        )
                    }
                }
            }

            // Primary playback controls
            Row(
                Modifier.padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = { haptics.tick(); onReset() },
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(Icons.Outlined.Replay, stringResource(R.string.action_reset))
                }
                FilledIconButton(
                    onClick = { haptics.click(); if (running) onPause() else onStart() },
                    modifier = Modifier.size(80.dp),
                    shape = PolygonShape(Blobs.Cookie),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = accent,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        stringResource(if (running) R.string.action_pause else if (fresh) R.string.action_start else R.string.action_resume),
                        Modifier.size(36.dp),
                    )
                }
                val addMinuteCd = stringResource(R.string.cd_add_minute)
                FilledTonalButton(
                    onClick = { haptics.tick(); onAddDuration(60_000L) },
                    modifier = Modifier.heightIn(min = 56.dp).semantics { contentDescription = addMinuteCd },
                ) {
                    Text(stringResource(R.string.action_add_minute), style = MaterialTheme.typography.labelLarge)
                }
            }

            // Quick duration bumps (+10s, +30s, +5m) + Delete
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                AssistChip(onClick = { haptics.tick(); onAddDuration(10_000L) }, label = { Text("+10s") })
                AssistChip(onClick = { haptics.tick(); onAddDuration(30_000L) }, label = { Text("+30s") })
                AssistChip(onClick = { haptics.tick(); onAddDuration(300_000L) }, label = { Text("+5m") })
                TextButton(onClick = onDelete) {
                    Icon(Icons.Outlined.Delete, null, Modifier.padding(end = 6.dp).size(18.dp))
                    Text(stringResource(R.string.action_delete))
                }
            }
        }
    }
}

@Composable
private fun TimerReadoutBlock(
    mainDigits: String,
    msSuffix: String,
    label: String,
    spoken: String,
    textColor: Color,
    accentColor: Color,
    largeFont: Boolean,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spoken },
        ) {
            if (msSuffix.isEmpty()) {
                AnimatedClockText(
                    mainDigits,
                    ClockType.Readout.copy(
                        fontSize = TextUnit(if (largeFont) 50f else 42f, TextUnitType.Sp),
                        color = textColor,
                    ),
                    spokenText = spoken,
                )
            } else {
                Text(
                    text = mainDigits,
                    style = ClockType.Readout.copy(fontSize = if (largeFont) 46.sp else 36.sp),
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = msSuffix,
                    style = ClockType.Readout.copy(fontSize = if (largeFont) 24.sp else 20.sp, fontWeight = FontWeight.SemiBold),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(bottom = 5.dp, start = 1.dp),
                )
            }
        }
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = textColor.copy(alpha = 0.78f),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun SegmentedDialCanvas(
    progress: Float,
    activeColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    val animatedProgress by animateFloatAsState(progress.coerceIn(0f, 1f), WakeMotion.fastEffects(), label = "dialProgress")
    Canvas(modifier) {
        val ticks = 60
        val center = Offset(size.width / 2f, size.height / 2f)
        val outerR = minOf(size.width, size.height) / 2f - 6.dp.toPx()
        val litCount = (animatedProgress * ticks).toInt()
        for (i in 0 until ticks) {
            val angleRad = (-90.0 + i * (360.0 / ticks)) * PI / 180.0
            val major = i % 5 == 0
            val len = if (major) 14.dp.toPx() else 8.dp.toPx()
            val innerR = outerR - len
            val start = Offset(center.x + (cos(angleRad) * innerR).toFloat(), center.y + (sin(angleRad) * innerR).toFloat())
            val end = Offset(center.x + (cos(angleRad) * outerR).toFloat(), center.y + (sin(angleRad) * outerR).toFloat())
            val lit = i < litCount
            drawLine(
                color = if (lit) activeColor else trackColor,
                start = start,
                end = end,
                strokeWidth = if (major) 3.5.dp.toPx() else 2.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawCircle(
            color = activeColor.copy(alpha = 0.15f),
            radius = outerR - 18.dp.toPx(),
            center = center,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}

@Composable
private fun TimerCustomizationSheet(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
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
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(stringResource(R.string.timer_customize_title), style = MaterialTheme.typography.headlineSmall)

            // Milliseconds switch
            Surface(shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(stringResource(R.string.timer_show_ms_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.timer_show_ms_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.timerShowMilliseconds,
                        onCheckedChange = { on -> onUpdate { it.copy(timerShowMilliseconds = on) } },
                        modifier = Modifier.testTag("timer_sheet_ms_switch"),
                    )
                }
            }

            // Visual style picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.timer_style_section), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TimerVisualStyle.entries.forEach { style ->
                        FilterChip(
                            selected = settings.timerVisualStyle == style,
                            onClick = { onUpdate { it.copy(timerVisualStyle = style) } },
                            label = { Text(stringResource(visualStyleLabel(style))) },
                            modifier = Modifier.testTag("timer_style_${style.name.lowercase()}"),
                        )
                    }
                }
            }

            // Accent color picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.timer_accent_section), style = MaterialTheme.typography.titleSmall, color = scheme.primary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(TimerAccent.entries, key = { it.name }) { accent ->
                        val selected = settings.timerAccent == accent
                        val swatch = resolveTimerAccent(accent)
                        Surface(
                            onClick = { onUpdate { it.copy(timerAccent = accent) } },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(2.dp, swatch) else null,
                            modifier = Modifier.testTag("timer_accent_${accent.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(Modifier.size(18.dp).clip(CircleShape).background(swatch))
                                Text(stringResource(timerAccentLabel(accent)), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A calculator-style duration entry with optional millisecond fine-tuning and quick presets. */
@Composable
private fun NewTimerSheet(
    showMillisOption: Boolean,
    onCreate: (Long, String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalWakeHaptics.current
    var digits by remember { mutableStateOf("") }
    var extraMs by remember { mutableIntStateOf(0) }
    var label by remember { mutableStateOf("") }
    val padded = digits.padStart(6, '0')
    val h = padded.substring(0, 2).toInt()
    val m = padded.substring(2, 4).toInt()
    val s = padded.substring(4, 6).toInt()
    val totalMs = ((h * 60L + m) * 60 + s) * 1000L + extraMs
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        val resources = LocalResources.current
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.semantics { contentDescription = spokenDuration(resources, totalMs) },
            ) {
                Unit3(h, stringResource(R.string.timer_unit_h), digits.length >= 5)
                Unit3(m, stringResource(R.string.timer_unit_m), digits.length >= 3)
                Unit3(s, stringResource(R.string.timer_unit_s), digits.isNotEmpty())
                if (extraMs > 0 || showMillisOption) {
                    Text(
                        text = ".%03d".format(extraMs),
                        style = ClockType.Readout.copy(fontSize = 24.sp),
                        color = if (extraMs > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(bottom = 12.dp, start = 2.dp),
                    )
                }
            }
            // Sub-second millisecond quick chips
            Row(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 250, 500, 750).forEach { ms ->
                    FilterChip(
                        selected = extraMs == ms,
                        onClick = { haptics.tick(); extraMs = ms },
                        label = { Text(if (ms == 0) ".000" else "+${ms}ms") },
                    )
                }
            }
            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 40) label = it },
                singleLine = true,
                label = { Text(stringResource(R.string.timer_label)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            )
            val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "00", "0", "⌫")
            keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    row.forEach { key ->
                        Surface(
                            onClick = {
                                haptics.tick()
                                digits = when (key) {
                                    "⌫" -> digits.dropLast(1)
                                    else -> (digits + key).trimStart('0').takeLast(6)
                                }
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f).height(58.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (key == "⌫") Icon(Icons.AutoMirrored.Filled.Backspace, stringResource(R.string.cd_backspace))
                                else Text(key, style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = { onCreate(totalMs, label, false) },
                    enabled = totalMs >= 1_000L,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) { Text(stringResource(R.string.timer_add)) }
                Button(
                    onClick = { onCreate(totalMs, label, true) },
                    enabled = totalMs >= 1_000L,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) { Text(stringResource(R.string.timer_start)) }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun Unit3(value: Int, unit: String, active: Boolean) {
    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(horizontal = 5.dp)) {
        Text("%02d".format(value), style = ClockType.Readout.copy(fontSize = TextUnit(50f, TextUnitType.Sp)), color = color)
        Text(unit, style = MaterialTheme.typography.titleMedium, color = color, modifier = Modifier.padding(start = 2.dp, bottom = 9.dp))
    }
}

private fun visualStyleLabel(style: TimerVisualStyle): Int = when (style) {
    TimerVisualStyle.WAVY_RING -> R.string.timer_style_wavy
    TimerVisualStyle.SEGMENTED_DIAL -> R.string.timer_style_dial
    TimerVisualStyle.NEON_DIGITAL -> R.string.timer_style_neon
    TimerVisualStyle.MINIMAL_CARD -> R.string.timer_style_minimal
}

private fun timerAccentLabel(accent: TimerAccent): Int = when (accent) {
    TimerAccent.THEME_PRIMARY -> R.string.timer_accent_theme
    TimerAccent.ELECTRIC_CYAN -> R.string.timer_accent_cyan
    TimerAccent.SUNSET_AMBER -> R.string.timer_accent_amber
    TimerAccent.EMERALD_PULSE -> R.string.timer_accent_emerald
    TimerAccent.CRIMSON_FOCUS -> R.string.timer_accent_crimson
}
