package com.riyadm.wakenudge.core

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Vibrator
import com.riyadm.wakenudge.domain.model.Alarm
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DeviceCompatibilityProfile(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val isLowRamDevice: Boolean,
    val totalRamMb: Int,
    val smallestWidthDp: Int,
    val hasCamera: Boolean,
    val hasNfc: Boolean,
    val hasAccelerometer: Boolean,
    val hasStepSensor: Boolean,
    val hasVibrator: Boolean,
) {
    val isTabletOrFoldable: Boolean get() = smallestWidthDp >= 600
    val recommendLegacyMode: Boolean get() = isLowRamDevice || totalRamMb in 1..2048 || apiLevel < Build.VERSION_CODES.Q
    val missingHardwareForFullMissions: Boolean get() = !hasCamera || !hasAccelerometer || !hasNfc
}

object DeviceCompat {
    fun inspect(context: Context): DeviceCompatibilityProfile {
        val pm = context.packageManager
        val sm = runCatching { context.getSystemService(SensorManager::class.java) }.getOrNull()
        val am = runCatching { context.getSystemService(ActivityManager::class.java) }.getOrNull()
        val memInfo = ActivityManager.MemoryInfo()
        val totalRamMb = runCatching {
            am?.getMemoryInfo(memInfo)
            (memInfo.totalMem / (1024L * 1024L)).toInt()
        }.getOrDefault(0)
        val isLowRam = runCatching { am?.isLowRamDevice == true }.getOrDefault(false)
        val hasCamera = runCatching { pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }.getOrDefault(false)
        val hasNfc = runCatching { NfcAdapter.getDefaultAdapter(context) != null }.getOrDefault(false)
        val hasAccel = runCatching { sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null }.getOrDefault(false)
        val hasStep = runCatching {
            sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null ||
                sm?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null
        }.getOrDefault(false)
        @Suppress("DEPRECATION")
        val hasVibrator = runCatching { context.getSystemService(Vibrator::class.java)?.hasVibrator() == true }.getOrDefault(false)
        val smallestWidthDp = runCatching { context.resources.configuration.smallestScreenWidthDp }.getOrDefault(360)

        return DeviceCompatibilityProfile(
            manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase(Locale.ROOT) },
            model = Build.MODEL.orEmpty(),
            androidVersion = Build.VERSION.RELEASE ?: "Android",
            apiLevel = Build.VERSION.SDK_INT,
            isLowRamDevice = isLowRam,
            totalRamMb = totalRamMb,
            smallestWidthDp = smallestWidthDp,
            hasCamera = hasCamera,
            hasNfc = hasNfc,
            hasAccelerometer = hasAccel,
            hasStepSensor = hasStep,
            hasVibrator = hasVibrator,
        )
    }

    /**
     * Generates a standard RFC 5545 (.ics) calendar export of enabled alarms so schedules can be
     * imported into iPhone / iOS Calendar, desktop calendars, or another device without cloud accounts.
     */
    fun buildPortableIcs(
        alarms: List<Alarm>,
        zone: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zone),
    ): String {
        val stampFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT)
        val localFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.ROOT)
        val dtStamp = stampFmt.format(ZonedDateTime.now(ZoneId.of("UTC")))
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//WakeNudge//Portable Alarm Schedule//EN")
        sb.appendLine("CALSCALE:GREGORIAN")
        sb.appendLine("X-WR-CALNAME:WakeNudge Alarms")

        alarms.filter { it.enabled }.forEachIndexed { index, alarm ->
            val alarmTime = LocalTime.of(alarm.hour.coerceIn(0, 23), alarm.minute.coerceIn(0, 59))
            val startDate = alarm.oneTimeDate ?: today
            val dtStart = localFmt.format(startDate.atTime(alarmTime))
            val dtEnd = localFmt.format(startDate.atTime(alarmTime).plusMinutes(5))
            val summary = escapeIcs(alarm.label.ifBlank { "WakeNudge ${String.format(Locale.ROOT, "%02d:%02d", alarm.hour, alarm.minute)}" })
            val missionsDesc = if (alarm.missions.isEmpty()) "No mission" else alarm.missions.joinToString(", ") { it.type.name }
            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:wakenudge-${alarm.id}-$index@portable")
            sb.appendLine("DTSTAMP:$dtStamp")
            sb.appendLine("DTSTART:$dtStart")
            sb.appendLine("DTEND:$dtEnd")
            sb.appendLine("SUMMARY:$summary")
            sb.appendLine("DESCRIPTION:${escapeIcs("Missions: $missionsDesc | WakeCheck: ${if (alarm.wakeCheck.enabled) "${alarm.wakeCheck.responseSeconds}s" else "off"}")}")
            if (alarm.isRepeating) {
                val byDay = alarm.repeatDays.joinToString(",") { it.toIcsDay() }
                if (byDay.isNotEmpty()) sb.appendLine("RRULE:FREQ=WEEKLY;BYDAY=$byDay")
            }
            sb.appendLine("BEGIN:VALARM")
            sb.appendLine("TRIGGER:-PT0M")
            sb.appendLine("ACTION:DISPLAY")
            sb.appendLine("DESCRIPTION:$summary")
            sb.appendLine("END:VALARM")
            sb.appendLine("END:VEVENT")
        }
        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    fun buildPortableSummary(alarms: List<Alarm>): String {
        val active = alarms.filter { it.enabled }
        if (active.isEmpty()) return "WakeNudge: no active alarms."
        return buildString {
            appendLine("WakeNudge Portable Schedule (${active.size} active)")
            active.forEach { a ->
                val timeStr = String.format(Locale.ROOT, "%02d:%02d", a.hour.coerceIn(0, 23), a.minute.coerceIn(0, 59))
                val days = if (a.isRepeating) a.repeatDays.joinToString(" ") { it.name.take(3) } else "One-time"
                val label = a.label.ifBlank { "Alarm" }
                val missions = if (a.missions.isEmpty()) "None" else a.missions.joinToString("+") { it.type.name }
                appendLine("• $timeStr ($days) — $label | Missions: $missions")
            }
        }.trim()
    }

    private fun DayOfWeek.toIcsDay(): String = when (this) {
        DayOfWeek.MONDAY -> "MO"
        DayOfWeek.TUESDAY -> "TU"
        DayOfWeek.WEDNESDAY -> "WE"
        DayOfWeek.THURSDAY -> "TH"
        DayOfWeek.FRIDAY -> "FR"
        DayOfWeek.SATURDAY -> "SA"
        DayOfWeek.SUNDAY -> "SU"
    }

    private fun escapeIcs(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace(",", "\\,")
            .replace(";", "\\;")
}
