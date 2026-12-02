package com.riyadm.wakenudge.engine.audio

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/**
 * Speaks the time/label with the device's text-to-speech engine, preferring an installed (offline) voice and never
 * asking for network synthesis. If no engine is available the alarm simply rings without announcements.
 */
class VoiceAnnouncer(
    context: Context,
    private val onSpeaking: (Boolean) -> Unit,
    private val onProblem: (String) -> Unit,
) {
    private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var failed = false
    @Volatile private var closed = false
    @Volatile private var queued: String? = null
    private val appContext = context.applicationContext

    init {
        tts = TextToSpeech(appContext) { status ->
            if (closed) {
                runCatching { tts?.stop(); tts?.shutdown() }
                tts = null
                queued = null
                return@TextToSpeech
            }
            if (status != TextToSpeech.SUCCESS) {
                failed = true
                queued = null
                onProblem("TextToSpeech init failed ($status)")
            } else {
                configure()
                ready = true
                val pending = queued
                queued = null
                if (!closed && pending != null) speak(pending)
            }
        }
    }

    private fun configure() {
        val engine = tts ?: return
        engine.setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
        )
        val locale = Locale.getDefault()
        val result = engine.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            onProblem("TTS has no voice for $locale")
        }
        val offline: Voice? = runCatching {
            engine.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired && it.locale.language == locale.language && !it.features.orEmpty().contains("notInstalled") }
                .maxByOrNull { it.quality }
        }.getOrNull()
        if (offline != null) engine.voice = offline
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { if (!closed) onSpeaking(true) }
            override fun onDone(utteranceId: String?) = onSpeaking(false)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = onSpeaking(false)
        })
    }

    fun speak(text: String) {
        if (failed || closed || text.isBlank()) return
        if (!ready) {
            queued = text
            return
        }
        val result = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "wakenudge-announce")
        if (result != TextToSpeech.SUCCESS) onProblem("TTS speak failed ($result)")
    }

    /** Immediately silences any in-flight or queued speech without destroying the TTS engine. */
    fun stopSpeaking() {
        queued = null
        runCatching { tts?.stop() }
        onSpeaking(false)
    }

    fun shutdown() {
        closed = true
        queued = null
        ready = false
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        onSpeaking(false)
    }
}
