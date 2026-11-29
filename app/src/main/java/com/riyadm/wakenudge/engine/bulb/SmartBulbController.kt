package com.riyadm.wakenudge.engine.bulb

import com.riyadm.wakenudge.core.TimeSource
import com.riyadm.wakenudge.domain.model.SmartBulbSettings
import com.riyadm.wakenudge.domain.repository.DiagnosticsLog
import com.riyadm.wakenudge.domain.repository.SettingsRepository
import com.riyadm.wakenudge.engine.RingKind
import com.riyadm.wakenudge.engine.RingPhase
import com.riyadm.wakenudge.engine.RingSession
import com.riyadm.wakenudge.engine.RingSessionStore
import java.io.OutputStreamWriter
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class BulbPhase {
    OFF,
    SUNRISE,
    RINGING,
    DROWSY_ALERT,
    WAKE_COMPLETE,
}

sealed interface BulbDispatchResult {
    data object Idle : BulbDispatchResult
    data object Sending : BulbDispatchResult
    data class Success(val code: Int, val message: String) : BulbDispatchResult
    data class Error(val reason: String) : BulbDispatchResult
}

data class BulbLiveState(
    val phase: BulbPhase = BulbPhase.OFF,
    val colorHex: String = SmartBulbSettings.DEFAULT_SUNRISE_HEX,
    val brightnessPercent: Int = SmartBulbSettings.DEFAULT_BRIGHTNESS,
    val lastDispatchAtMillis: Long = 0L,
    val lastResult: BulbDispatchResult = BulbDispatchResult.Idle,
)

/**
 * Coordinates smart-bulb automation (Cosy Life / Tuya / Home Assistant / IFTTT HTTPS webhook bridge) and powers
 * the live in-app visual bulb simulator. Observes [RingSessionStore.session] so alarm lifecycle transitions drive
 * lighting automatically without altering alarm engine constructor contracts.
 */
