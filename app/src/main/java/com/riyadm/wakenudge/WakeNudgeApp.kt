package com.riyadm.wakenudge

import android.app.Application
import com.riyadm.wakenudge.core.LocaleHelper
import com.riyadm.wakenudge.di.AppScope
import com.riyadm.wakenudge.engine.PerAlarmSettingsCopy
import com.riyadm.wakenudge.engine.RingController
import com.riyadm.wakenudge.engine.RingCrashGuard
import com.riyadm.wakenudge.engine.RingLedger
import com.riyadm.wakenudge.engine.StartupRepair
import com.riyadm.wakenudge.engine.audio.AlarmAudioEngine
import com.riyadm.wakenudge.engine.audio.TorchFlasher
import com.riyadm.wakenudge.engine.bulb.SmartBulbController
import com.riyadm.wakenudge.domain.repository.SettingsRepository
import com.riyadm.wakenudge.missions.ui.MissionAccessibility
import com.riyadm.wakenudge.engine.notify.Notifier
import com.riyadm.wakenudge.health.ExitPostMortem
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class WakeNudgeApp : Application() {
    @Inject lateinit var notifier: Notifier
    @Inject lateinit var ring: RingController
    @Inject lateinit var audio: AlarmAudioEngine
    @Inject lateinit var crashGuard: RingCrashGuard
    @Inject lateinit var startupRepair: StartupRepair
    @Inject lateinit var perAlarmSettingsCopy: PerAlarmSettingsCopy
    @Inject lateinit var exitPostMortem: ExitPostMortem
    @Inject lateinit var ringLedger: RingLedger
    @Inject @AppScope lateinit var appScope: CoroutineScope
    @Inject lateinit var torch: TorchFlasher
    @Inject lateinit var smartBulb: SmartBulbController
    @Inject lateinit var settings: SettingsRepository

    override fun onCreate() {
        super.onCreate()
        // The ring screen shares this process with the sound: if it crashes mid-ring, the alarm is re-armed first.
        crashGuard.install()
        // Channels must exist before any receiver posts a notification, including receivers that start the process.
        notifier.ensureChannels()
        // Flashes the torch for an ignored alarm set to; it watches the ring, so nothing else has to call it.
        torch.start(appScope)
        // Drives smart-bulb lighting automation across sunrise, ringing, drowsy alert, and wake completion.
        smartBulb.start(appScope)
        MissionAccessibility.onSaveCalibration = { light, motion, photoOffset, autoTorch, ambientLuma ->
            MissionAccessibility.cameraLightThreshold.value = light
            MissionAccessibility.cameraMotionThreshold.value = motion
            MissionAccessibility.photoMatchOffset.value = photoOffset
            MissionAccessibility.cameraAutoTorch.value = autoTorch
            appScope.launch {
                runCatching {
                    settings.update {
                        it.copy(
                            cameraLightThreshold = light.coerceIn(4, 40),
                            cameraMotionThreshold = motion.coerceIn(0.8f, 6.0f),
                            photoMatchOffset = photoOffset.coerceIn(-0.12f, 0.10f),
                            cameraAutoTorch = autoTorch,
                            cameraCalibratedAmbientLuma = ambientLuma,
                        )
                    }
                }
            }
        }
        // Missions read this without the settings at hand: the ring screen, the still-awake screen, the editor.
        appScope.launch {
            runCatching {
                settings.settings.collect {
                    MissionAccessibility.noTimedMissions.value = it.noTimedMissions
                    MissionAccessibility.universalOnly.value = it.universalNoSensorMode
                    MissionAccessibility.strictBedAntiCheat.value = it.strictBedAntiCheat
                    MissionAccessibility.cameraAssistAntiCheat.value = it.cameraAssistAntiCheat
                    MissionAccessibility.mathHintsEnabled.value = it.mathHintsEnabled
                    MissionAccessibility.cameraLightThreshold.value = it.cameraLightThreshold
                    MissionAccessibility.cameraMotionThreshold.value = it.cameraMotionThreshold
                    MissionAccessibility.photoMatchOffset.value = it.photoMatchOffset
                    MissionAccessibility.cameraAutoTorch.value = it.cameraAutoTorch
                    LocaleHelper.save(this@WakeNudgeApp, it.languageTag)
                }
            }
        }
        // Housekeeping runs at every process start, including the one an alarm wakes: whatever it hits, it must not crash.
        appScope.launch {
            runCatching {
                audio.restoreSystemVolumeIfStale()
                ring.recoverStaleState()
            }
            perAlarmSettingsCopy.runOnce()
            // Before anything below settles the saved ring: it is what says a ring was on when the last process ended.
            exitPostMortem.report()
            // A force-stop wipes every alarm without telling the app; this start is the first chance to put them back.
            val wiped = runCatching { startupRepair.triggersWiped() }.getOrDefault(false)
            runCatching { startupRepair.repairIfNeeded() }
            // A ring the last process left behind comes back, or is told about if it cannot.
            runCatching { ring.reviveDurableRing(triggersWiped = wiped) }
            // If that ring is not coming back after all, nothing else will put the alarm volume back.
            runCatching { audio.restoreSystemVolumeIfStale() }
            // Last, when all of the above has recorded what it found: an alarm that did not ring on time is explained.
            ringLedger.update()
        }
    }
}
