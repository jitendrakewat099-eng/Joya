package com.Lia.assistant

import com.Lia.assistant.core.ConnectionLogStore
import com.Lia.assistant.core.DisconnectEvent
import com.Lia.assistant.core.ResponseLengthPref
import com.Lia.assistant.core.UserDoNotRulesStore
import com.Lia.assistant.core.VoiceControlIntent
import com.Lia.assistant.core.VoiceControlIntentParser
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyaThirdSpecTest {

    @Test
    fun connectionLogBoundsAndCountsPerDate() {
        var list = emptyList<DisconnectEvent>()
        repeat(50) { i ->
            list = ConnectionLogStore.appendEvent(
                list,
                DisconnectEvent(
                    timestampMs = i.toLong(),
                    dateKeyIst = if (i < 45) "2026-12-25" else "2026-12-24",
                    networkType = "Wi-Fi",
                    recoveryMs = 2_000L,
                    reason = "reconnect"
                )
            )
        }
        assertEquals(ConnectionLogStore.MAX_EVENTS, list.size)
        assertEquals(35, ConnectionLogStore.countForDate(list, "2026-12-25"))
        assertEquals(5, ConnectionLogStore.countForDate(list, "2026-12-24"))
    }

    @Test
    fun connectionReportGivesZeroWifiAndMobileSuggestions() {
        val emptyReport = ConnectionLogStore.buildTodayReportHindi(emptyList(), "2026-12-25")
        assertTrue(emptyReport.contains("नहीं कटा"))

        val wifiEvents = listOf(
            DisconnectEvent(1L, "2026-12-25", "Wi-Fi", 2_000L, "reconnect"),
            DisconnectEvent(2L, "2026-12-25", "Wi-Fi", 3_000L, "reconnect"),
            DisconnectEvent(3L, "2026-12-25", "Mobile Data", 1_500L, "reconnect")
        )
        val wifiReport = ConnectionLogStore.buildTodayReportHindi(wifiEvents, "2026-12-25")
        assertTrue(wifiReport.contains("3 बार कटा"))
        assertTrue(wifiReport.contains("वाई-फ़ाई"))

        val mobileEvents = listOf(
            DisconnectEvent(1L, "2026-12-25", "Mobile Data", 4_000L, "reconnect")
        )
        val mobileReport = ConnectionLogStore.buildTodayReportHindi(mobileEvents, "2026-12-25")
        assertTrue(mobileReport.contains("1 बार कटा"))
        assertTrue(mobileReport.contains("मोबाइल सिग्नल"))
    }

    @Test
    fun userDoNotRulesAddDedupeRemoveAndFormatPrompt() {
        assertNull(UserDoNotRulesStore.buildPromptBlock(emptyList()))

        var rules = UserDoNotRulesStore.addRule(emptyList(), "बिना पूछे मैसेज मत भेजो")
        rules = UserDoNotRulesStore.addRule(rules, "बिना पूछे मैसेज मत भेजो") // duplicate
        rules = UserDoNotRulesStore.addRule(rules, "ab") // too short
        assertEquals(1, rules.size)

        val block = UserDoNotRulesStore.buildPromptBlock(rules)!!
        assertTrue(block.contains("बिना पूछे मैसेज मत भेजो"))

        rules = UserDoNotRulesStore.removeRule(rules, "बिना पूछे मैसेज मत भेजो")
        assertTrue(rules.isEmpty())
    }

    @Test
    fun thirdPromptIntentsRecognizedProperly() {
        assertEquals(
            VoiceControlIntent.HOW_MANY_DROPS_TODAY,
            VoiceControlIntentParser.parse("आज कितनी बार कटा?")
        )
        assertEquals(
            VoiceControlIntent.HOW_MANY_DROPS_TODAY,
            VoiceControlIntentParser.parse("kitni baar kata")
        )
        assertTrue(VoiceControlIntentParser.isShortAffirmation("हाँ"))
        assertTrue(VoiceControlIntentParser.isShortAffirmation("ठीक है!"))
        assertTrue(VoiceControlIntentParser.isShortAffirmation("hmm"))
        assertFalse(VoiceControlIntentParser.isShortAffirmation("कॉल लगाओ"))

        assertTrue(VoiceControlIntentParser.isDoNotRule("ऐसा मत करो"))
        assertTrue(VoiceControlIntentParser.isDoNotRule("दोबारा कॉल मत करना"))
        assertFalse(VoiceControlIntentParser.isDoNotRule("गाना चला दो"))

        assertTrue(VoiceControlIntentParser.isSleepIntent("मैं सोने जा रहा हूँ"))
        assertTrue(VoiceControlIntentParser.isSleepIntent("गुड नाइट जोया"))
        assertFalse(VoiceControlIntentParser.isSleepIntent("समय क्या हुआ"))
    }

    @Test
    fun promptRetainsPriorGuaranteesAndIncludesThirdLayerTools() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra",
            responseLength = ResponseLengthPref.NORMAL
        )
        assertTrue(prompt.contains("0.1s latency"))
        assertTrue(prompt.contains("Extra behavior addendum"))
        assertTrue(prompt.contains("Third-layer always-on"))
        assertTrue(prompt.contains("get_connection_report"))
        assertTrue(prompt.contains("save_user_rule"))
        assertTrue(prompt.contains("list_user_rules"))
    }
}
