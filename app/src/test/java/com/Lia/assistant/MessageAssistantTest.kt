package com.Lia.assistant

import com.Lia.assistant.core.AssistantReplyAction
import com.Lia.assistant.core.AssistantReplyTone
import com.Lia.assistant.core.MessageAssistantConfig
import com.Lia.assistant.core.MessageAssistantStore
import com.Lia.assistant.core.MessageReportEntry
import com.Lia.assistant.core.ResponseLengthPref
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.AppCategory
import com.Lia.assistant.voice.IncomingMessageClassifier
import com.Lia.assistant.voice.MessageRiskLevel
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MessageAssistantTest {

    @Before
    fun reset() {
        MessageAssistantStore.resetSessionsForOwnerReturn()
    }

    @Test
    fun classifiesAllRequestedAppCategoriesSafely() {
        assertEquals("WhatsApp Business", IncomingMessageClassifier.appLabelForPackage("com.whatsapp.w4b"))
        assertEquals("YouTube", IncomingMessageClassifier.appLabelForPackage("com.google.android.youtube"))
        assertEquals("Facebook", IncomingMessageClassifier.appLabelForPackage("com.facebook.katana"))
        assertEquals("Gmail", IncomingMessageClassifier.appLabelForPackage("com.google.android.gm"))
        assertEquals("Zomato", IncomingMessageClassifier.appLabelForPackage("com.application.zomato"))
        assertEquals("IRCTC", IncomingMessageClassifier.appLabelForPackage("cris.org.in.prs.ima"))
        assertEquals("PhonePe", IncomingMessageClassifier.appLabelForPackage("com.phonepe.app"))
        assertEquals("DigiLocker", IncomingMessageClassifier.appLabelForPackage("com.digilocker.android"))

        assertFalse(IncomingMessageClassifier.categoryForPackage("com.phonepe.app").allowAutoReplyByPolicy)
        assertFalse(IncomingMessageClassifier.categoryForPackage("com.digilocker.android").allowAutoReplyByPolicy)
        assertFalse(IncomingMessageClassifier.categoryForPackage("com.google.android.gm").allowAutoReplyByPolicy)
        assertTrue(IncomingMessageClassifier.categoryForPackage("com.whatsapp").allowAutoReplyByPolicy)
    }

    @Test
    fun detectsRisksForMoneyOtpLinksScamsThreatsAndUrgency() {
        assertEquals(
            MessageRiskLevel.SENSITIVE_MONEY_OTP,
            IncomingMessageClassifier.classifyRisk("भाई 5000 रुपये ट्रांसफर कर दो")
        )
        assertEquals(
            MessageRiskLevel.SENSITIVE_MONEY_OTP,
            IncomingMessageClassifier.classifyRisk("Your OTP is 445511")
        )
        assertEquals(
            MessageRiskLevel.SCAM_OR_SPAM,
            IncomingMessageClassifier.classifyRisk("आपने लॉटरी इनाम जीता है, क्लिक करें")
        )
        assertEquals(
            MessageRiskLevel.LINK_WARNING,
            IncomingMessageClassifier.classifyRisk("See this https://bit.ly/free123")
        )
        assertEquals(
            MessageRiskLevel.THREAT_OR_ABUSE,
            IncomingMessageClassifier.classifyRisk("मैं धमकी दे रहा हूँ")
        )
        assertEquals(
            MessageRiskLevel.URGENT,
            IncomingMessageClassifier.classifyRisk("तुरंत अस्पताल आ जाओ")
        )
    }

    @Test
    fun disclosesAssistantOnceAnswersHumanQuestionHonestlyAndWrapsUpAfterWindow() {
        val cfg = MessageAssistantConfig(
            allowedApps = setOf("WhatsApp"),
            sessionMinutes = 5,
            tone = AssistantReplyTone.FORMAL,
            allowStrangers = false
        )
        val t0 = 1_000_000L

        val first = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "Rahul",
            incomingText = "नमस्ते भाई कैसे हो",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = t0
        )
        assertEquals(AssistantReplyAction.SEND, first.action)
        assertTrue(first.replyText.contains("असिस्टेंट"))

        val second = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "Rahul",
            incomingText = "शाम को बात होगी?",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = t0 + 60_000L
        )
        assertEquals(AssistantReplyAction.SEND, second.action)
        assertFalse(second.replyText.contains("मैं जितेंद्र जी का असिस्टेंट हूँ"))

        val humanAsk = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "Rahul",
            incomingText = "क्या आप इंसान हो?",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = t0 + 120_000L
        )
        assertEquals(AssistantReplyAction.SEND, humanAsk.action)
        assertTrue(humanAsk.replyText.contains("इंसान नहीं"))

        val wrapUp = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "Rahul",
            incomingText = "अच्छा और बताओ",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = t0 + 6 * 60_000L
        )
        assertEquals(AssistantReplyAction.WRAP_UP, wrapUp.action)
        assertTrue(wrapUp.replyText.contains("धन्यवाद"))

        val afterWrap = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "Rahul",
            incomingText = "एक और बात",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = t0 + 7 * 60_000L
        )
        assertEquals(AssistantReplyAction.SKIP_SILENT, afterWrap.action)
    }

    @Test
    fun blocksStrangersBankingAndOtpWithoutAutoReply() {
        val cfg = MessageAssistantConfig(allowedApps = setOf("WhatsApp", "PhonePe"), allowStrangers = false)

        val stranger = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "+919876543210",
            incomingText = "Hello sir",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = 5_000_000L
        )
        assertEquals(AssistantReplyAction.SKIP_AND_ALERT, stranger.action)
        assertTrue(stranger.alertOwnerNow)

        val bank = MessageAssistantStore.evaluateAndCompose(
            appLabel = "PhonePe",
            category = AppCategory.FINANCE_SENSITIVE,
            sender = "PhonePe",
            incomingText = "Debited Rs 500",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = 5_010_000L
        )
        assertEquals(AssistantReplyAction.SKIP_AND_ALERT, bank.action)
        assertEquals(MessageRiskLevel.SENSITIVE_MONEY_OTP, bank.riskLevel)
    }

    @Test
    fun buildsFiveLineSummarySortsUrgencyFirstAndSearches() {
        val normal = MessageReportEntry(
            id = "1",
            appLabel = "WhatsApp",
            sender = "Amit",
            incomingText = "चाय पीने चलें?",
            assistantReply = "नोट कर लिया",
            riskLevel = MessageRiskLevel.NORMAL,
            nextStepHindi = "लौटकर देख लें",
            timestampMs = 100L,
            dateKeyIst = "2026-12-25",
            isReplied = true
        )
        val urgent = MessageReportEntry(
            id = "2",
            appLabel = "SMS",
            sender = "Bank",
            incomingText = "OTP 992211",
            assistantReply = "",
            riskLevel = MessageRiskLevel.SENSITIVE_MONEY_OTP,
            nextStepHindi = "खुद जाँचें",
            timestampMs = 90L,
            dateKeyIst = "2026-12-25",
            isReplied = false
        )
        val sorted = MessageAssistantStore.sortUrgencyFirst(listOf(normal, urgent))
        assertEquals("Bank", sorted.first().sender)

        val lines = MessageAssistantStore.buildCompactSummaryHindi(urgent).lines()
        assertEquals(5, lines.size)
        assertTrue(lines[0].contains("Bank"))
        assertTrue(lines[1].contains("SMS"))

        val searchRes = MessageAssistantStore.searchReports(sorted, "amit")
        assertEquals(1, searchRes.size)
        assertEquals("Amit", searchRes.first().sender)

        val daily = MessageAssistantStore.buildDailySummaryHindi(sorted, "2026-12-25")
        assertTrue(daily.contains("2 संदेश"))
        assertTrue(daily.contains("1 को जवाब"))
    }

    @Test
    fun promptIncludesMessageAssistantRulesAndPreservesPriorGuarantees() {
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
        assertTrue(prompt.contains("Personal Message Assistant rules"))
        assertTrue(prompt.contains("get_message_reports"))
        assertTrue(prompt.contains("set_assistant_away_mode"))
    }
}
