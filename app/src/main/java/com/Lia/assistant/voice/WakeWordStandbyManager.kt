package com.Lia.assistant.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class StandbyState {
    OFF,
    LISTENING_FOR_WAKE,
    TRIGGERED_LIVE,
    PAUSED_NO_MIC,
    UNAVAILABLE
}

internal object WakeStandbyPolicy {
    const val WATCHDOG_INTERVAL_MS = 10_000L
    const val STALL_RECREATE_MS = 22_000L
    const val POST_END_OF_SPEECH_TIMEOUT_MS = 3_000L
    const val NO_MATCH_RESTART_MS = 450L
    const val RESULT_RESTART_MS = 300L
    const val BUSY_RESTART_MS = 1_000L
    const val IN_CALL_RECHECK_MS = 4_000L

    fun shouldPauseForAudioMode(audioMode: Int): Boolean =
        audioMode == AudioManager.MODE_IN_CALL ||
            audioMode == AudioManager.MODE_RINGTONE ||
            audioMode == AudioManager.MODE_IN_COMMUNICATION

    fun computeErrorBackoffMs(consecutiveErrors: Int): Long {
        val safeCount = consecutiveErrors.coerceIn(1, 6)
        return (400L * safeCount * safeCount / 2).coerceIn(400L, 5_000L)
    }
}

/**
 * Lightweight 24/7 wake-word standby listener backed by Android SpeechRecognizer
 * (prefers on-device recognizer on Android 12+ to minimize battery & network cost).
 * Releases the microphone completely before handing off to [VoiceSessionManager].
 */
object WakeWordStandbyManager {
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(StandbyState.OFF)
    val state: StateFlow<StandbyState> = _state.asStateFlow()

    private val _lastHeard = MutableStateFlow("")
    val lastHeard: StateFlow<String> = _lastHeard.asStateFlow()

    private val _wakeCount = MutableStateFlow(0)
    val wakeCount: StateFlow<Int> = _wakeCount.asStateFlow()

    private val _usingOnDevice = MutableStateFlow(false)
    val usingOnDevice: StateFlow<Boolean> = _usingOnDevice.asStateFlow()

    private var appContext: Context? = null
    private var recognizer: SpeechRecognizer? = null
    private var onWakeCallback: ((String) -> Unit)? = null
    private var running = false
    private var consecutiveErrors = 0
    private var forceStandardRecognizer = false
    private var restartRunnable: Runnable? = null
    private var watchdogRunnable: Runnable? = null
    private var lastCallbackMs = 0L

    private const val WATCHDOG_INTERVAL_MS = WakeStandbyPolicy.WATCHDOG_INTERVAL_MS
    private const val STALL_RECREATE_MS = WakeStandbyPolicy.STALL_RECREATE_MS
    private const val POST_END_OF_SPEECH_TIMEOUT_MS = WakeStandbyPolicy.POST_END_OF_SPEECH_TIMEOUT_MS
    private const val NO_MATCH_RESTART_MS = WakeStandbyPolicy.NO_MATCH_RESTART_MS
    private const val RESULT_RESTART_MS = WakeStandbyPolicy.RESULT_RESTART_MS
    private const val BUSY_RESTART_MS = WakeStandbyPolicy.BUSY_RESTART_MS
    private const val IN_CALL_RECHECK_MS = WakeStandbyPolicy.IN_CALL_RECHECK_MS

