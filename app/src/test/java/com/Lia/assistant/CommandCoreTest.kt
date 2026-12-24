package com.Lia.assistant

import com.Lia.assistant.core.ClipboardAction
import com.Lia.assistant.core.ClipboardIntelHelper
import com.Lia.assistant.core.DeepResearchEngine
import com.Lia.assistant.core.DeviceTelemetry
import com.Lia.assistant.core.DeviceTelemetrySnapshot
import com.Lia.assistant.core.LongTermMemoryStore
import com.Lia.assistant.core.MemoryCategory
import com.Lia.assistant.core.MemoryEntry
import com.Lia.assistant.core.RoutineEntry
import com.Lia.assistant.core.RoutineStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandCoreTest {

    @Test
    fun longTermMemory_serializesSearchesAndCapsPromptContext() {
        val entries = listOf(
            MemoryEntry("m1", "Prefers short Hinglish replies", MemoryCategory.PREFERENCE, 100L),
            MemoryEntry("m2", "Building rooftop cafe website in 3D", MemoryCategory.PROJECT, 200L),
            MemoryEntry("m3", "Morning workout at 7 AM", MemoryCategory.FACT, 300L)
        )
        val roundTripped = LongTermMemoryStore.parseList(LongTermMemoryStore.serialize(entries))
        assertEquals(3, roundTripped.size)
        assertEquals(MemoryCategory.PROJECT, roundTripped[1].category)

        val hits = LongTermMemoryStore.search(roundTripped, "cafe")
        assertEquals(1, hits.size)
        assertEquals("m2", hits[0].id)

        val catHits = LongTermMemoryStore.search(roundTripped, "preference")
        assertEquals(1, catHits.size)
        assertEquals("m1", catHits[0].id)

        val context = LongTermMemoryStore.buildPromptContext(roundTripped, maxChars = 120)
        assertTrue(context.startsWith("Long-term user memory"))
        assertTrue(context.length <= 120)
    }

    @Test
    fun routinesAndBriefing_roundTripAndFormatLiveTelemetry() {
        val routines = listOf(
            RoutineEntry("r1", "Morning Briefing", "Daily · 8 AM", "Give me focus tips", true, 500L),
            RoutineEntry("r2", "Night Wrap", "Daily · 10 PM", "Plan tomorrow", false, 0L)
        )
        val parsed = RoutineStore.parseList(RoutineStore.serialize(routines))
        assertEquals(2, parsed.size)
        assertEquals("Morning Briefing", parsed[0].title)
        assertEquals(false, parsed[1].enabled)

        val snap = DeviceTelemetrySnapshot(
            ramUsedMb = 2048L,
            ramTotalMb = 4096L,
            ramPercent = 0.5f,
            storageUsedGb = 24.5f,
            storageTotalGb = 64.0f,
            storagePercent = 0.38f,
            batteryPercent = 82,
            isCharging = true,
            batteryTempC = 32.0f,
            signalBars = 3,
            networkLabel = "Wi-Fi",
            uptimeLabel = "2h 15m"
        )
        val brief = RoutineStore.buildOpeningBriefing(
            userName = "Jitendra",
            telemetry = snap,
            lastConversationTitle = "Cafe Website",
            memoryCount = 4,
            activeRoutineCount = 1,
            nowMs = 1_700_000_000_000L
        )
        assertTrue(brief.contains("Jitendra"))
        assertTrue(brief.contains("82%"))
        assertTrue(brief.contains("charging"))
        assertTrue(brief.contains("Wi-Fi"))
        assertTrue(brief.contains("Cafe Website"))
        assertTrue(brief.contains("4 saved memories"))
        assertTrue(brief.contains("1 active routines"))
    }

    @Test
    fun telemetryAndClipboardHelpers_formatCleanly() {
        assertEquals(0.5f, DeviceTelemetry.computeFraction(50.0, 100.0), 0.001f)
        assertEquals(0f, DeviceTelemetry.computeFraction(10.0, 0.0), 0.001f)
        assertEquals("45m", DeviceTelemetry.formatUptime(45 * 60_000L))
        assertEquals("2h 10m", DeviceTelemetry.formatUptime(130 * 60_000L))
        assertEquals("1d 2h", DeviceTelemetry.formatUptime(26 * 60 * 60_000L))

        val sumPrompt = ClipboardIntelHelper.buildPrompt(ClipboardAction.SUMMARIZE, "Hello world")
        assertTrue(sumPrompt.contains("3 crisp bullet points"))
        assertTrue(sumPrompt.contains("Hello world"))
    }

    @Test
    fun deepResearchEngine_plansQueriesExtractsCitationsAndConfidence() {
        val qs = DeepResearchEngine.buildResearchQuestions("ISRO Gaganyaan")
        assertEquals(3, qs.size)
        assertTrue(qs[0].contains("ISRO Gaganyaan"))

        val payload = JSONObject().put(
            "results",
            JSONArray().put(
                JSONObject()
                    .put("title", "Gaganyaan")
                    .put("snippet", "India's human spaceflight programme.")
                    .put("url", "https://en.wikipedia.org/wiki/Gaganyaan")
                    .put("source", "Wikipedia (en)")
            )
        )
        val citations = DeepResearchEngine.extractCitations(payload)
        assertEquals(1, citations.size)
        assertEquals("Gaganyaan", citations[0].title)

        assertTrue(DeepResearchEngine.computeConfidenceLabel(4, true).startsWith("High"))
        assertTrue(DeepResearchEngine.computeConfidenceLabel(2, true).startsWith("Medium"))
        assertTrue(DeepResearchEngine.computeConfidenceLabel(1, false).startsWith("Limited"))
    }
}
