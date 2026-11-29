package com.riyadm.wakenudge.engine.bulb

import com.riyadm.wakenudge.data.backup.BackupFile
import com.riyadm.wakenudge.data.backup.BackupSanitizer
import com.riyadm.wakenudge.data.backup.FixedTime
import com.riyadm.wakenudge.data.backup.SilentLog
import com.riyadm.wakenudge.domain.model.Alarm
import com.riyadm.wakenudge.domain.model.AppSettings
import com.riyadm.wakenudge.domain.model.MissionConfig
import com.riyadm.wakenudge.domain.model.MissionType
import com.riyadm.wakenudge.domain.model.SmartBulbSettings
import com.riyadm.wakenudge.domain.repository.SettingsRepository
import com.riyadm.wakenudge.engine.RingSessionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SmartBulbControllerTest {

    private class FakeSettingsRepo(initial: AppSettings = AppSettings()) : SettingsRepository {
        private val state = MutableStateFlow(initial)
        override val settings: Flow<AppSettings> = state
        override suspend fun current(): AppSettings = state.value
        override suspend fun update(transform: (AppSettings) -> AppSettings) {
            state.value = transform(state.value)
        }
        override suspend fun replace(settings: AppSettings) {
            state.value = settings
        }
    }

    private fun controller(settings: AppSettings = AppSettings()) = SmartBulbController(
        sessions = RingSessionStore(),
        settings = FakeSettingsRepo(settings),
        diagnostics = SilentLog(),
        time = FixedTime(),
    )

    @Test fun `colorForPhase maps every bulb phase to configured hex color`() {
        val cfg = SmartBulbSettings(
            sunriseHex = "#112233",
            ringHex = "#445566",
            drowsyHex = "#778899",
            awakeHex = "#AABBCC",
        )
        assertEquals("#1F2937", SmartBulbController.colorForPhase(BulbPhase.OFF, cfg))
        assertEquals("#112233", SmartBulbController.colorForPhase(BulbPhase.SUNRISE, cfg))
        assertEquals("#445566", SmartBulbController.colorForPhase(BulbPhase.RINGING, cfg))
        assertEquals("#778899", SmartBulbController.colorForPhase(BulbPhase.DROWSY_ALERT, cfg))
        assertEquals("#AABBCC", SmartBulbController.colorForPhase(BulbPhase.WAKE_COMPLETE, cfg))
    }

    @Test fun `previewPhase updates live state and clamps brightness`() {
        val ctrl = controller()
        ctrl.previewPhase(BulbPhase.SUNRISE, SmartBulbSettings(brightnessPercent = 140, sunriseHex = "#FF9E44"))
        assertEquals(BulbPhase.SUNRISE, ctrl.liveState.value.phase)
        assertEquals("#FF9E44", ctrl.liveState.value.colorHex)
        assertEquals(100, ctrl.liveState.value.brightnessPercent)

        ctrl.previewPhase(BulbPhase.OFF, SmartBulbSettings(brightnessPercent = 80))
        assertEquals(BulbPhase.OFF, ctrl.liveState.value.phase)
        assertEquals(0, ctrl.liveState.value.brightnessPercent)
    }

    @Test fun `triggerEvent rejects blank URL and cleartext http URL`() = runTest {
        val ctrl = controller()

        val emptyRes = ctrl.triggerEvent(BulbPhase.RINGING, "Morning", SmartBulbSettings(webhookUrl = "  "))
        assertEquals(BulbDispatchResult.Error("NO_URL"), emptyRes)
        assertEquals(emptyRes, ctrl.liveState.value.lastResult)

        val httpRes = ctrl.triggerEvent(BulbPhase.RINGING, "Morning", SmartBulbSettings(webhookUrl = "http://192.168.1.20/hook"))
        assertEquals(BulbDispatchResult.Error("HTTPS_REQUIRED"), httpRes)
        assertEquals(httpRes, ctrl.liveState.value.lastResult)
    }

    @Test fun `BackupSanitizer validates languageTag, smartBulb hex colors and RHYTHM mission bounds`() {
        val dirty = BackupFile(
            settings = AppSettings(
                languageTag = "xx",
                smartBulb = SmartBulbSettings(
                    enabled = true,
                    webhookUrl = "https://home.example/hook",
                    brightnessPercent = 200,
                    sunriseHex = "#ffaa00",
                    ringHex = "not-a-color",
                ),
            ),
            alarms = listOf(
                Alarm(
                    id = 1,
                    missions = listOf(MissionConfig(MissionType.RHYTHM, count = 99)),
                ),
            ),
        )
        val clean = BackupSanitizer.sanitize(dirty).file
        assertEquals("", clean.settings.languageTag)
        assertEquals(100, clean.settings.smartBulb.brightnessPercent)
        assertEquals("#FFAA00", clean.settings.smartBulb.sunriseHex)
        assertEquals(SmartBulbSettings.DEFAULT_RING_HEX, clean.settings.smartBulb.ringHex)
        assertEquals(10, clean.alarms.single().missions.single().count)

        val validLang = BackupSanitizer.sanitize(BackupFile(settings = AppSettings(languageTag = "es"))).file
        assertEquals("es", validLang.settings.languageTag)
    }

    @Test fun `buildPayloadJson emits structured fields and BackupSanitizer clamps BREATHE and REACTION`() {
        val json = SmartBulbController.buildPayloadJson(
            phase = BulbPhase.SUNRISE,
            colorHex = "#FF9E44",
            brightness = 85,
            alarmLabel = "Work",
            timestamp = 1_700_000_000_000L,
        )
        assertEquals(
            """{"app":"WakeNudge","event":"SUNRISE","power":true,"colorHex":"#FF9E44","brightness":85,"alarmLabel":"Work","timestamp":1700000000000}""",
            json,
        )

        val offJson = SmartBulbController.buildPayloadJson(
            phase = BulbPhase.OFF,
            colorHex = "#1F2937",
            brightness = 0,
            alarmLabel = "",
            timestamp = 0L,
        )
        assertEquals(true, offJson.contains("\"power\":false"))

        val dirtyMissions = BackupFile(
            alarms = listOf(
                Alarm(
                    id = 2,
                    missions = listOf(
                        MissionConfig(MissionType.BREATHE, count = 50),
                        MissionConfig(MissionType.REACTION, count = 99),
                        MissionConfig(MissionType.STROOP_COLOR, count = 99),
                        MissionConfig(MissionType.SEQUENCE_SORT, count = 99),
                    ),
                ),
            ),
        )
        val sanitized = BackupSanitizer.sanitize(dirtyMissions).file.alarms.single().missions
        assertEquals(10, sanitized[0].count)
        assertEquals(15, sanitized[1].count)
        assertEquals(20, sanitized[2].count)
        assertEquals(12, sanitized[3].count)
    }
}
