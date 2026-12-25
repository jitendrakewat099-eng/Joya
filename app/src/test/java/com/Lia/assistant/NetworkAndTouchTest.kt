package com.Lia.assistant

import com.Lia.assistant.core.NetworkLevel
import com.Lia.assistant.core.NetworkMonitorStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NetworkAndTouchTest {

    @Before
    fun setUp() {
        NetworkMonitorStore.resetRuntimeMetricsForTest()
    }

    @Test
    fun classifyNetworkLevelMapsToHindiTiers() {
        assertEquals(NetworkLevel.OFFLINE, NetworkMonitorStore.classifyNetworkLevel(false, 0, 0, 0))
        assertEquals(NetworkLevel.GOOD, NetworkMonitorStore.classifyNetworkLevel(true, 80, 0, 10_000))
        assertEquals(NetworkLevel.OK, NetworkMonitorStore.classifyNetworkLevel(true, 320, 8, 2_000))
        assertEquals(NetworkLevel.WEAK, NetworkMonitorStore.classifyNetworkLevel(true, 900, 25, 300))
        assertEquals("अच्छा", NetworkLevel.GOOD.labelHindi)
        assertEquals("ठीक", NetworkLevel.OK.labelHindi)
        assertEquals("कमज़ोर", NetworkLevel.WEAK.labelHindi)
    }

    @Test
    fun packetLossAndSignalDropTriggerPrepareSwitchAndDualPath() {
        val loss = NetworkMonitorStore.computePacketLossPercent(listOf(true, false, true, false, true))
        assertEquals(40, loss)
        val dropRate = NetworkMonitorStore.computeSignalDropRatePerMin(listOf(0L to -60, 60_000L to -78))
        assertEquals(18.0, dropRate, 0.1)
        assertTrue(NetworkMonitorStore.shouldPrepareSwitch(loss, 0.0))
        assertTrue(NetworkMonitorStore.shouldPrepareSwitch(0, dropRate))
        assertFalse(NetworkMonitorStore.shouldPrepareSwitch(5, 2.0))
        assertTrue(NetworkMonitorStore.shouldUseDualPath(NetworkLevel.WEAK, 0))
        assertTrue(NetworkMonitorStore.shouldUseDualPath(NetworkLevel.OK, 15))
        assertFalse(NetworkMonitorStore.shouldUseDualPath(NetworkLevel.GOOD, 0))
    }

    @Test
    fun retryBackoffIdempotencyAndRouteLearningWork() {
        assertEquals(2_000L, NetworkMonitorStore.computeBackoffMs(1))
        assertEquals(4_000L, NetworkMonitorStore.computeBackoffMs(2))
        assertTrue(NetworkMonitorStore.shouldGiveUpRetry(NetworkMonitorStore.MAX_RETRY_ATTEMPTS))
        assertFalse(NetworkMonitorStore.shouldGiveUpRetry(1))

        assertTrue(NetworkMonitorStore.tryRegisterIdempotencyKey("msg-42"))
        assertFalse(NetworkMonitorStore.tryRegisterIdempotencyKey("msg-42"))

        NetworkMonitorStore.recordRouteLatency("route_b", 120)
        NetworkMonitorStore.recordRouteLatency("route_a", 450)
        assertEquals(listOf("route_b", "route_a"), NetworkMonitorStore.preferredRouteOrder(listOf("route_a", "route_b")))
    }

    @Test
    fun chunkingCacheStalenessAndDiagnosisWork() {
        val chunks = NetworkMonitorStore.chunkPayload("abcdefghij", maxChunkChars = 4)
        assertEquals(listOf("abcd", "efgh", "ij"), chunks)
        assertEquals(listOf(1), NetworkMonitorStore.missingChunkIndices(3, setOf(0, 2)))

        val stale = NetworkMonitorStore.formatStalenessHindi("मौसम", savedAtMs = 0L, nowMs = 3 * 3_600_000L)
        assertTrue(stale.contains("3 घंटे पुरानी"))

        val diag = NetworkMonitorStore.diagnoseRecurringIssueHindi(listOf("packet loss spike"))
        assertTrue(diag.contains("पैकेट"))
    }

    @Test
    fun paymentAndDeleteLabelDetectionGuardsSensitiveButtons() {
        assertTrue(NetworkMonitorStore.isPaymentOrDeleteText("Pay Now"))
        assertTrue(NetworkMonitorStore.isPaymentOrDeleteText("भुगतान करें"))
        assertTrue(NetworkMonitorStore.isPaymentOrDeleteText("हटाएँ"))
        assertFalse(NetworkMonitorStore.isPaymentOrDeleteText("आगे बढ़ें"))
    }

    @Test
    fun promptBuilderRetainsAllTenRuleSectionsAndNetworkTouchTools() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI
        )
        val requiredMarkers = listOf(
            "0.1s latency",
            "Extra behavior addendum",
            "Third-layer always-on",
            "Personal Message Assistant rules",
            "Outer-Screen Look Studio rules",
            "App Color & Theme Studio rules",
            "Phone App Manager Assistant rules",
            "Call Features & Answer-For-Me rules",
            "Universal App Control rules",
            "Network & Touch Control rules",
            "get_network_health",
            "manage_network_memory",
            "control_screen_touch",
            "manage_fast_shortcuts",
            "open_phone_tool_screen"
        )
        requiredMarkers.forEach { marker ->
            assertTrue("Missing prompt marker: $marker", prompt.contains(marker))
        }
    }
}
