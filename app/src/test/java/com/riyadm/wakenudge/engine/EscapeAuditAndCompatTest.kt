package com.riyadm.wakenudge.engine

import com.riyadm.wakenudge.core.DeviceCompat
import com.riyadm.wakenudge.data.backup.SilentLog
import com.riyadm.wakenudge.data.repo.EscapeAuditStore
import com.riyadm.wakenudge.domain.model.Alarm
import com.riyadm.wakenudge.domain.model.AlarmEvent
import com.riyadm.wakenudge.domain.model.EscapeEvent
import com.riyadm.wakenudge.domain.model.EscapeOutcome
import com.riyadm.wakenudge.domain.model.EscapeReason
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.domain.model.MissionType
import com.riyadm.wakenudge.domain.model.WakeCheck
import com.riyadm.wakenudge.domain.model.WakeCheckSettings
import com.riyadm.wakenudge.domain.model.WakeCheckStatus
import com.riyadm.wakenudge.domain.repository.WakeCheckRepository
import com.riyadm.wakenudge.engine.notify.Notifier
import com.riyadm.wakenudge.missions.MissionInfo
import io.mockk.every
import io.mockk.mockk
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EscapeAuditAndCompatTest {
    private val clock = TestClock()
    private val alarms = MemoryAlarms()
    private val history = MemoryHistory()
    private val runtime = realRuntime()
    private val notifier = mockk<Notifier>(relaxed = true)
    private val pending = mockk<PendingAlarms>(relaxed = true).also {
        every { it.setExact(any(), any(), any(), any(), any(), any()) } returns true
        every { it.setAlarmClock(any(), any(), any(), any(), any(), any()) } returns true
    }
    private val checks = object : WakeCheckRepository {
        val rows = HashMap<Long, WakeCheck>()
        override suspend fun getAll(): List<WakeCheck> = rows.values.toList()
        override fun observeAll(): Flow<List<WakeCheck>> = flowOf(rows.values.toList())
        override suspend fun get(alarmId: Long): WakeCheck? = rows[alarmId]
        override suspend fun save(check: WakeCheck) { rows[check.alarmId] = check }
        override suspend fun delete(alarmId: Long) { rows.remove(alarmId) }
        override suspend fun clear() = rows.clear()
    }
    private val auditStore = object : EscapeAuditStore {
        val recorded = mutableListOf<EscapeEvent>()
        private val flow = MutableStateFlow<List<EscapeEvent>>(emptyList())
        override val events: Flow<List<EscapeEvent>> = flow
        override suspend fun record(event: EscapeEvent) {
            recorded.add(0, event)
            flow.value = recorded.toList()
        }
        override suspend fun clear() {
            recorded.clear()
            flow.value = emptyList()
        }
    }

    private val controller = WakeCheckController(
        checks, alarms, history, pending, notifier, clock, SilentLog(), runtime,
        StepTotal { null }, CoroutineScope(Dispatchers.Unconfined), auditStore,
    )

    @Test
    fun `exiting wake check unverified logs escape event and triggers re-ring when within limit`() = runBlocking {
        val alarm = alarms.add(
            Alarm(
                label = "Morning",
                wakeCheck = WakeCheckSettings(enabled = true, delayMinutes = 5, responseSeconds = 100, maxReRings = 2),
            ),
        )
        val eventId = history.start(AlarmEvent(alarmId = alarm.id, label = alarm.label, scheduledAt = clock.now, firedAt = clock.now))
        controller.startAfterDismissal(alarm, eventId, reRings = 0)
        controller.onPrompt(alarm.id)

        val request = controller.onExitUnverified(alarm.id, failOnExit = true)
        assertNotNull(request)
        assertEquals(RingKind.WAKE_CHECK_RERING, request!!.kind)
        assertEquals(1, auditStore.recorded.size)
        assertEquals(EscapeReason.WAKE_CHECK_EXITED, auditStore.recorded.first().reason)
        assertEquals(EscapeOutcome.RE_RANG, auditStore.recorded.first().outcome)
        assertEquals(WakeCheckStatus.FAILED, history.get(eventId)!!.wakeCheck)
    }

    @Test
    fun `exiting wake check when re-ring limit reached logs FAILED_ALARM and abandons check`() = runBlocking {
        val alarm = alarms.add(
            Alarm(
                label = "Strict",
                wakeCheck = WakeCheckSettings(enabled = true, delayMinutes = 5, responseSeconds = 100, maxReRings = 1),
            ),
        )
        val eventId = history.start(AlarmEvent(alarmId = alarm.id, label = alarm.label, scheduledAt = clock.now, firedAt = clock.now))
        controller.startAfterDismissal(alarm, eventId, reRings = 1)
        controller.onPrompt(alarm.id)

        val request = controller.onExitUnverified(alarm.id, failOnExit = true)
        assertNull(request)
        assertNull(checks.rows[alarm.id])
        assertEquals(EscapeReason.WAKE_CHECK_EXITED, auditStore.recorded.first().reason)
        assertEquals(EscapeOutcome.FAILED_ALARM, auditStore.recorded.first().outcome)
        assertEquals(WakeCheckStatus.FAILED, history.get(eventId)!!.wakeCheck)
    }

    @Test
    fun `exiting wake check with failOnExit false does not fail or record escape`() = runBlocking {
        val alarm = alarms.add(
            Alarm(
                label = "Optional",
                wakeCheck = WakeCheckSettings(enabled = true, delayMinutes = 5, responseSeconds = 100),
            ),
        )
        val eventId = history.start(AlarmEvent(alarmId = alarm.id, label = alarm.label, scheduledAt = clock.now, firedAt = clock.now))
        controller.startAfterDismissal(alarm, eventId, reRings = 0)
        controller.onPrompt(alarm.id)

        val request = controller.onExitUnverified(alarm.id, failOnExit = false)
        assertNull(request)
        assertTrue(auditStore.recorded.isEmpty())
        assertNotNull(checks.rows[alarm.id])
    }

    @Test
    fun `wake check deadline expiry logs WAKE_CHECK_TIMED_OUT`() = runBlocking {
        val alarm = alarms.add(
            Alarm(
                label = "Deadline",
                wakeCheck = WakeCheckSettings(enabled = true, delayMinutes = 3, responseSeconds = 100, maxReRings = 2),
            ),
        )
        val eventId = history.start(AlarmEvent(alarmId = alarm.id, label = alarm.label, scheduledAt = clock.now, firedAt = clock.now))
        controller.startAfterDismissal(alarm, eventId, reRings = 0)
        controller.onPrompt(alarm.id)

        val request = controller.onDeadline(alarm.id)
        assertNotNull(request)
        assertEquals(EscapeReason.WAKE_CHECK_TIMED_OUT, auditStore.recorded.first().reason)
        assertEquals(EscapeOutcome.RE_RANG, auditStore.recorded.first().outcome)
    }

    @Test
    fun `default wake check countdown is 100 seconds`() {
        assertEquals(100, WakeCheckSettings().responseSeconds)
    }

    @Test
    fun `portable ICS exports enabled repeating alarms and skips disabled ones`() {
        val enabled = Alarm(
            id = 7,
            hour = 6,
            minute = 45,
            label = "Work;Wake,Up",
            enabled = true,
            repeatDaysMask = Alarm.maskOf(listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
            missions = listOf(MissionConfig(MissionType.MATH)),
            wakeCheck = WakeCheckSettings(enabled = true, responseSeconds = 100),
        )
        val disabled = Alarm(
            id = 8,
            hour = 9,
            minute = 0,
            label = "Hidden",
            enabled = false,
        )

        val ics = DeviceCompat.buildPortableIcs(
            alarms = listOf(enabled, disabled),
            zone = ZoneId.of("UTC"),
            today = LocalDate.of(2026, 5, 4),
        )

        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("SUMMARY:Work\\;Wake\\,Up"))
        assertTrue(ics.contains("RRULE:FREQ=WEEKLY;BYDAY=MO,WE,FR"))
        assertTrue(ics.contains("WakeCheck: 100s"))
        assertFalse(ics.contains("Hidden"))
        assertTrue(ics.contains("END:VCALENDAR"))
    }

    @Test
    fun `universal legacy mission filter keeps zero-sensor missions and excludes hardware sensors`() {
        val universal = MissionInfo.pickable(noTimed = false, universalOnly = true)
        assertEquals(MissionInfo.UNIVERSAL_NO_SENSOR, universal.toSet())
        assertFalse(MissionType.QR_BARCODE in universal)
        assertFalse(MissionType.PHOTO in universal)
        assertFalse(MissionType.NFC in universal)
        assertFalse(MissionType.STEPS in universal)
        assertFalse(MissionType.SQUATS in universal)
        assertFalse(MissionType.SHAKE in universal)
        assertTrue(MissionType.MATH in universal)
        assertTrue(MissionType.STROOP_COLOR in universal)
        assertTrue(MissionType.SEQUENCE_SORT in universal)
    }
}
