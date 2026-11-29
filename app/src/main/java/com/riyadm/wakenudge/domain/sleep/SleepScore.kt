package com.riyadm.wakenudge.domain.sleep

import kotlin.math.pow
import kotlin.math.roundToInt

/** Quality band for a 0–100 sleep score. */
enum class SleepScoreBand { EXCELLENT, GOOD, FAIR, LOW }

/**
 * Computes a transparent 0–100 Sleep Score for a tracked night from its [NightSummary].
 * Returns `null` whenever no sleep estimate exists (e.g. too little data, no movement, or no sleep onset found),
 * preserving WakeNudge's guarantee never to fabricate numbers without evidence.
 */
object SleepScore {
    const val DEFAULT_GOAL_MINUTES = 480

    fun of(summary: NightSummary, goalMinutes: Int = DEFAULT_GOAL_MINUTES): Int? {
        val latencyMs = summary.latencyMs ?: return null
        if (!summary.hasEstimate || summary.asleepMs <= 0L || summary.inBedMs <= 0L) return null

        val safeGoalMin = goalMinutes.coerceIn(120, 1_080).toFloat()
        val asleepMin = summary.asleepMs / 60_000f
        val durationRatio = (asleepMin / safeGoalMin).coerceAtLeast(0f)

        // 1. Duration vs sleep goal (0..45 pts)
        val durationPts = when {
            durationRatio in 0.90f..1.15f -> 45f
            durationRatio < 0.90f -> 45f * (durationRatio / 0.90f).pow(1.25f)
            else -> (45f - (durationRatio - 1.15f) * 30f).coerceAtLeast(25f)
        }

        // 2. Sleep efficiency: asleep / in-bed ratio (0..25 pts)
        val efficiency = (summary.asleepMs.toFloat() / summary.inBedMs.toFloat()).coerceIn(0f, 1f)
        val efficiencyPts = (((efficiency - 0.50f) / 0.40f).coerceIn(0f, 1f)) * 25f

        // 3. Sleep onset latency (0..15 pts)
        val latencyMin = (latencyMs / 60_000f).coerceAtLeast(0f)
        val latencyPts = when {
            latencyMin < 5f -> 12f
            latencyMin <= 25f -> 15f
            latencyMin <= 60f -> 15f - ((latencyMin - 25f) / 35f) * 10f
            else -> (5f - ((latencyMin - 60f) / 30f) * 5f).coerceAtLeast(0f)
        }

        // 4. Restorative architecture (Deep + REM share, 0..10 pts) + Continuity (low wake after onset, 0..5 pts)
        val restorativeShare = ((summary.deepMs + summary.remMs).toFloat() / summary.asleepMs.toFloat()).coerceIn(0f, 1f)
        val restorativePts = (((restorativeShare - 0.10f) / 0.25f).coerceIn(0f, 1f)) * 10f

        val awakeAfterMin = (summary.awakeAfterOnsetMs / 60_000f).coerceAtLeast(0f)
        val continuityPts = when {
            awakeAfterMin <= 10f -> 5f
            awakeAfterMin >= 50f -> 0f
            else -> 5f * (1f - (awakeAfterMin - 10f) / 40f)
        }

        return (durationPts + efficiencyPts + latencyPts + restorativePts + continuityPts)
            .roundToInt()
            .coerceIn(0, 100)
    }

    fun band(score: Int): SleepScoreBand = when {
        score >= 85 -> SleepScoreBand.EXCELLENT
        score >= 70 -> SleepScoreBand.GOOD
        score >= 50 -> SleepScoreBand.FAIR
        else -> SleepScoreBand.LOW
    }

    /** Mean sleep score over main, non-short nights that have a valid estimate. */
    fun average(nights: Collection<Night>, goalMinutes: Int = DEFAULT_GOAL_MINUTES): Int? {
        val scores = nights.filter { !it.short && it.summary.hasEstimate }
            .mapNotNull { of(it.summary, goalMinutes) }
        return if (scores.isEmpty()) null else (scores.sum().toFloat() / scores.size).roundToInt().coerceIn(0, 100)
    }
}
