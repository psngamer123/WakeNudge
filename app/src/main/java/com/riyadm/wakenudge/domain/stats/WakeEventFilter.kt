package com.riyadm.wakenudge.domain.stats

import com.riyadm.wakenudge.domain.model.AlarmEvent
import com.riyadm.wakenudge.domain.model.AlarmOutcome
import com.riyadm.wakenudge.domain.model.WakeCheckStatus

enum class ReportOutcomeFilter {
    ALL,
    CLEAN_WAKES,
    SNOOZED,
    MISSED,
}

data class MorningClockHighlights(
    val totalAlarms: Int = 0,
    val cleanWakes: Int = 0,
    val cleanRatePercent: Int = 0,
    val snoozedCount: Int = 0,
    val missedCount: Int = 0,
)

/**
 * Pure filter and summary helper ensuring wake-up reports strictly track real scheduled alarms
 * (excluding any countdown timers or synthetic/non-alarm records).
 */
object WakeEventFilter {
    private val TIMER_LABEL_MARKERS = setOf("timer", "temporizador", "minuteur", "таймер", "计时器")

    /** Returns true when [event] belongs to a real wake-up alarm and not a countdown timer. */
    fun isAlarmEvent(event: AlarmEvent): Boolean {
        if (event.alarmId <= 0L) return false
        val normalizedLabel = event.label.trim().lowercase()
        if (normalizedLabel in TIMER_LABEL_MARKERS && event.scheduledAt <= 0L) return false
        return true
    }

    /** Strips any countdown-timer or synthetic entries before stats and charts are computed. */
    fun excludeTimers(events: List<AlarmEvent>): List<AlarmEvent> = events.filter(::isAlarmEvent)

    /** Applies the user's report outcome filter on top of timer-excluded alarm events. */
    fun filterByOutcome(events: List<AlarmEvent>, filter: ReportOutcomeFilter): List<AlarmEvent> {
        val alarmOnly = excludeTimers(events)
        return when (filter) {
            ReportOutcomeFilter.ALL -> alarmOnly
            ReportOutcomeFilter.CLEAN_WAKES -> alarmOnly.filter {
                it.outcome == AlarmOutcome.DISMISSED &&
                    it.snoozeCount == 0 &&
                    it.wakeCheck != WakeCheckStatus.FAILED
            }
            ReportOutcomeFilter.SNOOZED -> alarmOnly.filter { it.snoozeCount > 0 }
            ReportOutcomeFilter.MISSED -> alarmOnly.filter {
                it.outcome == AlarmOutcome.MISSED ||
                    it.outcome == AlarmOutcome.EMERGENCY_STOPPED ||
                    it.wakeCheck == WakeCheckStatus.FAILED
            }
        }
    }

    fun highlights(events: List<AlarmEvent>): MorningClockHighlights {
        val alarmOnly = excludeTimers(events)
        val total = alarmOnly.size
        if (total == 0) return MorningClockHighlights()
        val clean = alarmOnly.count {
            it.outcome == AlarmOutcome.DISMISSED &&
                it.snoozeCount == 0 &&
                it.wakeCheck != WakeCheckStatus.FAILED
        }
        val snoozed = alarmOnly.count { it.snoozeCount > 0 }
        val missed = alarmOnly.count {
            it.outcome == AlarmOutcome.MISSED ||
                it.outcome == AlarmOutcome.EMERGENCY_STOPPED ||
                it.wakeCheck == WakeCheckStatus.FAILED
        }
        val rate = ((clean * 100.0) / total).toInt().coerceIn(0, 100)
        return MorningClockHighlights(
            totalAlarms = total,
            cleanWakes = clean,
            cleanRatePercent = rate,
            snoozedCount = snoozed,
            missedCount = missed,
        )
    }
}
