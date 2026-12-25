package com.example.service

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

private const val TAG = "TtsManager"

/**
 * Natural Hindi / Hinglish Text-to-Speech manager with queued initialization support.
 */
object TtsManager {
    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var ready: Boolean = false

    @Volatile
    private var speechRate: Float = 1.0f

    private val pendingQueue = ArrayDeque<String>()

    fun ensureInitialized(context: Context) {
        if (tts != null) return
        synchronized(this) {
            if (tts != null) return
            val appCtx = context.applicationContext
            tts = TextToSpeech(appCtx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val engine = tts ?: return@TextToSpeech
                    val hindiLocale = Locale("hi", "IN")
                    val indianEnglish = Locale("en", "IN")
                    val result = when {
                        isLocaleUsable(engine.setLanguage(hindiLocale)) -> "hi-IN"
                        isLocaleUsable(engine.setLanguage(indianEnglish)) -> "en-IN"
                        else -> {
                            engine.setLanguage(Locale.getDefault())
                            Locale.getDefault().toLanguageTag()
                        }
                    }
                    engine.setSpeechRate(speechRate)
                    engine.setPitch(1.0f)
                    ready = true
                    Log.d(TAG, "TTS initialized with locale: $result")
                    synchronized(pendingQueue) {
                        while (pendingQueue.isNotEmpty()) {
                            val next = pendingQueue.removeFirst()
                            speakInternal(next, flush = false)
                        }
                    }
                } else {
                    Log.e(TAG, "TTS initialization failed with status=$status")
                }
            }
        }
    }

    private fun isLocaleUsable(code: Int): Boolean =
        code != TextToSpeech.LANG_MISSING_DATA && code != TextToSpeech.LANG_NOT_SUPPORTED

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.6f, 1.6f)
        tts?.setSpeechRate(speechRate)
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
        engine.speak(text, mode, params, "studyflow_${System.currentTimeMillis()}")
    }

    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        synchronized(this) {
            ready = false
            pendingQueue.clear()
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }
}
