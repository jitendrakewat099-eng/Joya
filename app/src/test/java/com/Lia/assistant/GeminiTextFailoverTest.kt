package com.Lia.assistant

import com.Lia.assistant.voice.GeminiTextClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GeminiTextFailoverTest {

    @Before
    fun setUp() {
        GeminiTextClient.clearModelCache()
    }

    @Test
    fun textModelChainContainsAllRequestedModelsInPriorityOrder() {
        val expected = listOf(
            "gemini-helium",
            "gemini-4-hydrogen",
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3-flash-preview",
            "gemma-4-31b-it",
            "gemma-4-26b-a4b-it"
        )
        assertEquals(expected, GeminiTextClient.TEXT_MODEL_CHAIN)
    }

    @Test
    fun cooldownSkipsFailedModelAndMovesToNextAutomatically() {
        val now = 1_000_000L
        val chainBefore = GeminiTextClient.buildFailoverChain(emptyList(), nowMs = now)
        assertEquals("gemini-helium", chainBefore.first())

        // Simulate gemini-helium hitting 429 rate limit
        GeminiTextClient.markModelCooldown("gemini-helium", 429, nowMs = now)
        assertTrue(GeminiTextClient.isModelCoolingDown("gemini-helium", nowMs = now + 1_000L))
        val chainAfter429 = GeminiTextClient.buildFailoverChain(emptyList(), nowMs = now + 1_000L)
        assertEquals("gemini-4-hydrogen", chainAfter429.first())
        assertFalse(chainAfter429.contains("gemini-helium"))

        // After 90s cooldown expires, gemini-helium returns automatically
        assertFalse(GeminiTextClient.isModelCoolingDown("gemini-helium", nowMs = now + 91_000L))
        val chainRecovered = GeminiTextClient.buildFailoverChain(emptyList(), nowMs = now + 91_000L)
        assertEquals("gemini-helium", chainRecovered.first())
    }

    @Test
    fun pickBestModelPrefersUserChainOverOtherModels() {
        val sampleModelsJson = """
            {
              "models": [
                {"name": "models/gemini-2.5-flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemma-4-31b-it", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.8-flash", "supportedGenerationMethods": ["generateContent"]}
              ]
            }
        """.trimIndent()
        assertEquals("gemini-3.8-flash", GeminiTextClient.pickBestModelFromListJson(sampleModelsJson))
    }

    @Test
    fun buildFailoverChainNeverLeavesEmptyListWhenAllModelsCoolDown() {
        val now = 5_000_000L
        GeminiTextClient.TEXT_MODEL_CHAIN.forEach { m ->
            GeminiTextClient.markModelCooldown(m, 429, nowMs = now)
        }
        val fallback = GeminiTextClient.buildFailoverChain(emptyList(), nowMs = now + 1_000L)
        assertEquals(GeminiTextClient.TEXT_MODEL_CHAIN.size, fallback.size)
        assertEquals("gemini-helium", fallback.first())
    }
}
