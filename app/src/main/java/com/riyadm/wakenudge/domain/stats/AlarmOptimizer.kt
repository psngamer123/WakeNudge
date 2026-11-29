package com.riyadm.wakenudge.domain.stats

import java.time.LocalDate
import kotlin.math.roundToInt

enum class MotivationTone { STREAK_ACTIVE, FRESH_START, COMEBACK }

enum class OptimizationKind { REDUCE_SNOOZES, CHECK_HARDWARE_MISSIONS, TUNE_MISSION_COMFORT, BALANCED }

enum class WakeGrade { ELITE, STEADY, BUILDING, RESET }

data class MorningBriefing(
    val motivation: MotivationTone,
    val streakDays: Int,
    val recommendation: OptimizationKind,
    val averageSnoozes: Float,
    val wakeScore: Int = 80,
    val grade: WakeGrade = WakeGrade.STEADY,
    val quoteIndex: Int = 0,
)

object AlarmOptimizer {
    fun analyze(
        stats: WakeStats,
        week: HowItWent,
        dayOfYear: Int = LocalDate.now().dayOfYear,
    ): MorningBriefing {
        val motivation = when {
            stats.currentStreak >= 2 -> MotivationTone.STREAK_ACTIVE
            stats.totalWakeUps == 0 -> MotivationTone.FRESH_START
            else -> MotivationTone.COMEBACK
        }
        val recommendation = when {
            week.backupMissions > 0 || week.missed > 0 -> OptimizationKind.CHECK_HARDWARE_MISSIONS
            stats.averageSnoozes >= 1.5f -> OptimizationKind.REDUCE_SNOOZES
            week.wayOuts > 0 -> OptimizationKind.TUNE_MISSION_COMFORT
            else -> OptimizationKind.BALANCED
        }
        val score = computeWakeScore(stats, week)
        val grade = when {
            score >= 88 -> WakeGrade.ELITE
            score >= 70 -> WakeGrade.STEADY
            score >= 50 -> WakeGrade.BUILDING
            else -> WakeGrade.RESET
        }
        return MorningBriefing(
            motivation = motivation,
            streakDays = stats.currentStreak,
            recommendation = recommendation,
            averageSnoozes = stats.averageSnoozes,
            wakeScore = score,
            grade = grade,
            quoteIndex = dayOfYear.coerceAtLeast(0),
        )
    }

    internal fun computeWakeScore(stats: WakeStats, week: HowItWent): Int {
        if (stats.totalWakeUps == 0 && week.rings == 0) return 80
        var score = 78f
        score += (stats.currentStreak.coerceAtMost(14) * 1.5f)
        score -= (stats.averageSnoozes * 11f)
        score -= (week.missed * 18f)
        score -= (week.wayOuts * 10f)
        score -= (week.backupMissions * 6f)
        if (week.rings > 0 && week.straightUp) score += 8f
        return score.roundToInt().coerceIn(15, 100)
    }
}
