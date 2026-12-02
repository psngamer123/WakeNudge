package com.riyadm.wakenudge.domain.model

import java.time.DayOfWeek
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

@Serializable
enum class ExpressiveTheme {
    DEFAULT,
    SUNRISE_CORAL,
    AURORA_VIOLET,
    OCEAN_TEAL,
    FOREST_EMERALD,
    CRIMSON_EMBER,
    MIDNIGHT_INDIGO,
    SOLAR_GOLD,
    SAKURA_ROSE,
    CYBER_LIME,
}

@Serializable
enum class AlarmWallpaper {
    AURORA_PULSE,
    SUNRISE_HORIZON,
    DEEP_OCEAN,
    NEON_WAVE,
    FOREST_MIST,
    MIDNIGHT_GOLD,
    CYBER_GRID,
    CUSTOM_PHOTO,
}

@Serializable
enum class TimerVisualStyle {
    WAVY_RING,
    SEGMENTED_DIAL,
    NEON_DIGITAL,
    MINIMAL_CARD,
}

@Serializable
enum class TimerAccent {
    THEME_PRIMARY,
    ELECTRIC_CYAN,
    SUNSET_AMBER,
    EMERALD_PULSE,
    CRIMSON_FOCUS,
}

@Serializable
enum class ClockFaceStyle {
    ANALOG_DIGITAL,
    DIGITAL,
    COMPACT,
}

@Serializable
data class SmartBulbSettings(
    val enabled: Boolean = false,
    /** HTTPS webhook endpoint (Home Assistant, IFTTT, Tuya/Cosy Life bridge). */
    val webhookUrl: String = "",
    /** Optional Bearer token sent in the Authorization header when non-blank. */
    val authToken: String = "",
    val brightnessPercent: Int = 85,
    val sunriseHex: String = "#FF9E44",
    val ringHex: String = "#FF3B30",
    val drowsyHex: String = "#A855F7",
    val awakeHex: String = "#34D399",
) {
    companion object {
        const val DEFAULT_BRIGHTNESS = 85
        const val DEFAULT_SUNRISE_HEX = "#FF9E44"
        const val DEFAULT_RING_HEX = "#FF3B30"
        const val DEFAULT_DROWSY_HEX = "#A855F7"
        const val DEFAULT_AWAKE_HEX = "#34D399"
    }
}

@Serializable
enum class TimeFormat { SYSTEM, H12, H24 }

@Serializable
enum class WeekStart { SYSTEM, MONDAY, SATURDAY, SUNDAY }

@Serializable
enum class VolumeKeyAction { VOLUME, SNOOZE, DISMISS, SILENCE_TEMPORARILY, NOTHING }

@Serializable
enum class AudioRoute { PHONE_SPEAKER, SYSTEM_DEFAULT }

@Serializable
data class VacationMode(
    val enabled: Boolean = false,
    /** Alarms resume on this day (inclusive). Null means "until I switch it off". */
    val resumeEpochDay: Long? = null,
) {
    /** Whether alarms are still paused on [epochDay]; false once the resume day has arrived. */
    fun activeOn(epochDay: Long): Boolean = enabled && (resumeEpochDay == null || epochDay < resumeEpochDay)
}

@Serializable
data class CalendarExceptions(
    val enabled: Boolean = false,
    /** CalendarContract calendar ids whose all-day events count as holidays. */
    val calendarIds: Set<Long> = emptySet(),
)

@Serializable
data class BedtimeSettings(
    val enabled: Boolean = false,
    val hour: Int = 22,
    val minute: Int = 30,
    val daysMask: Int = Alarm.EVERY_DAY_MASK,
    val reminderLeadMinutes: Int = 30,
    val sleepGoalMinutes: Int = 8 * 60,
    val fallAsleepMinutes: Int = 15,
)

/**
 * Default for every new alarm; copied into the alarm at creation time. [level] decides almost everything; the other
 * fields stay for the details no level owns and so that an older version of the app can still read the settings.
 */
