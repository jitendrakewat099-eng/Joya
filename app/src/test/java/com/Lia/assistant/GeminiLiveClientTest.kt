package com.Lia.assistant

import com.Lia.assistant.voice.GeminiLiveClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveClientTest {

    private val noopListener = object : GeminiLiveClient.Listener {
        override fun onSetupComplete() {}
        override fun onAudioChunk(bytes: ByteArray) {}
        override fun onInputTranscript(text: String) {}
        override fun onOutputTranscript(text: String) {}
        override fun onToolCall(id: String, name: String, args: JSONObject) {}
        override fun onTurnComplete() {}
        override fun onInterrupted() {}
        override fun onError(message: String) {}
        override fun onClosed() {}
    }

    @Test
    fun primaryModelIsLive1WithAllFallbacksAndExcludes31Live() {
        assertEquals("models/gemini-live-1", GeminiLiveClient.MODEL)
        assertEquals("models/gemini-live-1", GeminiLiveClient.LIVE_MODEL_CHAIN.first())
        assertTrue(GeminiLiveClient.LIVE_MODEL_CHAIN.contains("models/gemini-4-live"))
        assertTrue(GeminiLiveClient.LIVE_MODEL_CHAIN.contains("models/gemini-2.5-flash-native-audio-preview-12-2025"))
        assertTrue(GeminiLiveClient.LIVE_MODEL_CHAIN.contains("models/gemini-live-duplex-1"))
        assertFalse(GeminiLiveClient.MODEL.contains("3.1"))
        assertTrue(GeminiLiveClient.LIVE_MODEL_CHAIN.none { it.contains("3.1-flash-live") })
    }

    @Test
    fun setupPayloadEnablesSlidingWindowAndSessionResumption() {
        val client = GeminiLiveClient(apiKey = "test-key", listener = noopListener)
        val payload = client.buildSetupPayload(
            systemInstruction = "Be Joya",
            voiceName = "Leda",
            resumptionHandle = null
        )
        val setup = payload.getJSONObject("setup")
        assertEquals("models/gemini-live-1", setup.getString("model"))
        assertTrue(setup.has("contextWindowCompression"))
        assertTrue(setup.getJSONObject("contextWindowCompression").has("slidingWindow"))
        val resumption = setup.getJSONObject("sessionResumption")
        assertFalse(resumption.has("transparent"))
        assertFalse(resumption.has("handle"))

        val minimal = client.buildSetupPayload(
            systemInstruction = "Be Joya",
            voiceName = "Leda",
            resumptionHandle = "ignored",
            enableSessionExtensions = false
        ).getJSONObject("setup")
        assertFalse(minimal.has("contextWindowCompression"))
        assertFalse(minimal.has("sessionResumption"))

        val voiceOnly = client.buildSetupPayload(
            systemInstruction = "Be Joya",
            voiceName = "Leda",
            resumptionHandle = "ignored",
            enableSessionExtensions = false,
            includeTools = false
        ).getJSONObject("setup")
        assertFalse(voiceOnly.has("contextWindowCompression"))
        assertFalse(voiceOnly.has("sessionResumption"))
        assertFalse(voiceOnly.has("tools"))
    }

    @Test
    fun setupPayloadIncludesResumptionHandleAndCustomFallbackModel() {
        val client = GeminiLiveClient(
            apiKey = "test-key",
            listener = noopListener,
            model = "models/gemini-4-live"
        )
        val payload = client.buildSetupPayload(
            systemInstruction = "Be Joya",
            voiceName = "Leda",
            resumptionHandle = "resume-token-123"
        )
        val setup = payload.getJSONObject("setup")
        assertEquals("models/gemini-4-live", setup.getString("model"))
        val resumption = setup.getJSONObject("sessionResumption")
        assertEquals("resume-token-123", resumption.getString("handle"))
        assertFalse(resumption.has("transparent"))
    }
}
