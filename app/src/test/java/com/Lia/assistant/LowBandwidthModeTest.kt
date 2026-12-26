package com.Lia.assistant

import com.Lia.assistant.voice.NetworkResilience
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LowBandwidthModeTest {

    @Test
    fun autoModeActivatesOnOneOrTwoBarsOnly() {
        assertTrue(NetworkResilience.shouldEnableLowBandwidth("AUTO", 0))
        assertTrue(NetworkResilience.shouldEnableLowBandwidth("AUTO", 1))
        assertTrue(NetworkResilience.shouldEnableLowBandwidth("AUTO", 2))
        assertFalse(NetworkResilience.shouldEnableLowBandwidth("AUTO", 3))
        assertFalse(NetworkResilience.shouldEnableLowBandwidth("AUTO", 4))
    }

    @Test
    fun manualOnAndOffOverrideSignalBars() {
        assertTrue(NetworkResilience.shouldEnableLowBandwidth("ON", 4))
        assertFalse(NetworkResilience.shouldEnableLowBandwidth("OFF", 1))
    }

    @Test
    fun slowNetworkTimeoutsAreMorePatientThanNormal() {
        assertTrue(NetworkResilience.stalledConnectMs(true) > NetworkResilience.stalledConnectMs(false))
        assertTrue(NetworkResilience.thinkingTimeoutMs(true) > NetworkResilience.thinkingTimeoutMs(false))
        assertTrue(NetworkResilience.toolTimeoutMs(true) > NetworkResilience.toolTimeoutMs(false))
        assertTrue(NetworkResilience.maxSendFailures(true) > NetworkResilience.maxSendFailures(false))
        assertEquals(6_000L, NetworkResilience.stalledConnectMs(false))
        assertEquals(14_000L, NetworkResilience.stalledConnectMs(true))
    }
}
