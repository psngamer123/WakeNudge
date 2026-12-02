package com.riyadm.wakenudge.engine

import com.riyadm.wakenudge.core.TimeText
import com.riyadm.wakenudge.domain.model.AlarmEvent
import com.riyadm.wakenudge.domain.model.AlarmOutcome
import com.riyadm.wakenudge.domain.model.Difficulty
import com.riyadm.wakenudge.domain.model.WakeCheckStatus
import com.riyadm.wakenudge.domain.stats.ReportOutcomeFilter
import com.riyadm.wakenudge.domain.stats.WakeEventFilter
import com.riyadm.wakenudge.missions.balance.BalanceHoldLogic
import com.riyadm.wakenudge.missions.camera.CameraCalibration
import com.riyadm.wakenudge.missions.camera.LightQuality
import com.riyadm.wakenudge.missions.logic.EquationCheckGame
import com.riyadm.wakenudge.missions.odd.OddOneOutGame
import com.riyadm.wakenudge.missions.sensors.BedGuardStatus
import com.riyadm.wakenudge.missions.sensors.BedPostureGuard
import com.riyadm.wakenudge.missions.word.WordScrambleGame
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V16FeaturesTest {

    @Test
    fun wordScrambleGeneratesScrambledAndValidatesSolution() {
        val rng = Random(42)
        val pool = listOf("WAKE", "DAWN", "FOCUS", "SUNRISE", "BALANCE")
        val round = WordScrambleGame.nextRound(pool, Difficulty.EASY, random = rng)
        assertTrue(round.target.length in 4..5)
        assertEquals(round.target.length, round.scrambled.size)
        assertNotEquals(round.target.toList(), round.scrambled)

        // Build the exact index mapping to solve the target word
        val used = BooleanArray(round.scrambled.size)
        val solutionIndices = round.target.map { ch ->
            val idx = round.scrambled.indices.first { !used[it] && round.scrambled[it] == ch }
            used[idx] = true
            idx
        }
        assertTrue(WordScrambleGame.isSolved(round.target, solutionIndices, round.scrambled))
        assertFalse(WordScrambleGame.isSolved(round.target, solutionIndices.reversed(), round.scrambled))
    }

    @Test
    fun oddOneOutRespectsDifficultyAndNonRepeatingPairs() {
        val rng = Random(7)
        assertEquals(3, OddOneOutGame.nextRound(Difficulty.EASY, random = rng).gridSize)
        assertEquals(4, OddOneOutGame.nextRound(Difficulty.MEDIUM, random = rng).gridSize)
        assertEquals(5, OddOneOutGame.nextRound(Difficulty.HARD, random = rng).gridSize)

        val first = OddOneOutGame.nextRound(Difficulty.MEDIUM, lastPairIndex = -1, random = rng)
        val second = OddOneOutGame.nextRound(Difficulty.MEDIUM, lastPairIndex = first.pairIndex, random = rng)
        assertNotEquals(first.pairIndex, second.pairIndex)
        assertTrue(first.isOdd(first.oddCell))
        val otherCell = (first.oddCell + 1) % first.totalCells
        assertFalse(first.isOdd(otherCell))
    }

    @Test
    fun equationCheckGeneratesTrueAndFalseEquationsConsistently() {
        val rng = Random(99)
        var sawTrue = false
        var sawFalse = false
        for (diff in Difficulty.entries) {
            repeat(25) {
                val eq = EquationCheckGame.nextEquation(diff, rng)
                assertEquals(eq.displayedAnswer == eq.exactAnswer, eq.isTrue)
                assertTrue(eq.formatted.contains("="))
                if (eq.isTrue) sawTrue = true else sawFalse = true
            }
        }
        assertTrue(sawTrue)
        assertTrue(sawFalse)
    }

    @Test
    fun balanceHoldAdvancesInsideTargetAndDecaysOutside() {
        val logic = BalanceHoldLogic(Difficulty.EASY, Random(12))
        // Place bubble directly on target and step through full duration
        logic.updateFromPointer(logic.targetX, logic.targetY)
        assertTrue(logic.isInsideTarget())
        assertFalse(logic.step(logic.holdDurationMs / 2))
        assertTrue(logic.holdProgress > 0.45f)

        // Move bubble far away from target -> progress decays
        val beforeDecay = logic.holdProgress
        logic.updateFromPointer(-logic.targetX * 1.5f, -logic.targetY * 1.5f)
        if (!logic.isInsideTarget()) {
            logic.step(400L)
            assertTrue(logic.holdProgress < beforeDecay)
        }

        // Return to target and finish holding
        logic.updateFromPointer(logic.targetX, logic.targetY)
        assertTrue(logic.step(logic.holdDurationMs))
        assertEquals(1f, logic.holdProgress, 0.001f)
    }

    @Test
    fun timeTextFormatsThreeDigitMillisecondsAndParts() {
        assertEquals("00:00.000", TimeText.clockDurationMillis(0L))
        assertEquals("01:05.042", TimeText.clockDurationMillis(65_042L))
        assertEquals("1:02:03.907", TimeText.clockDurationMillis(3_723_907L))
        assertEquals("00:09" to ".085", TimeText.clockDurationParts(9_085L, threeDigitMillis = true))
        assertEquals("00:09" to ".08", TimeText.clockDurationParts(9_085L, threeDigitMillis = false))
    }

    @Test
    fun wakeEventFilterExcludesTimersAndComputesOutcomeHighlights() {
        val clean = AlarmEvent(
            id = 1, alarmId = 10, label = "Morning", scheduledAt = 1000L, firedAt = 1000L,
            endedAt = 5000L, outcome = AlarmOutcome.DISMISSED, snoozeCount = 0, wakeCheck = WakeCheckStatus.PASSED,
        )
        val snoozed = AlarmEvent(
            id = 2, alarmId = 11, label = "Work", scheduledAt = 2000L, firedAt = 2000L,
            endedAt = 9000L, outcome = AlarmOutcome.DISMISSED, snoozeCount = 2,
        )
        val missed = AlarmEvent(
            id = 3, alarmId = 12, label = "Gym", scheduledAt = 3000L, firedAt = 3000L,
            endedAt = 10_000L, outcome = AlarmOutcome.MISSED,
        )
        val timerNoise = AlarmEvent(
            id = 4, alarmId = 0L, label = "Timer", scheduledAt = 0L, firedAt = 4000L,
            endedAt = 4500L, outcome = AlarmOutcome.DISMISSED,
        )
        val negativeTimer = AlarmEvent(
            id = 5, alarmId = -1L, label = "Temporizador", scheduledAt = 0L, firedAt = 4500L,
            endedAt = 5000L, outcome = AlarmOutcome.DISMISSED,
        )

        val all = listOf(clean, snoozed, missed, timerNoise, negativeTimer)
        val alarmsOnly = WakeEventFilter.excludeTimers(all)
        assertEquals(3, alarmsOnly.size)
        assertEquals(listOf(clean), WakeEventFilter.filterByOutcome(all, ReportOutcomeFilter.CLEAN_WAKES))
        assertEquals(listOf(snoozed), WakeEventFilter.filterByOutcome(all, ReportOutcomeFilter.SNOOZED))
        assertEquals(listOf(missed), WakeEventFilter.filterByOutcome(all, ReportOutcomeFilter.MISSED))

        val highlights = WakeEventFilter.highlights(all)
        assertEquals(3, highlights.totalAlarms)
        assertEquals(1, highlights.cleanWakes)
        assertEquals(33, highlights.cleanRatePercent)
        assertEquals(1, highlights.snoozedCount)
        assertEquals(1, highlights.missedCount)
    }

    @Test
    fun cameraCalibrationAdaptsToDarkAndBrightRoomsAndUpdatesGuard() {
        val dimRoom = CameraCalibration.autoCalibrateFromRoom(ambientLuma = 18.0, ambientStdDev = 10.0, baselineNoiseDiff = 0.6)
        assertTrue(dimRoom.lightThreshold <= 9)
        assertTrue(dimRoom.autoTorch)
        assertTrue(dimRoom.photoMatchOffset < 0f)

        val brightRoom = CameraCalibration.autoCalibrateFromRoom(ambientLuma = 180.0, ambientStdDev = 45.0, baselineNoiseDiff = 0.8)
        assertTrue(brightRoom.lightThreshold >= 20)
        assertFalse(brightRoom.autoTorch)
        assertTrue(brightRoom.photoMatchOffset > 0f)

        assertEquals(LightQuality.TOO_DARK, CameraCalibration.classifyLight(5.0, lightThreshold = 12))
        assertEquals(LightQuality.OPTIMAL, CameraCalibration.classifyLight(95.0, lightThreshold = 12))
        assertEquals(LightQuality.BRIGHT, CameraCalibration.classifyLight(210.0, lightThreshold = 12))

        val low = CameraCalibration.adjustedPhotoThreshold(Difficulty.EASY, -0.50f)
        val high = CameraCalibration.adjustedPhotoThreshold(Difficulty.HARD, 0.50f)
        assertTrue(low in 0.48f..0.88f)
        assertTrue(high in 0.48f..0.88f)

        // Verify BedPostureGuard respects calibrated thresholds
        val guard = BedPostureGuard()
        guard.updateCalibration(lightThreshold = 6, motionThreshold = 1.2f)
        guard.onCameraSample(nowMs = 1_000L, meanLuma = 8.0, lumaStdDev = 10.0, frameDiff = 1.5)
        assertEquals(BedGuardStatus.OK, guard.status(strictPosture = false, cameraAssistActive = true, nowMs = 1_500L))

        guard.updateCalibration(lightThreshold = 24, motionThreshold = 4.0f)
        guard.onCameraSample(nowMs = 2_000L, meanLuma = 16.0, lumaStdDev = 10.0, frameDiff = 2.0)
        assertEquals(BedGuardStatus.CAMERA_STATIC_OR_DARK, guard.status(strictPosture = false, cameraAssistActive = true, nowMs = 2_500L))
    }
}
