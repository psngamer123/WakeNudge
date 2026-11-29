package com.riyadm.wakenudge.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class EscapeReason {
    /** User closed or left the "Still awake?" verification prompt before confirming awake. */
    WAKE_CHECK_EXITED,
    /** User failed to answer the "Still awake?" prompt before its countdown expired. */
    WAKE_CHECK_TIMED_OUT,
    /** User left the active ringing screen without completing missions or dismiss. */
    LEFT_WHILE_RINGING,
    /** App process was killed or the device restarted while an alarm was actively ringing. */
    PROCESS_KILLED_OR_REBOOTED,
    /** Alarm was ended via Emergency Hold Stop instead of completing wake missions. */
    EMERGENCY_STOP,
    /** Alarm was ended via the fallback slow way-out tasks. */
    WAY_OUT_USED,
    /** Alarm rang until auto-timeout without user response. */
    MISSED_TIMEOUT,
}

@Serializable
enum class EscapeOutcome {
    FAILED_ALARM,
    RE_RANG,
    PULLED_BACK,
    BYPASSED,
}

@Serializable
data class EscapeEvent(
    val id: String,
    val timestampMillis: Long,
    val alarmId: Long,
    val alarmLabel: String,
    val scheduledAtMillis: Long,
    val reason: EscapeReason,
    val outcome: EscapeOutcome,
    val details: String = "",
)

@Serializable
data class EscapeAuditLog(
    val events: List<EscapeEvent> = emptyList(),
)
