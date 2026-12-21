package com.Lia.assistant.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceTurnLatency(
    val userSpeechEndMs: Long? = null,
    val firstAudioByteMs: Long? = null,
    val turnCompleteMs: Long? = null,
    val toolCallStartMs: Long? = null,
    val toolCallEndMs: Long? = null
) {
    val firstAudioDeltaMs: Long?
        get() = if (userSpeechEndMs != null && firstAudioByteMs != null && firstAudioByteMs >= userSpeechEndMs) {
            firstAudioByteMs - userSpeechEndMs
        } else null

    val totalTurnDeltaMs: Long?
        get() = if (userSpeechEndMs != null && turnCompleteMs != null && turnCompleteMs >= userSpeechEndMs) {
            turnCompleteMs - userSpeechEndMs
        } else null

    val toolDeltaMs: Long?
        get() = if (toolCallStartMs != null && toolCallEndMs != null && toolCallEndMs >= toolCallStartMs) {
            toolCallEndMs - toolCallStartMs
        } else null
}

class VoiceLatencyTracker(private val clockMs: () -> Long = { System.currentTimeMillis() }) {
    private val _currentTurn = MutableStateFlow(VoiceTurnLatency())
    val currentTurn: StateFlow<VoiceTurnLatency> = _currentTurn.asStateFlow()

    private val _reconnectCount = MutableStateFlow(0)
    val reconnectCount: StateFlow<Int> = _reconnectCount.asStateFlow()

    @Synchronized
    fun markUserSpeechEnd(atMs: Long = clockMs()) {
        _currentTurn.value = VoiceTurnLatency(userSpeechEndMs = atMs)
    }

    @Synchronized
    fun markFirstAudioByte(atMs: Long = clockMs()) {
        val cur = _currentTurn.value
        val start = cur.userSpeechEndMs
        if (cur.firstAudioByteMs != null) return
        if (start != null && atMs < start) return
        _currentTurn.value = cur.copy(firstAudioByteMs = atMs)
    }

    @Synchronized
    fun markTurnComplete(atMs: Long = clockMs()) {
        val cur = _currentTurn.value
        val anchor = cur.firstAudioByteMs ?: cur.userSpeechEndMs
        if (anchor != null && atMs < anchor) return
        _currentTurn.value = cur.copy(turnCompleteMs = atMs)
    }

    @Synchronized
    fun markToolStart(atMs: Long = clockMs()) {
        _currentTurn.value = _currentTurn.value.copy(toolCallStartMs = atMs, toolCallEndMs = null)
    }

    @Synchronized
    fun markToolEnd(atMs: Long = clockMs()) {
        val cur = _currentTurn.value
        val start = cur.toolCallStartMs ?: return
        if (atMs < start) return
        _currentTurn.value = cur.copy(toolCallEndMs = atMs)
    }

    @Synchronized
    fun incrementReconnect() {
        _reconnectCount.value = _reconnectCount.value + 1
    }

    @Synchronized
    fun resetReconnects() {
        _reconnectCount.value = 0
    }

    @Synchronized
    fun reset() {
        _currentTurn.value = VoiceTurnLatency()
        _reconnectCount.value = 0
    }
}