@Serializable
data class AlarmDefaults(
    /** New installs start with a different bundled tone each morning. */
    val sound: SoundSettings = SoundSettings(mode = SoundMode.RANDOM_BUNDLED),
    val volume: VolumeSettings = VolumeSettings(),
    val vibration: VibrationSettings = VibrationSettings(),
    val snooze: SnoozeSettings = SnoozeSettings(),
    val antiOversleep: AntiOversleepSettings = AntiOversleepSettings(),
    /** How hard a new alarm is. Never [Hardness.CUSTOM]. */
    val level: Hardness = Hardness.NORMAL,
) {
    /** A new alarm made from these defaults at [level] (or [levelOverride]). */
    fun newAlarm(base: Alarm = Alarm(), levelOverride: Hardness? = null): Alarm = HardnessPresets.apply(
        levelOverride ?: level.takeIf { it != Hardness.CUSTOM } ?: Hardness.NORMAL,
        base.copy(sound = sound, volume = volume, vibration = vibration, snooze = snooze, antiOversleep = antiOversleep),
    )
}

/** This alarm's copy of the choices that used to be global, as they were set in [settings]. */
fun AntiOversleepSettings.withGlobalsOf(settings: AppSettings): AntiOversleepSettings =
    copy(volumeKeyAction = settings.volumeKeyAction, returnToAlarm = settings.keepRingScreenFront)

@Serializable
data class StopwatchState(
    val running: Boolean = false,
    /** Wall-clock millis when the current run started (valid while [running]). */
    val startedAtMillis: Long = 0,
    /** Elapsed time accumulated before the current run. */
    val accumulatedMs: Long = 0,
    val laps: List<Long> = emptyList(),
) {
    fun elapsedAt(nowMillis: Long): Long =
        if (running) accumulatedMs + (nowMillis - startedAtMillis).coerceAtLeast(0) else accumulatedMs
}

