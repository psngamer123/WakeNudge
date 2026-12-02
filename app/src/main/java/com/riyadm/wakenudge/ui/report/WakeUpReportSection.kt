package com.riyadm.wakenudge.ui.report

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.riyadm.wakenudge.R
import com.riyadm.wakenudge.core.TimeText
import com.riyadm.wakenudge.domain.model.EscapeEvent
import com.riyadm.wakenudge.domain.model.EscapeOutcome
import com.riyadm.wakenudge.domain.model.EscapeReason
import com.riyadm.wakenudge.domain.model.WakeCheck
import com.riyadm.wakenudge.domain.stats.AlarmOptimizer
import com.riyadm.wakenudge.domain.stats.HowItWent
import com.riyadm.wakenudge.domain.stats.MorningBriefing
import com.riyadm.wakenudge.domain.stats.MorningClockHighlights
import com.riyadm.wakenudge.domain.stats.MotivationTone
import com.riyadm.wakenudge.domain.stats.OptimizationKind
import com.riyadm.wakenudge.domain.stats.ReportOutcomeFilter
import com.riyadm.wakenudge.domain.stats.WakeGrade
import com.riyadm.wakenudge.ui.components.ConfirmDialog
import com.riyadm.wakenudge.ui.theme.WakeMotion
import com.riyadm.wakenudge.ui.report.wakeup.DailyReportSheet
import com.riyadm.wakenudge.ui.report.wakeup.WakeUpReportUiState
import com.riyadm.wakenudge.ui.report.wakeup.WakeUpReportViewModel
import com.riyadm.wakenudge.ui.report.wakeup.WakeWeekChart
import com.riyadm.wakenudge.ui.util.Formatters
import com.riyadm.wakenudge.ui.util.currentLocale
import com.riyadm.wakenudge.ui.util.rememberIs24Hour
import java.time.Instant
import java.time.ZoneId

/** Wake-up report: the week at a glance, then the morning record (streaks, checks, how it went, clear). */
@Composable
fun WakeUpReportSection(
    modifier: Modifier = Modifier,
    onOpenSleepSounds: () -> Unit = {},
    onOpenSmartBulb: () -> Unit = {},
    viewModel: WakeUpReportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    val is24 = rememberIs24Hour(state.settings.timeFormat)

    if (!state.loaded || state.week == null || state.stats == null) {
        Box(modifier.fillMaxSize())
        return
    }
    val week = state.week!!
    val locale = currentLocale()
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "alarms-only-filter-bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth().testTag("report_no_timers_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.report_alarms_only_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ReportOutcomeFilter.entries, key = { it.name }) { filter ->
                        FilterChip(
                            selected = state.outcomeFilter == filter,
                            onClick = { viewModel.setOutcomeFilter(filter) },
                            label = { Text(stringResource(outcomeFilterLabel(filter))) },
                            modifier = Modifier.testTag("report_filter_${filter.name.lowercase()}"),
                        )
                    }
                }
            }
        }
        if (state.highlights.totalAlarms > 0) {
            item(key = "morning-highlights-strip") {
                MorningHighlightsStrip(state.highlights)
            }
        }
        item {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReportWeekPicker(
                        start = week.start,
                        weeksBack = (java.time.LocalDate.now().toEpochDay() - week.start.toEpochDay()).coerceAtLeast(0) / 7,
                        canGoForward = state.canGoNext,
                        onPrevious = viewModel::previousWeek,
                        onNext = viewModel::nextWeek,
                        detail = pluralStringResource(R.plurals.wakereport_mornings_count, week.wakeUpCount, week.wakeUpCount),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Headline(
                            label = stringResource(R.string.wakereport_avg_wake_time),
                            value = week.averageWakeUpTime?.let { TimeText.format(it, is24, locale) } ?: "–",
                            modifier = Modifier.weight(1f),
                        )
                        Headline(
                            label = stringResource(R.string.wakereport_avg_time_to_wake),
                            value = week.averageTimeToWakeMs?.let { TimeText.duration(it) } ?: "–",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (week.wakeUpCount == 0) {
                        Text(
                            stringResource(if (state.isThisWeek) R.string.wakereport_no_mornings else R.string.wakereport_no_mornings_week),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    WakeWeekChart(week = week, today = state.today, is24 = is24, onDayClick = viewModel::openDaily)
                    Button(
                        onClick = {
                            viewModel.openDaily(
                                when {
                                    state.isThisWeek -> state.today
                                    else -> week.days.lastOrNull { it.wakeUp != null }?.date ?: week.start
                                },
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.wakereport_view_daily)) }
                }
            }
        }
        state.pendingChecks.forEach { pending ->
            item(key = "check-${pending.check.alarmId}") {
                PendingCheckCard(state, pending, viewModel::cancelCheck)
            }
        }
        if (state.howWeek.rings > 0) {
            item { HowItWentCard(state.howToday, state.howWeek) }
        }
        item(key = "briefing-optimizer") {
            val briefing = remember(state.stats, state.howWeek) {
                AlarmOptimizer.analyze(state.stats!!, state.howWeek)
            }
            MorningBriefingCard(
                briefing = briefing,
                onOpenSleepSounds = onOpenSleepSounds,
                onOpenSmartBulb = onOpenSmartBulb,
            )
        }
        item(key = "escape-audit-table") {
            EscapeAuditTableCard(
                events = state.escapeEvents,
                zone = state.zone,
                is24 = is24,
                onClear = viewModel::clearEscapeAudit,
            )
        }
        item { StreakCard(state.stats!!.currentStreak, state.stats!!.bestStreak) }
        if (state.stats!!.totalWakeUps > 0) {
            item {
                TextButton(onClick = { confirmClear = true }) {
                    Icon(Icons.Outlined.DeleteSweep, null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(stringResource(R.string.wakereport_clear_history))
                }
            }
        }
    }
    state.dailyReport?.let { day ->
        DailyReportSheet(day = day, zone = state.zone, is24 = is24, onDismiss = viewModel::closeDaily)
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.morning_clear_title),
            text = stringResource(R.string.morning_clear_body),
            confirmLabel = stringResource(R.string.morning_clear),
            onConfirm = viewModel::clearHistory,
            onDismiss = { confirmClear = false },
            destructive = true,
        )
    }
}

