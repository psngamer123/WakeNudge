package com.riyadm.wakenudge.engine

import com.riyadm.wakenudge.core.WakeJson
import com.riyadm.wakenudge.data.backup.CountingSurfaces
import com.riyadm.wakenudge.data.backup.RecordingScheduler
import com.riyadm.wakenudge.data.backup.SilentLog
import com.riyadm.wakenudge.domain.model.Alarm
import com.riyadm.wakenudge.domain.model.AntiOversleepSettings
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.domain.model.MissionType
import com.riyadm.wakenudge.domain.model.SnoozeSettings
import com.riyadm.wakenudge.engine.notify.Notifier
import com.riyadm.wakenudge.missions.math.MathHint
import com.riyadm.wakenudge.missions.sensors.BedGuardStatus
import com.riyadm.wakenudge.missions.sensors.BedPostureGuard
import com.riyadm.wakenudge.missions.sensors.StepCounterTracker
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verifies v1.5 anti-cheat, step burst clamping, math range hints, auto-mute during missions, and 1-tap test exit. */
class V15FeaturesTest {

    @Test
    fun `step counter clamps sudden hardware burst spikes and absorbs uncredited posture blocks`() {
        val tracker = StepCounterTracker()
        // Initial baseline reading
        assertEquals(0, tracker.onCounter(100f, elapsedMs = 1_000L, allowCredit = true))
        // Sudden +20 burst in 1 second must be clamped (<= 4 steps) and flagged
        val afterBurst = tracker.onCounter(120f, elapsedMs = 2_000L, allowCredit = true)
        assertTrue("Burst of 20 in 1s must be clamped, got $afterBurst", afterBurst <= 4)
        assertTrue(tracker.burstClamped)

        // While lying in bed (allowCredit = false), steps are absorbed into baseline and not credited
        val whileBlocked = tracker.onCounter(126f, elapsedMs = 5_000L, allowCredit = false)
        assertEquals(afterBurst, whileBlocked)

        // Normal walking pace (+2 steps in 1.2s) after standing up credits cleanly
        val afterRealWalk = tracker.onCounter(128f, elapsedMs = 6_200L, allowCredit = true)
        assertEquals(afterBurst + 2, afterRealWalk)
        assertFalse(tracker.burstClamped)
    }

    @Test
    fun `bed posture guard blocks flat in bed, covered blanket, and dark static camera, but allows upright motion`() {
        val guard = BedPostureGuard()
        // Lying flat on mattress (gravity on Z axis)
        repeat(10) { guard.onAccelerometer(0.1f, 0.2f, 9.75f) }
        assertEquals(BedGuardStatus.FLAT_IN_BED, guard.status(strictPosture = true, cameraAssistActive = false, nowMs = 1_000L))

        // Covered by blanket (proximity near 0 cm)
        repeat(10) { guard.onAccelerometer(0.2f, 9.6f, 1.0f) }
        guard.onProximity(distanceCm = 0.0f, maxRangeCm = 5.0f)
        assertEquals(BedGuardStatus.COVERED_BLANKET, guard.status(strictPosture = true, cameraAssistActive = false, nowMs = 1_500L))

        // Uncovered & upright -> OK without camera assist
        guard.onProximity(distanceCm = 5.0f, maxRangeCm = 5.0f)
        assertEquals(BedGuardStatus.OK, guard.status(strictPosture = true, cameraAssistActive = false, nowMs = 2_000L))

        // With camera assist: dark static frame rejected
        guard.onCameraSample(nowMs = 2_500L, meanLuma = 5.0, lumaStdDev = 1.0, frameDiff = 0.5)
        assertEquals(BedGuardStatus.CAMERA_STATIC_OR_DARK, guard.status(strictPosture = true, cameraAssistActive = true, nowMs = 3_000L))

        // Lit moving camera frame accepted
        guard.onCameraSample(nowMs = 3_500L, meanLuma = 80.0, lumaStdDev = 22.0, frameDiff = 12.0)
        assertEquals(BedGuardStatus.OK, guard.status(strictPosture = true, cameraAssistActive = true, nowMs = 3_800L))
    }

    @Test
    fun `math range hint produces accurate non-spoiler brackets and parity`() {
        for (answer in listOf(-47, -3, 0, 7, 42, 139, 864)) {
            val hint = MathHint.forAnswer(answer)
            assertTrue("rangeMin (${hint.rangeMin}) < answer ($answer)", hint.rangeMin < answer)
            assertTrue("answer ($answer) < rangeMax (${hint.rangeMax})", answer < hint.rangeMax)
            assertEquals(kotlin.math.abs(answer) % 10, hint.lastDigit)
            assertEquals(answer % 2 == 0, hint.isEven)
        }
    }

    @Test
    fun `auto mute silences during mission without spending mute budget and test exit stops only test rings`() = runBlocking {
        val clock = TestClock()
        val alarms = MemoryAlarms()
        val history = MemoryHistory()
        val store = RingSessionStore()
        val runtime = realRuntime()
        val notifier = mockk<Notifier>(relaxed = true)
        val pending = mockk<PendingAlarms>(relaxed = true).also {
            every { it.setAlarmClock(any(), any(), any(), any(), any(), any()) } returns true
        }
        val controller = RingController(
            store, alarms, history, MemoryTimers(), MemorySettings(), RecordingScheduler(),
            mockk(relaxed = true), pending, runtime, clock, notifier, CountingSurfaces(), SilentLog(),
        )
        val alarm = alarms.add(
            Alarm(
                label = "Morning",
                hour = 7,
                minute = 0,
                repeatDaysMask = Alarm.EVERY_DAY_MASK,
                missions = listOf(MissionConfig(MissionType.MATH)),
                snooze = SnoozeSettings(enabled = false),
                antiOversleep = AntiOversleepSettings(muteBudget = 2, muteSeconds = 20, backupEnabled = false),
            ),
        )

        // Primary alarm: auto-mute silences via missionQuietUntil without consuming mutesUsed
        val primary = controller.begin(controller.onAlarmFired(alarm.id, clock.now)!!)!!
        controller.enterMissionAudioQuiet(autoMute = true)
        assertTrue(store.current!!.missionQuietUntil > clock.elapsedMillis())
        assertEquals(0, store.current!!.mutesUsed)
        assertEquals(0L, store.current!!.silencedUntil)

        // exitTestAlarm must refuse non-test alarms
        assertFalse(controller.exitTestAlarm(RingTarget.of(primary)))
        assertEquals(primary.eventId, store.current?.eventId)

        // After 16 seconds without mission input, missionQuietUntil expires in tick()
        clock.now += 16_000L
        controller.tick()
        assertEquals(0L, store.current!!.missionQuietUntil)

        // Test alarm: exitTestAlarm terminates immediately in 1 tap
        store.set(null)
        runtime.testAlarmJson = WakeJson.instance.encodeToString(Alarm.serializer(), alarm)
        val testSession = controller.begin(RingRequest(alarm.id, -1L, clock.now, RingKind.TEST))!!
        assertTrue(testSession.isTest)
        assertTrue(controller.exitTestAlarm(RingTarget.of(testSession)))
        assertNull(store.current)
    }
}