@Serializable
data class AppSettings(
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val expressiveTheme: ExpressiveTheme = ExpressiveTheme.DEFAULT,
    val dynamicColor: Boolean = true,
    val languageTag: String = "",
    val smartBulb: SmartBulbSettings = SmartBulbSettings(),
    val haptics: Boolean = true,
    val timeFormat: TimeFormat = TimeFormat.SYSTEM,
    val weekStart: WeekStart = WeekStart.SYSTEM,
    val showSeconds: Boolean = false,
    val vacation: VacationMode = VacationMode(),
    val calendarExceptions: CalendarExceptions = CalendarExceptions(),
    val bedtime: BedtimeSettings = BedtimeSettings(),
    val defaults: AlarmDefaults = AlarmDefaults(),
    val volumeKeyAction: VolumeKeyAction = VolumeKeyAction.SNOOZE,
    val audioRoute: AudioRoute = AudioRoute.PHONE_SPEAKER,
    /** Cap the alarm volume when the output is a headset/earbuds, to protect hearing. */
    val hearingSafetyCap: Boolean = true,
    /** Highest the alarm may go on headphones when the cap is on, as a percentage of the stream. */
    val headphoneCapPercent: Int = 60,
    val upcomingNoticeMinutes: Int = 0,
    val timerSound: SoundSettings = SoundSettings(bundledId = "chime"),
    val timerVibrate: Boolean = true,
    val stopwatch: StopwatchState = StopwatchState(),
    /** Whether to bring the screen back to the alarm UI if the user wanders away while it rings. */
    val keepRingScreenFront: Boolean = true,
    val emergencyStopHoldSeconds: Int = 3,
    /** Warn some hours before an alarm when the battery is low and not charging, so the phone lasts until it rings. */
    val lowBatteryWarning: Boolean = true,
    /** Look for a newer release on GitHub when the app opens, at most once an hour. */
    val updateChecksEnabled: Boolean = true,
    /** Epoch millis of the last check GitHub answered; 0 when there has not been one. */
    val lastUpdateCheckAt: Long = 0,
    /** The version (MAJOR.MINOR.PATCH) the user chose "Skip this version" for; empty when none. */
    val skippedUpdateVersion: String = "",
    /** The alarm list's one-time "choose how hard each alarm is" card was dismissed (or never needed: a new install). */
    val levelsCardSeen: Boolean = false,
    /** No mercy was picked once after its warning; later picks don't ask again. */
    val noMercyConfirmed: Boolean = false,
    /**
     * "I can't do timed or physical missions": the picker leaves out missions that are timed or need the phone moved,
     * every mission uses its screen-reader form, chains are sums and typing, and the still-awake check asks for sums.
     */
    val noTimedMissions: Boolean = false,
    /** Reduces continuous animations and shader effects for older or low-RAM Android devices (2010+ style mode). */
    val lowSpecLegacyMode: Boolean = false,
    /** Restricts pickable missions to universal touch/math/cognitive tasks that require zero sensors, camera, or NFC. */
    val universalNoSensorMode: Boolean = false,
    /** Counts leaving or closing the "Still awake?" verification screen before proving awake as a failed alarm and triggers re-ring. */
    val wakeCheckFailOnExit: Boolean = true,
    /** Animated Expressive wallpaper or custom photo behind the ringing and snooze screens. */
    val alarmWallpaper: AlarmWallpaper = AlarmWallpaper.AURORA_PULSE,
    /** Content URI chosen via zero-permission Android Photo Picker when [alarmWallpaper] is [AlarmWallpaper.CUSTOM_PHOTO]. */
    val customWallpaperUri: String? = null,
    /** Applies the chosen alarm wallpaper style to the active snooze banner and countdown surface. */
    val snoozeWallpaperEnabled: Boolean = true,
    /** Automatically silences alarm audio and TTS while actively solving a mission, resuming if idle. */
    val autoMuteDuringMission: Boolean = true,
    /** Bundled tone ID played for backup alarms, escalation layers, and fallback recovery. */
    val backupToneId: String = "backup",
    /** Announces elapsed minutes since scheduled time and displays a live time-pressure urgency ticker. */
    val voiceTimePressure: Boolean = true,
    /** Optional custom motivational phrase or label reminder spoken aloud and shown while ringing. */
    val customVoiceReminder: String = "",
    /** Rejects flat-in-bed posture and covered-phone readings during Steps and Squats missions. */
    val strictBedAntiCheat: Boolean = true,
    /** Enables optional CameraX scene/light movement verification during Steps and Squats missions. */
    val cameraAssistAntiCheat: Boolean = false,
    /** Shows progressive calculator-style range hints in the Math mission. */
    val mathHintsEnabled: Boolean = true,
    /** Displays 3-digit millisecond precision on running countdown timers. */
    val timerShowMilliseconds: Boolean = false,
    /** Visual rendering style of timer cards on the Timer tab. */
    val timerVisualStyle: TimerVisualStyle = TimerVisualStyle.WAVY_RING,
    /** Accent color palette for timer rings, dials, and readouts. */
    val timerAccent: TimerAccent = TimerAccent.THEME_PRIMARY,
    /** Display style for World Clock cards (Analog + Digital, Digital only, or Compact). */
    val worldClockStyle: ClockFaceStyle = ClockFaceStyle.ANALOG_DIGITAL,
    /** Displays 3-digit milliseconds (.000) instead of hundredths (.00) on the Stopwatch tab. */
    val stopwatchShowMillis: Boolean = false,
    /** Minimum mean luminance (0..255) before camera anti-cheat flags the lens as dark/covered. */
    val cameraLightThreshold: Int = 12,
    /** Minimum average frame-to-frame luma delta required to confirm live room motion. */
    val cameraMotionThreshold: Float = 2.4f,
    /** Photo mission match threshold offset (-0.12..+0.10) calibrated for the user's room lighting. */
    val photoMatchOffset: Float = 0f,
    /** Allows automatic torch activation when the camera detects an overly dim scene. */
    val cameraAutoTorch: Boolean = true,
    /** Ambient room luminance recorded by the last 1-tap auto-calibration (-1 when never calibrated). */
    val cameraCalibratedAmbientLuma: Int = -1,
) {
    /**
     * The three update fields describe this installation, not the user's alarm setup, so a backup neither carries
     * them nor changes them: a restore must not quietly switch update checks on or off, or forget a skipped version.
     */
    fun withUpdateStateOf(installed: AppSettings): AppSettings = copy(
        updateChecksEnabled = installed.updateChecksEnabled,
        lastUpdateCheckAt = installed.lastUpdateCheckAt,
        skippedUpdateVersion = installed.skippedUpdateVersion,
    )

    /** This settings object as a backup records it: update state back at its defaults. */
    fun withoutUpdateState(): AppSettings = withUpdateStateOf(AppSettings())


    fun firstDayOfWeek(systemFirstDay: DayOfWeek): DayOfWeek = when (weekStart) {
        WeekStart.SYSTEM -> systemFirstDay
        WeekStart.MONDAY -> DayOfWeek.MONDAY
        WeekStart.SATURDAY -> DayOfWeek.SATURDAY
        WeekStart.SUNDAY -> DayOfWeek.SUNDAY
    }
}