@Composable
private fun Headline(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PendingCheckCard(state: WakeUpReportUiState, pending: com.riyadm.wakenudge.ui.report.wakeup.PendingCheck, onCancel: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val is24 = rememberIs24Hour(state.settings.timeFormat)
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.NotificationsActive, null, tint = scheme.onTertiaryContainer)
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(stringResource(R.string.morning_check_pending), style = MaterialTheme.typography.titleMedium, color = scheme.onTertiaryContainer)
                Text(
                    if (pending.check.phase == WakeCheck.Phase.WAITING) {
                        stringResource(
                            R.string.morning_check_waiting,
                            TimeText.format(Instant.ofEpochMilli(pending.check.promptAt).atZone(state.zone).toLocalTime(), is24),
                        )
                    } else {
                        stringResource(R.string.morning_check_prompted)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onTertiaryContainer,
                )
            }
            if (pending.cancellable) {
                TextButton(onClick = { onCancel(pending.check.alarmId) }) { Text(stringResource(R.string.action_cancel_check)) }
            }
        }
    }
}

@Composable
private fun HowItWentCard(today: HowItWent, week: HowItWent) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.morning_how_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (today.rings > 0) HowItWentLines(stringResource(R.string.morning_how_today), today)
            HowItWentLines(stringResource(R.string.morning_how_week), week)
            Text(stringResource(R.string.morning_how_local), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun HowItWentLines(title: String, how: HowItWent) {
    val scheme = MaterialTheme.colorScheme
    Text(
        title + " · " + pluralStringResource(R.plurals.morning_how_rings, how.rings, how.rings),
        style = MaterialTheme.typography.titleSmall,
        color = scheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
    val lines = buildList {
        if (how.backupMissions > 0) add(pluralStringResource(R.plurals.morning_how_backup_mission, how.backupMissions, how.backupMissions))
        if (how.wayOuts > 0) add(pluralStringResource(R.plurals.morning_how_way_out, how.wayOuts, how.wayOuts))
        if (how.missed > 0) add(pluralStringResource(R.plurals.morning_how_missed, how.missed, how.missed))
        if (how.pauses > 0) add(pluralStringResource(R.plurals.morning_how_pauses, how.pauses, how.pauses))
        if (how.resumes > 0) add(pluralStringResource(R.plurals.morning_how_resumes, how.resumes, how.resumes))
        if (how.pullBacks > 0) add(pluralStringResource(R.plurals.morning_how_pull_backs, how.pullBacks, how.pullBacks))
        if (how.mutes > 0) add(pluralStringResource(R.plurals.morning_how_mutes, how.mutes, how.mutes))
    }
    if (how.straightUp || lines.isEmpty()) {
        Text(stringResource(R.string.morning_how_clean), style = MaterialTheme.typography.bodyMedium)
    } else {
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun StreakCard(current: Int, best: Int) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalFireDepartment, null, tint = if (current > 0) scheme.primary else scheme.outline)
            Spacer(Modifier.padding(horizontal = 6.dp))
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text("$current", style = MaterialTheme.typography.headlineLarge)
                Text(pluralStringResource(R.plurals.morning_streak_days, current, current), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.morning_streak_best, best), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MorningBriefingCard(
    briefing: MorningBriefing,
    onOpenSleepSounds: () -> Unit,
    onOpenSmartBulb: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val quotes = stringArrayResource(R.array.morning_daily_quotes)
    val dailyQuote = quotes.getOrNull(briefing.quoteIndex % quotes.size.coerceAtLeast(1)).orEmpty()
    val motivationText = when (briefing.motivation) {
        MotivationTone.STREAK_ACTIVE -> stringResource(R.string.morning_motivation_streak, briefing.streakDays)
        MotivationTone.FRESH_START -> stringResource(R.string.morning_motivation_fresh)
        MotivationTone.COMEBACK -> stringResource(R.string.morning_motivation_comeback)
    }
    val optText = when (briefing.recommendation) {
        OptimizationKind.REDUCE_SNOOZES -> stringResource(R.string.morning_opt_snooze_tip, briefing.averageSnoozes)
        OptimizationKind.CHECK_HARDWARE_MISSIONS -> stringResource(R.string.morning_opt_backup_tip)
        OptimizationKind.TUNE_MISSION_COMFORT -> stringResource(R.string.morning_opt_wayout_tip)
        OptimizationKind.BALANCED -> stringResource(R.string.morning_opt_clean_tip)
    }
    val gradeLabel = stringResource(
        when (briefing.grade) {
            WakeGrade.ELITE -> R.string.morning_grade_elite
            WakeGrade.STEADY -> R.string.morning_grade_steady
            WakeGrade.BUILDING -> R.string.morning_grade_building
            WakeGrade.RESET -> R.string.morning_grade_reset
        },
    )
    val sweep by animateFloatAsState(
        targetValue = (briefing.wakeScore / 100f).coerceIn(0f, 1f) * 360f,
        animationSpec = WakeMotion.defaultEffects(),
        label = "wakeScoreSweep",
    )

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().testTag("morning_briefing_card"),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = scheme.onPrimaryContainer)
                        Text(
                            stringResource(R.string.morning_motivation_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onPrimaryContainer,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.surface.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = "${stringResource(R.string.morning_score_label)} · $gradeLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Text(motivationText, style = MaterialTheme.typography.bodyMedium, color = scheme.onPrimaryContainer)
                }
                Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = scheme.onPrimaryContainer.copy(alpha = 0.16f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke,
                        )
                        drawArc(
                            color = scheme.primary,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            style = stroke,
                        )
                    }
                    Text(
                        text = "${briefing.wakeScore}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onPrimaryContainer,
                    )
                }
            }
            if (dailyQuote.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.surface.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "“$dailyQuote”",
                        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                        color = scheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.morning_optimizer_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onPrimaryContainer,
                )
                Text(optText, style = MaterialTheme.typography.bodySmall, color = scheme.onPrimaryContainer.copy(alpha = 0.88f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onOpenSleepSounds,
                    modifier = Modifier.weight(1f).testTag("report_sleep_sounds_btn"),
                ) {
                    Icon(Icons.Outlined.Bedtime, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.morning_opt_sleep_sounds), maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onOpenSmartBulb,
                    modifier = Modifier.weight(1f).testTag("report_smart_bulb_btn"),
                ) {
                    Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.morning_opt_smart_bulb), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun EscapeAuditTableCard(
    events: List<EscapeEvent>,
    zone: ZoneId,
    is24: Boolean,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val locale = currentLocale()
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().testTag("escape_audit_table_card"),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Shield, contentDescription = null, tint = scheme.primary)
                    Text(
                        text = stringResource(R.string.escape_table_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                if (events.isNotEmpty()) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.escape_table_clear))
                    }
                }
            }
            Text(
                text = stringResource(R.string.escape_table_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            if (events.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.escape_table_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Surface(color = scheme.surfaceContainerHighest) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    stringResource(R.string.escape_col_time),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1.1f),
                                )
                                Text(
                                    stringResource(R.string.escape_col_reason),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1.2f),
                                )
                                Text(
                                    stringResource(R.string.escape_col_status),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(0.9f),
                                )
                            }
                        }
                        val visibleEvents = events.take(15)
                        visibleEvents.forEachIndexed { idx, event ->
                            if (idx > 0) HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                            val zoned = Instant.ofEpochMilli(event.timestampMillis).atZone(zone)
                            val timeLabel = "${Formatters.dateShort(zoned.toLocalDate())} ${TimeText.format(zoned.toLocalTime(), is24, locale)}"
                            val badgeColors = when (event.outcome) {
                                EscapeOutcome.FAILED_ALARM -> scheme.errorContainer to scheme.onErrorContainer
                                EscapeOutcome.RE_RANG -> scheme.tertiaryContainer to scheme.onTertiaryContainer
                                EscapeOutcome.PULLED_BACK -> scheme.secondaryContainer to scheme.onSecondaryContainer
                                EscapeOutcome.BYPASSED -> scheme.surfaceVariant to scheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1.1f)) {
                                    Text(timeLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    if (event.alarmLabel.isNotBlank()) {
                                        Text(
                                            event.alarmLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(escapeReasonLabel(event.reason)),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1.2f),
                                )
                                Box(Modifier.weight(0.9f)) {
                                    Surface(shape = RoundedCornerShape(10.dp), color = badgeColors.first) {
                                        Text(
                                            text = stringResource(escapeOutcomeLabel(event.outcome)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColors.second,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun escapeReasonLabel(reason: EscapeReason): Int = when (reason) {
    EscapeReason.WAKE_CHECK_EXITED -> R.string.escape_reason_check_exit
    EscapeReason.WAKE_CHECK_TIMED_OUT -> R.string.escape_reason_check_timeout
    EscapeReason.LEFT_WHILE_RINGING -> R.string.escape_reason_left_ring
    EscapeReason.PROCESS_KILLED_OR_REBOOTED -> R.string.escape_reason_killed
    EscapeReason.EMERGENCY_STOP -> R.string.escape_reason_emergency
    EscapeReason.WAY_OUT_USED -> R.string.escape_reason_way_out
    EscapeReason.MISSED_TIMEOUT -> R.string.escape_reason_missed
}

private fun escapeOutcomeLabel(outcome: EscapeOutcome): Int = when (outcome) {
    EscapeOutcome.FAILED_ALARM -> R.string.escape_outcome_failed
    EscapeOutcome.RE_RANG -> R.string.escape_outcome_rerang
    EscapeOutcome.PULLED_BACK -> R.string.escape_outcome_pulled
    EscapeOutcome.BYPASSED -> R.string.escape_outcome_bypassed
}

private fun outcomeFilterLabel(filter: ReportOutcomeFilter): Int = when (filter) {
    ReportOutcomeFilter.ALL -> R.string.report_filter_all
    ReportOutcomeFilter.CLEAN_WAKES -> R.string.report_filter_clean
    ReportOutcomeFilter.SNOOZED -> R.string.report_filter_snoozed
    ReportOutcomeFilter.MISSED -> R.string.report_filter_missed
}

@Composable
private fun MorningHighlightsStrip(h: MorningClockHighlights) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().testTag("report_highlights_strip"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            HighlightMetric("${h.cleanRatePercent}%", stringResource(R.string.report_metric_clean_rate), scheme.primary)
            HighlightMetric("${h.cleanWakes}", stringResource(R.string.report_metric_clean_wakes), scheme.tertiary)
            HighlightMetric("${h.snoozedCount}", stringResource(R.string.report_metric_snoozed), scheme.secondary)
            HighlightMetric("${h.missedCount}", stringResource(R.string.report_metric_missed), scheme.error)
        }
    }
}

@Composable
private fun HighlightMetric(value: String, label: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
