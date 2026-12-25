package com.Lia.assistant

import com.Lia.assistant.core.CustomCommand
import com.Lia.assistant.core.CustomCommandStore
import com.Lia.assistant.core.HealthHistoryEntry
import com.Lia.assistant.core.JoyaHealthCheck
import com.Lia.assistant.core.NetworkQuality
import com.Lia.assistant.core.ResponseFeedbackEntry
import com.Lia.assistant.core.ResponseFeedbackStore
import com.Lia.assistant.core.ResponseLengthPref
import com.Lia.assistant.core.VoiceControlIntent
import com.Lia.assistant.core.VoiceControlIntentParser
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyaReliabilityTest {

    @Test
    fun voiceControlIntentParserRecognizesStopRepeatForgetAndEmergency() {
        assertEquals(
            VoiceControlIntent.STOP_LISTENING,
            VoiceControlIntentParser.parse("सुनना बंद करो")
        )
        assertEquals(
            VoiceControlIntent.STOP_LISTENING,
            VoiceControlIntentParser.parse("sunna band karo please")
        )
        assertEquals(
            VoiceControlIntent.STOP_SPEAKING,
            VoiceControlIntentParser.parse("रुको!")
        )
        assertEquals(
            VoiceControlIntent.STOP_SPEAKING,
            VoiceControlIntentParser.parse("stop")
        )
        assertEquals(
            VoiceControlIntent.NONE,
            VoiceControlIntentParser.parse("please don't stop talking about space")
        )
        assertEquals(
            VoiceControlIntent.REPEAT_LAST_REPLY,
            VoiceControlIntentParser.parse("दोबारा बोलो")
        )
        assertEquals(
            VoiceControlIntent.FORGET_REQUEST,
            VoiceControlIntentParser.parse("ये बात भूल जाओ")
        )
        assertEquals(
            VoiceControlIntent.EMERGENCY_TRIGGER,
            VoiceControlIntentParser.parse("जोया आपातकालीन", emergencyKeyword = "आपातकालीन")
        )
        assertFalse(VoiceControlIntentParser.isEmergencyMatch("hello", ""))
        assertFalse(VoiceControlIntentParser.isEmergencyMatch("hello", "hi"))
    }

    @Test
    fun customCommandStoreMatchesAndNormalizes() {
        val list = listOf(
            CustomCommand("घर चलो!", "maps", "Home"),
            CustomCommand("YouTube खोलो", "app", "YouTube")
        )
        val matched = CustomCommandStore.match("जोया घर चलो", list)
        assertNotNull(matched)
        assertEquals("maps", matched?.actionType)
        assertEquals("Home", matched?.target)

        assertNull(CustomCommandStore.match("मौसम बताओ", list))
        assertEquals("url", CustomCommandStore.normalizeActionType("website"))
        assertEquals("call", CustomCommandStore.normalizeActionType("dial"))
    }

    @Test
    fun healthCheckClassifiesNetworkBuildsIssuesAndBoundsHistory() {
        assertEquals(NetworkQuality.OFFLINE, JoyaHealthCheck.classifyNetwork(online = false, signalBars = 4))
        assertEquals(NetworkQuality.WEAK, JoyaHealthCheck.classifyNetwork(online = true, signalBars = 2))
        assertEquals(NetworkQuality.GOOD, JoyaHealthCheck.classifyNetwork(online = true, signalBars = 3))

        val noIssues = JoyaHealthCheck.buildIssues(
            micGranted = true,
            apiKeyPresent = true,
            networkQuality = NetworkQuality.GOOD,
            batteryPercent = 80,
            batteryOptExempt = true
        )
        assertTrue(noIssues.isEmpty())

        val withIssues = JoyaHealthCheck.buildIssues(
            micGranted = false,
            apiKeyPresent = false,
            networkQuality = NetworkQuality.OFFLINE,
            batteryPercent = 10,
            batteryOptExempt = false
        )
        assertEquals(5, withIssues.size)

        var history = emptyList<HealthHistoryEntry>()
        repeat(25) { i ->
            history = JoyaHealthCheck.appendHistory(
                history,
                HealthHistoryEntry(timestampMs = i.toLong(), networkQuality = "GOOD", batteryPercent = 50, issueCount = 0),
                maxEntries = JoyaHealthCheck.MAX_HISTORY
            )
        }
        assertEquals(JoyaHealthCheck.MAX_HISTORY, history.size)
        assertEquals(24L, history.first().timestampMs)
    }

    @Test
    fun responseFeedbackStoreBoundsRingBuffer() {
        var entries = emptyList<ResponseFeedbackEntry>()
        repeat(50) { i ->
            entries = ResponseFeedbackStore.appendBounded(
                entries,
                ResponseFeedbackEntry(timestampMs = i.toLong(), positive = i % 2 == 0, snippet = "reply $i"),
                maxEntries = ResponseFeedbackStore.MAX_ENTRIES
            )
        }
        assertEquals(ResponseFeedbackStore.MAX_ENTRIES, entries.size)
        assertEquals("reply 49", entries.first().snippet)
    }

    @Test
    fun promptBuilderIncludesPersistentVoiceScopeAndHonestLimits() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra",
            responseLength = ResponseLengthPref.SHORT
        )
        assertTrue(prompt.contains("सुनना बंद करो"))
        assertTrue(prompt.contains("दोबारा बोलो"))
        assertTrue(prompt.contains("भूल जाओ"))
        assertTrue(prompt.contains("2-second pause"))
        assertTrue(prompt.contains("ultra-short"))
        assertTrue(prompt.contains("0.1s latency"))
        assertTrue(prompt.contains("run_health_check()"))
        assertTrue(prompt.contains("trigger_emergency_call()"))
        assertTrue(prompt.contains("save_custom_command"))
    }
}
