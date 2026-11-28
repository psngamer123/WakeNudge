package com.riyadm.wakenudge.domain.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmOptimizerTest {

    private fun stats(
        currentStreak: Int = 0,
        totalWakeUps: Int = 0,
        averageSnoozes: Float = 0f,
    ) = WakeStats(
        currentStreak = currentStreak,
        bestStreak = currentStreak,
        totalWakeUps = totalWakeUps,
        successfulWakeUps = totalWakeUps,
        averageDismissMs = 20_000L,
        averageSnoozes = averageSnoozes,
        checksPassed = 0,
        checksFailed = 0,
        days = emptyList(),
    )

    @Test fun `motivation tone reflects fresh start, comeback, and active streak`() {
        val fresh = AlarmOptimizer.analyze(stats(currentStreak = 0, totalWakeUps = 0), HowItWent())
        assertEquals(MotivationTone.FRESH_START, fresh.motivation)

        val comeback = AlarmOptimizer.analyze(stats(currentStreak = 1, totalWakeUps = 5), HowItWent(rings = 1))
        assertEquals(MotivationTone.COMEBACK, comeback.motivation)

        val streak = AlarmOptimizer.analyze(stats(currentStreak = 4, totalWakeUps = 6), HowItWent(rings = 4))
        assertEquals(MotivationTone.STREAK_ACTIVE, streak.motivation)
        assertEquals(4, streak.streakDays)
    }

    @Test fun `recommendation prioritizes hardware checks, then snoozes, then way-out comfort, then balanced`() {
        val backup = AlarmOptimizer.analyze(
            stats(currentStreak = 2, totalWakeUps = 5, averageSnoozes = 2.0f),
            HowItWent(rings = 5, backupMissions = 1, wayOuts = 1),
        )
        assertEquals(OptimizationKind.CHECK_HARDWARE_MISSIONS, backup.recommendation)

        val missed = AlarmOptimizer.analyze(
            stats(currentStreak = 0, totalWakeUps = 3, averageSnoozes = 3.0f),
            HowItWent(rings = 3, missed = 1),
        )
        assertEquals(OptimizationKind.CHECK_HARDWARE_MISSIONS, missed.recommendation)

        val snoozeHeavy = AlarmOptimizer.analyze(
            stats(currentStreak = 3, totalWakeUps = 7, averageSnoozes = 1.5f),
            HowItWent(rings = 7, wayOuts = 1),
        )
        assertEquals(OptimizationKind.REDUCE_SNOOZES, snoozeHeavy.recommendation)

        val wayOut = AlarmOptimizer.analyze(
            stats(currentStreak = 2, totalWakeUps = 4, averageSnoozes = 0.5f),
            HowItWent(rings = 4, wayOuts = 2),
        )
        assertEquals(OptimizationKind.TUNE_MISSION_COMFORT, wayOut.recommendation)

        val balanced = AlarmOptimizer.analyze(
            stats(currentStreak = 5, totalWakeUps = 5, averageSnoozes = 0.4f),
            HowItWent(rings = 5),
        )
        assertEquals(OptimizationKind.BALANCED, balanced.recommendation)
    }
}