@Singleton
class SmartBulbController @Inject constructor(
    private val sessions: RingSessionStore,
    private val settings: SettingsRepository,
    private val diagnostics: DiagnosticsLog,
    private val time: TimeSource,
) {
    private val _liveState = MutableStateFlow(BulbLiveState())
    val liveState: StateFlow<BulbLiveState> = _liveState.asStateFlow()

    private var watchJob: Job? = null

    fun start(scope: CoroutineScope) {
        if (watchJob != null) return
        watchJob = scope.launch {
            var previous: RingSession? = null
            var lastKey = ""
            sessions.session.collect { current ->
                try {
                    val phaseAndLabel: Pair<BulbPhase, String>? = when {
                        current?.phase == RingPhase.SUNRISE ->
                            BulbPhase.SUNRISE to current.alarm.label
                        current?.phase == RingPhase.RINGING && current.kind == RingKind.WAKE_CHECK_RERING ->
                            BulbPhase.DROWSY_ALERT to current.alarm.label
                        current?.phase == RingPhase.RINGING ->
                            BulbPhase.RINGING to current.alarm.label
                        current == null && previous?.phase == RingPhase.RINGING && previous?.isTimer == false ->
                            BulbPhase.WAKE_COMPLETE to previous!!.alarm.label
                        else -> null
                    }
                    if (phaseAndLabel != null) {
                        val (phase, label) = phaseAndLabel
                        val key = "${phase.name}:${current?.alarm?.id ?: previous?.alarm?.id}:${current?.eventId ?: previous?.eventId}"
                        if (key != lastKey) {
                            lastKey = key
                            val cfg = runCatching { settings.current().smartBulb }.getOrDefault(SmartBulbSettings())
                            if (cfg.enabled) {
                                triggerEvent(phase, label, cfg)
                            } else {
                                previewPhase(phase, cfg)
                            }
                        }
                    }
                } catch (c: CancellationException) {
                    throw c
                } catch (t: Throwable) {
                    diagnostics.warn("SmartBulb", "observer error: ${t.message}")
                } finally {
                    previous = current
                }
            }
        }
    }

    fun previewPhase(phase: BulbPhase, config: SmartBulbSettings) {
        val hex = colorForPhase(phase, config)
        val brightness = if (phase == BulbPhase.OFF) 0 else config.brightnessPercent.coerceIn(1, 100)
        _liveState.value = _liveState.value.copy(
            phase = phase,
            colorHex = hex,
            brightnessPercent = brightness,
        )
    }

    suspend fun triggerEvent(
        phase: BulbPhase,
        alarmLabel: String,
        overrideSettings: SmartBulbSettings? = null,
    ): BulbDispatchResult {
        val cfg = overrideSettings ?: runCatching { settings.current().smartBulb }.getOrDefault(SmartBulbSettings())
        val hex = colorForPhase(phase, cfg)
        val brightness = if (phase == BulbPhase.OFF) 0 else cfg.brightnessPercent.coerceIn(1, 100)
        _liveState.value = BulbLiveState(
            phase = phase,
            colorHex = hex,
            brightnessPercent = brightness,
            lastDispatchAtMillis = time.nowMillis(),
            lastResult = BulbDispatchResult.Sending,
        )
        val url = cfg.webhookUrl.trim()
        if (url.isEmpty()) {
            val res = BulbDispatchResult.Error("NO_URL")
            _liveState.value = _liveState.value.copy(lastResult = res)
            return res
        }
        if (!url.startsWith("https://", ignoreCase = true)) {
            val res = BulbDispatchResult.Error("HTTPS_REQUIRED")
            _liveState.value = _liveState.value.copy(lastResult = res)
            return res
        }
        val result = dispatchHttpsWebhook(
            urlString = url,
            authToken = cfg.authToken.trim(),
            phase = phase,
            colorHex = hex,
            brightness = brightness,
            alarmLabel = alarmLabel,
            timestamp = time.nowMillis(),
        )
        _liveState.value = _liveState.value.copy(
            lastDispatchAtMillis = time.nowMillis(),
            lastResult = result,
        )
        return result
    }

    private suspend fun dispatchHttpsWebhook(
        urlString: String,
        authToken: String,
        phase: BulbPhase,
        colorHex: String,
        brightness: Int,
        alarmLabel: String,
        timestamp: Long,
    ): BulbDispatchResult = withContext(Dispatchers.IO) {
        var connection: HttpsURLConnection? = null
        try {
            val parsed = URL(urlString)
            val opened = parsed.openConnection()
            if (opened !is HttpsURLConnection) {
                return@withContext BulbDispatchResult.Error("HTTPS_REQUIRED")
            }
            connection = opened.apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                if (authToken.isNotEmpty()) {
                    setRequestProperty("Authorization", "Bearer $authToken")
                }
            }
            val payload = buildPayloadJson(
                phase = phase,
                colorHex = colorHex,
                brightness = brightness,
                alarmLabel = alarmLabel,
                timestamp = timestamp,
            )

            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }
            val code = connection.responseCode
            val msg = connection.responseMessage.orEmpty()
            if (code in 200..299) {
                diagnostics.info("SmartBulb", "webhook ${phase.name} -> HTTP $code")
                BulbDispatchResult.Success(code, msg.ifBlank { "OK" })
            } else {
                diagnostics.warn("SmartBulb", "webhook ${phase.name} failed -> HTTP $code $msg")
                BulbDispatchResult.Error("HTTP $code ${msg.trim()}".trim())
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            diagnostics.warn("SmartBulb", "webhook ${phase.name} error: ${t.message}")
            BulbDispatchResult.Error(t.message ?: t::class.java.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    companion object {
        private const val TIMEOUT_MS = 5_000

        fun colorForPhase(phase: BulbPhase, cfg: SmartBulbSettings): String = when (phase) {
            BulbPhase.OFF -> "#1F2937"
            BulbPhase.SUNRISE -> cfg.sunriseHex
            BulbPhase.RINGING -> cfg.ringHex
            BulbPhase.DROWSY_ALERT -> cfg.drowsyHex
            BulbPhase.WAKE_COMPLETE -> cfg.awakeHex
        }

        fun buildPayloadJson(
            phase: BulbPhase,
            colorHex: String,
            brightness: Int,
            alarmLabel: String,
            timestamp: Long,
        ): String = buildJsonObject {
            put("app", "WakeNudge")
            put("event", phase.name)
            put("power", phase != BulbPhase.OFF)
            put("colorHex", colorHex)
            put("brightness", brightness)
            put("alarmLabel", alarmLabel)
            put("timestamp", timestamp)
        }.toString()
    }
}
