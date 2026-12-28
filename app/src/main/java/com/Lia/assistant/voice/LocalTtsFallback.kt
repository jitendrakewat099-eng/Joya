package com.Lia.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Built-in Android TextToSpeech fallback for weak networks and live audio dropouts
 * so Joya speaks short Hindi/English status, stories, or cached replies immediately without stalling.
 */
object LocalTtsFallback {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var ready = false

    @Volatile
    private var pendingText: String? = null

    fun ensureInit(context: Context) {
        if (tts != null) return
        val appCtx = context.applicationContext
        val initBlock = {
            if (tts == null) {
                runCatching {
                    tts = TextToSpeech(appCtx) { status ->
                        val engine = tts ?: return@TextToSpeech
                        if (status == TextToSpeech.SUCCESS) {
                            val hindi = Locale("hi", "IN")
                            val res = engine.setLanguage(hindi)
                            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                                engine.setLanguage(Locale.getDefault())
                            }
                            engine.setSpeechRate(1.05f)
                            ready = true
                            pendingText?.let { queued ->
                                pendingText = null
                                engine.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "joya_fallback")
                            }
                        }
                    }
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            initBlock()
        } else {
            mainHandler.post { initBlock() }
        }
    }

    fun speak(context: Context, text: String, maxChars: Int = 240) {
        val clean = text.trim().take(maxChars.coerceAtLeast(1))
        if (clean.isEmpty()) return
        ensureInit(context)
        val engine = tts
        if (ready && engine != null) {
            runCatching {
                engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "joya_fallback")
            }
        } else {
            pendingText = clean
        }
    }

    fun stop() {
        pendingText = null
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        pendingText = null
        ready = false
        val engine = tts
        tts = null
        runCatching {
            engine?.stop()
            engine?.shutdown()
        }
    }
}
