package com.riyadm.wakenudge.domain.stats

enum class MotivationTone { STREAK_ACTIVE, FRESH_START, COMEBACK }

enum class OptimizationKind { REDUCE_SNOOZES, CHECK_HARDWARE_MISSIONS, TUNE_MISSION_COMFORT, BALANCED }

data class MorningBriefing(
    val motivation: MotivationTone,
    val streakDays: Int,
    val recommendation: OptimizationKind,
    val averageSnoozes: Float,
)

object AlarmOptimizer {
    fun analyze(stats: WakeStats, week: HowItWent): MorningBriefing {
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
        return MorningBriefing(
            motivation = motivation,
            streakDays = stats.currentStreak,
            recommendation = recommendation,
            averageSnoozes = stats.averageSnoozes,
        )
    }
}
