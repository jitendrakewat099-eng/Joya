package com.Lia.assistant.voice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class EchoGuardEngine(
    private val scope: CoroutineScope,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val echoTailMs: Long = ECHO_TAIL_MS,
    private val watchdogMs: Long = WATCHDOG_MS
) {
    companion object {
        const val ECHO_TAIL_MS = 450L
        const val WATCHDOG_MS = 60_000L
    }

    private var activePlaybackCount = 0
    private var muted = false
    private var muteStartedAtMs = 0L
    private var tailJob: Job? = null
    private var watchdogJob: Job? = null

    @Synchronized
    fun notifyPlaybackStarted() {
        tailJob?.cancel()
        tailJob = null
        activePlaybackCount++
        if (!muted) {
            muted = true
            muteStartedAtMs = clockMs()
            scheduleWatchdog()
        }
    }

    @Synchronized
    fun notifyPlaybackStopped() {
        if (activePlaybackCount > 0) {
            activePlaybackCount--
        }
        if (activePlaybackCount == 0 && muted) {
            tailJob?.cancel()
            tailJob = scope.launch {
                delay(echoTailMs)
                synchronized(this@EchoGuardEngine) {
                    if (activePlaybackCount == 0) {
                        muted = false
                        watchdogJob?.cancel()
                        watchdogJob = null
                    }
                }
            }
        }
    }

    @Synchronized
    fun isMicMuted(): Boolean {
        if (muted && activePlaybackCount > 0 && clockMs() - muteStartedAtMs >= watchdogMs) {
            muted = false
            activePlaybackCount = 0
            tailJob?.cancel()
            tailJob = null
            watchdogJob?.cancel()
            watchdogJob = null
        }
        return muted
    }

    @Synchronized
    fun reset() {
        activePlaybackCount = 0
        muted = false
        muteStartedAtMs = 0L
        tailJob?.cancel()
        tailJob = null
        watchdogJob?.cancel()
        watchdogJob = null
    }

    private fun scheduleWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            delay(watchdogMs)
            synchronized(this@EchoGuardEngine) {
                if (muted) {
                    muted = false
                    activePlaybackCount = 0
                    tailJob?.cancel()
                    tailJob = null
                }
            }
        }
    }
}

object EchoGuard {
    private val defaultScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val engine = EchoGuardEngine(defaultScope)

    fun notifyPlaybackStarted() = engine.notifyPlaybackStarted()
    fun notifyPlaybackStopped() = engine.notifyPlaybackStopped()
    fun isMicMuted(): Boolean = engine.isMicMuted()
    fun reset() = engine.reset()
}