    fun start(context: Context, onWake: (trailingCommand: String) -> Unit) {
        val ctx = context.applicationContext
        mainHandler.post {
            appContext = ctx
            onWakeCallback = onWake

            val hasMic = ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasMic) {
                _state.value = StandbyState.PAUSED_NO_MIC
                running = false
                destroyRecognizerLocked()
                return@post
            }

            if (!canCreateRecognizer(ctx)) {
                _state.value = StandbyState.UNAVAILABLE
                running = false
                destroyRecognizerLocked()
                return@post
            }

            running = true
            consecutiveErrors = 0
            lastCallbackMs = System.currentTimeMillis()
            _state.value = StandbyState.LISTENING_FOR_WAKE
            startListeningLocked(ctx)
            startWatchdogLocked()
        }
    }

    fun markLiveActive() {
        mainHandler.post {
            running = false
            cancelRestartLocked()
            stopWatchdogLocked()
            destroyRecognizerLocked()
            _state.value = StandbyState.TRIGGERED_LIVE
        }
    }

    fun stop() {
        mainHandler.post {
            running = false
            onWakeCallback = null
            cancelRestartLocked()
            stopWatchdogLocked()
            destroyRecognizerLocked()
            _state.value = StandbyState.OFF
        }
    }

    private fun canCreateRecognizer(ctx: Context): Boolean {
        val onDeviceOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
        return onDeviceOk || SpeechRecognizer.isRecognitionAvailable(ctx)
    }

    private fun ensureRecognizerLocked(ctx: Context) {
        if (recognizer != null) return
        val tryOnDevice = !forceStandardRecognizer &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
        val created = if (tryOnDevice) {
            _usingOnDevice.value = true
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) }.getOrNull()
        } else {
            _usingOnDevice.value = false
            null
        } ?: run {
            _usingOnDevice.value = false
            runCatching { SpeechRecognizer.createSpeechRecognizer(ctx) }.getOrNull()
        }

        if (created == null) {
            _state.value = StandbyState.UNAVAILABLE
            running = false
            return
        }

        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                lastCallbackMs = System.currentTimeMillis()
                if (running) _state.value = StandbyState.LISTENING_FOR_WAKE
            }

            override fun onBeginningOfSpeech() {
                lastCallbackMs = System.currentTimeMillis()
            }
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                lastCallbackMs = System.currentTimeMillis()
                // Guard against devices where onEndOfSpeech fires but onResults/onError never arrive.
                if (running) {
                    scheduleRestartLocked(delayMs = POST_END_OF_SPEECH_TIMEOUT_MS)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                lastCallbackMs = System.currentTimeMillis()
                checkMatches(partialResults)
            }

            override fun onResults(results: Bundle?) {
                lastCallbackMs = System.currentTimeMillis()
                consecutiveErrors = 0
                val triggered = checkMatches(results)
                if (!triggered && running) {
                    scheduleRestartLocked(delayMs = RESULT_RESTART_MS)
                }
            }

            override fun onError(error: Int) {
                lastCallbackMs = System.currentTimeMillis()
                if (!running) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        _state.value = StandbyState.PAUSED_NO_MIC
                        running = false
                        destroyRecognizerLocked()
                    }
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        consecutiveErrors = 0
                        scheduleRestartLocked(delayMs = NO_MATCH_RESTART_MS)
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        scheduleRestartLocked(delayMs = BUSY_RESTART_MS)
                    }
                    else -> {
                        consecutiveErrors += 1
                        if (_usingOnDevice.value && consecutiveErrors >= 2) {
                            // Offline hi-IN pack may be missing on this device — fall back to standard recognizer.
                            forceStandardRecognizer = true
                            _usingOnDevice.value = false
                            consecutiveErrors = 0
                            destroyRecognizerLocked()
                            scheduleRestartLocked(delayMs = RESULT_RESTART_MS)
                            return
                        }
                        val backoff = WakeStandbyPolicy.computeErrorBackoffMs(consecutiveErrors)
                        if (error == SpeechRecognizer.ERROR_CLIENT) {
                            destroyRecognizerLocked()
                        }
                        scheduleRestartLocked(delayMs = backoff)
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        recognizer = created
    }

    private fun checkMatches(bundle: Bundle?): Boolean {
        if (!running) return false
        val ctx = appContext ?: return false
        val matches = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        if (matches.isEmpty()) return false

        val customPhrase = NovaPreferences.getString(
            ctx,
            NovaPreferences.Keys.WAKE_PHRASE,
            WakeWordMatcher.DEFAULT_WAKE_PHRASE
        ).ifBlank { WakeWordMatcher.DEFAULT_WAKE_PHRASE }
        val assistantName = NovaPreferences.getString(
            ctx,
            NovaPreferences.Keys.ASSISTANT_NAME,
            AssistantBrand.NAME
        ).ifBlank { AssistantBrand.NAME }

        _lastHeard.value = matches.first()
        for (candidate in matches) {
            val result = WakeWordMatcher.match(candidate, customPhrase, assistantName)
            if (result.matched) {
                val cb = onWakeCallback
                running = false
                cancelRestartLocked()
                destroyRecognizerLocked()
                _wakeCount.value = _wakeCount.value + 1
                _state.value = StandbyState.TRIGGERED_LIVE
                cb?.invoke(result.trailingCommand)
                return true
            }
        }
        return false
    }

    private fun startListeningLocked(ctx: Context) {
        val audioMode = runCatching {
            ctx.getSystemService(AudioManager::class.java)?.mode ?: AudioManager.MODE_NORMAL
        }.getOrDefault(AudioManager.MODE_NORMAL)
        if (WakeStandbyPolicy.shouldPauseForAudioMode(audioMode)) {
            destroyRecognizerLocked()
            scheduleRestartLocked(delayMs = IN_CALL_RECHECK_MS)
            return
        }
        ensureRecognizerLocked(ctx)
        val sr = recognizer ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, _usingOnDevice.value)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1_000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2_200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_800L)
        }
        runCatching { sr.startListening(intent) }.onFailure {
            scheduleRestartLocked(delayMs = BUSY_RESTART_MS)
        }
    }

    private fun scheduleRestartLocked(delayMs: Long) {
        cancelRestartLocked()
        val runnable = Runnable {
            val ctx = appContext ?: return@Runnable
            if (!running) return@Runnable
            startListeningLocked(ctx)
        }
        restartRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }

    private fun startWatchdogLocked() {
        stopWatchdogLocked()
        val runnable = object : Runnable {
            override fun run() {
                if (!running) return
                val ctx = appContext ?: return
                val silentMs = System.currentTimeMillis() - lastCallbackMs
                if (silentMs >= STALL_RECREATE_MS) {
                    lastCallbackMs = System.currentTimeMillis()
                    destroyRecognizerLocked()
                    startListeningLocked(ctx)
                }
                mainHandler.postDelayed(this, WATCHDOG_INTERVAL_MS)
            }
        }
        watchdogRunnable = runnable
        mainHandler.postDelayed(runnable, WATCHDOG_INTERVAL_MS)
    }

    private fun stopWatchdogLocked() {
        watchdogRunnable?.let { mainHandler.removeCallbacks(it) }
        watchdogRunnable = null
    }

    private fun cancelRestartLocked() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun destroyRecognizerLocked() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }
}
