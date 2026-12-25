package com.example.service

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

private const val TAG = "TtsManager"

/**
 * Natural Hindi / Hinglish Text-to-Speech manager with live UtteranceProgressListener callbacks
 * driving Aiko's talking & lip/wave animation state.
 */
object TtsManager {
    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var ready: Boolean = false

    @Volatile
    private var speechRate: Float = 1.0f

    @Volatile
    private var voicePitch: Float = 1.08f

    @Volatile
    private var preferredLocaleTag: String = "hi-IN"

    private val pendingQueue = ArrayDeque<String>()

    fun ensureInitialized(context: Context) {
        if (tts != null) return
        synchronized(this) {
            if (tts != null) return
            val appCtx = context.applicationContext
            tts = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    applyLocaleInternal(engine, preferredLocaleTag)
                    engine.setSpeechRate(speechRate)
                    engine.setPitch(voicePitch)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            AssistantStateBus.setSpeaking(true)
                        }

                        override fun onDone(utteranceId: String?) {
                            AssistantStateBus.setSpeaking(false)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            AssistantStateBus.setSpeaking(false)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            AssistantStateBus.setSpeaking(false)
                        }
                    })
                    ready = true
                    Log.d(TAG, "Aiko TTS initialized ($preferredLocaleTag, pitch=$voicePitch, rate=$speechRate)")
                    synchronized(pendingQueue) {
                        while (pendingQueue.isNotEmpty()) {
                            speakInternal(pendingQueue.removeFirst(), flush = false)
                        }
                    }
                } else {
                    Log.e(TAG, "TTS initialization failed with status=$status")
                }
            }
        }
    }

    private fun applyLocaleInternal(engine: TextToSpeech, tag: String) {
        val candidates = when (tag) {
            "en-IN" -> listOf(Locale("en", "IN"), Locale("hi", "IN"), Locale.US)
            "en-US" -> listOf(Locale.US, Locale("en", "IN"))
            else -> listOf(Locale("hi", "IN"), Locale("en", "IN"), Locale.getDefault())
        }
        for (locale in candidates) {
            val code = engine.setLanguage(locale)
            if (code != TextToSpeech.LANG_MISSING_DATA && code != TextToSpeech.LANG_NOT_SUPPORTED) {
                return
            }
        }
        engine.setLanguage(Locale.getDefault())
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.6f, 1.6f)
        tts?.setSpeechRate(speechRate)
    }

    fun setVoicePitch(pitch: Float) {
        voicePitch = pitch.coerceIn(0.75f, 1.45f)
        tts?.setPitch(voicePitch)
    }

    fun setLocalePreference(tag: String) {
        preferredLocaleTag = tag
        tts?.let { if (ready) applyLocaleInternal(it, tag) }
    }

    fun speak(context: Context, text: String, flush: Boolean = true) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        AssistantStateBus.setLastSpokenText(clean)
        ensureInitialized(context)
        if (!ready) {
            synchronized(pendingQueue) {
                if (flush) pendingQueue.clear()
                pendingQueue.addLast(clean)
            }
            return
        }
        speakInternal(clean, flush)
    }

    private fun speakInternal(text: String, flush: Boolean) {
        val engine = tts ?: return
        val params = Bundle()
        val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        AssistantStateBus.setSpeaking(true)
        engine.speak(text, mode, params, "aiko_${System.currentTimeMillis()}")
    }

    fun stop() {
        tts?.stop()
        AssistantStateBus.setSpeaking(false)
    }

    fun shutdown() {
        synchronized(this) {
            ready = false
            pendingQueue.clear()
            AssistantStateBus.setSpeaking(false)
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }
}
