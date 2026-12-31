package com.Lia.assistant

import com.Lia.assistant.voice.GeminiLiveClient
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiLiveClientTest {

    @Before
    fun setUp() {
        GeminiLiveClient.clearLiveCooldowns()
    }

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
    fun primaryModelIsLive1WithAllFallbacksIncluding31Preview() {
        assertEquals("models/gemini-live-1", GeminiLiveClient.MODEL)
        assertEquals(
            listOf(
                "models/gemini-live-1",
                "models/gemini-live-duplex-1",
                "models/gemini-4-live",
                "models/gemini-2.5-flash-native-audio-preview-12-2025",
                "models/gemini-3.1-flash-live-preview"
            ),
            GeminiLiveClient.LIVE_MODEL_CHAIN
        )
        assertFalse(GeminiLiveClient.MODEL.contains("3.1"))
    }

    @Test
    fun liveCooldownSkipsFailedModelsAndPicksSoonestExpiringWhenAllCoolDown() {
        val now = 2_000_000L
        GeminiLiveClient.markLiveModelCooldown("models/gemini-live-1", 429, "rate limit", nowMs = now)
        assertTrue(GeminiLiveClient.isLiveModelCoolingDown("models/gemini-live-1", nowMs = now + 1_000L))
        assertEquals(1, GeminiLiveClient.selectNextLiveModelIndex(0, nowMs = now + 1_000L))

        GeminiLiveClient.markLiveModelCooldown("models/gemini-live-duplex-1", 404, "not found", nowMs = now)
        assertEquals(2, GeminiLiveClient.selectNextLiveModelIndex(0, nowMs = now + 1_000L))

        // Put all models in cooldown; index 2 expires earliest so it must be picked.
        GeminiLiveClient.markLiveModelCooldown("models/gemini-4-live", 429, "quota", nowMs = now - 30_000L)
        GeminiLiveClient.markLiveModelCooldown(
            "models/gemini-2.5-flash-native-audio-preview-12-2025",
            503,
            "unavailable",
            nowMs = now
        )
        GeminiLiveClient.markLiveModelCooldown(
            "models/gemini-3.1-flash-live-preview",
            503,
            "unavailable",
            nowMs = now
        )
        assertEquals(2, GeminiLiveClient.selectNextLiveModelIndex(0, nowMs = now + 1_000L))
        assertTrue(GeminiLiveClient.soonestLiveCooldownWaitMs(nowMs = now + 1_000L) in 50L..2_000L)

        // After 45s retryable cooldown expires, gemini-live-1 is available again.
        assertFalse(GeminiLiveClient.isLiveModelCoolingDown("models/gemini-live-1", nowMs = now + 46_000L))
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
