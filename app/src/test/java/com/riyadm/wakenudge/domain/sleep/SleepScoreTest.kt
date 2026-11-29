package com.riyadm.wakenudge.domain.sleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepScoreTest {
    private val min = 60_000L

    private fun summary(
        asleepMin: Long,
        inBedMin: Long,
        latencyMin: Long?,
        deepMin: Long = asleepMin / 4,
        remMin: Long = asleepMin / 4,
        awakeAfterMin: Long = 5L,
        verdict: NightVerdict = NightVerdict.OK,
    ) = NightSummary(
        verdict = verdict,
        stages = emptyList(),
        inBedMs = inBedMin * min,
        asleepMs = asleepMin * min,
        latencyMs = latencyMin?.times(min),
        awakeAfterOnsetMs = awakeAfterMin * min,
        deepMs = deepMin * min,
        lightMs = (asleepMin - deepMin - remMin).coerceAtLeast(0) * min,
        remMs = remMin * min,
        awakeMs = (inBedMin - asleepMin).coerceAtLeast(0) * min,
        short = inBedMin < 60,
    )

    @Test fun `returns null when no sleep estimate exists`() {
        assertNull(SleepScore.of(NightSummary.none(NightVerdict.TOO_LITTLE_DATA, 480 * min, false)))
        assertNull(SleepScore.of(NightSummary.none(NightVerdict.NO_MOVEMENT, 480 * min, false)))
        assertNull(SleepScore.of(summary(asleepMin = 0, inBedMin = 120, latencyMin = null)))
    }

    @Test fun `healthy goal night scores excellent while fragmented short sleep scores much lower`() {
        val healthy = SleepScore.of(
            summary(asleepMin = 470, inBedMin = 490, latencyMin = 12, deepMin = 110, remMin = 115, awakeAfterMin = 4),
            goalMinutes = 480,
        )
        assertNotNull(healthy)
        assertTrue("healthy score $healthy >= 90", healthy!! >= 90)
        assertEquals(SleepScoreBand.EXCELLENT, SleepScore.band(healthy))

        val poor = SleepScore.of(
            summary(asleepMin = 180, inBedMin = 360, latencyMin = 70, deepMin = 15, remMin = 15, awakeAfterMin = 60),
            goalMinutes = 480,
        )
        assertNotNull(poor)
        assertTrue("poor score $poor < 50", poor!! < 50)
        assertEquals(SleepScoreBand.LOW, SleepScore.band(poor))
    }

    @Test fun `band thresholds map cleanly across 0 to 100`() {
        assertEquals(SleepScoreBand.EXCELLENT, SleepScore.band(85))
        assertEquals(SleepScoreBand.GOOD, SleepScore.band(70))
        assertEquals(SleepScoreBand.FAIR, SleepScore.band(50))
        assertEquals(SleepScoreBand.LOW, SleepScore.band(49))
    }

    @Test fun `SleepWeeks averages includes mean sleep score and ignores short nights`() {
        val n1 = Night(1, 0, 480 * min, summary(460, 480, 10), false)
        val n2 = Night(2, 0, 420 * min, summary(360, 420, 20), false)
        val nap = Night(3, 0, 40 * min, summary(30, 40, 5), false)
        val avg = SleepWeeks.averages(listOf(n1, n2, nap), goalMinutes = 480)
        assertEquals(2, avg.nights)
        assertNotNull(avg.score)
        val expected = ((SleepScore.of(n1.summary, 480)!! + SleepScore.of(n2.summary, 480)!!) / 2f).let { kotlin.math.round(it).toInt() }
        assertEquals(expected, avg.score)

        assertNull(SleepWeeks.averages(listOf(nap)).score)
    }
}
