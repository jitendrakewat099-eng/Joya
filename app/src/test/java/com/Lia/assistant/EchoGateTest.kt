package com.Lia.assistant

import com.Lia.assistant.voice.LiveAudioIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoGateTest {

    @Test
    fun blocksLowLevelEchoDuringPlaybackAnd300msTail() {
        assertEquals(0.045f, LiveAudioIO.ECHO_GATE_THRESHOLD_RMS, 0.0001f)
        assertEquals(300L, LiveAudioIO.ECHO_GATE_TAIL_MS)

        // Quiet echo during active queued audio must be suppressed
        assertFalse(
            LiveAudioIO.shouldForwardMicFrame(
                rmsLevel = 0.02f,
                nowMs = 1_000L,
                lastPlaybackMs = 950L,
                hasQueuedAudio = true
            )
        )
        // Quiet reverb within 300ms tail after playback drains must be suppressed
        assertFalse(
            LiveAudioIO.shouldForwardMicFrame(
                rmsLevel = 0.03f,
                nowMs = 1_250L,
                lastPlaybackMs = 1_000L,
                hasQueuedAudio = false
            )
        )
        // Loud user barge-in breaks right through even during playback
        assertTrue(
            LiveAudioIO.shouldForwardMicFrame(
                rmsLevel = 0.08f,
                nowMs = 1_100L,
                lastPlaybackMs = 1_000L,
                hasQueuedAudio = true
            )
        )
        // After 300ms tail expires, quiet speech passes normally
        assertTrue(
            LiveAudioIO.shouldForwardMicFrame(
                rmsLevel = 0.01f,
                nowMs = 1_350L,
                lastPlaybackMs = 1_000L,
                hasQueuedAudio = false
            )
        )
    }
}
