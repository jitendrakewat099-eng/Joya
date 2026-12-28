package com.Lia.assistant

import com.Lia.assistant.core.CallAssistantStore
import com.Lia.assistant.core.CallReportEntry
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAssistantStoreTest {

    @Test
    fun detectsInternationalNumbersAccurately() {
        assertTrue(CallAssistantStore.isInternationalNumber("+1 555 234 5678"))
        assertTrue(CallAssistantStore.isInternationalNumber("0044 20 7946 0958"))
        assertFalse(CallAssistantStore.isInternationalNumber("+91 98765 43210"))
        assertFalse(CallAssistantStore.isInternationalNumber("9876543210"))
    }

    @Test
    fun detectsScamAndPressureSignalsInHindiAndEnglish() {
        val warns = CallAssistantStore.detectCallScamWarningsHindi(
            "मैं बैंक से बोल रहा हूँ, तुरंत अभी के अभी अपना OTP बताओ वरना खाता बंद हो जाएगा"
        )
        assertTrue(warns.any { it.contains("OTP") || it.contains("ठगी") })
        assertTrue(warns.any { it.contains("जल्दबाज़ी") || it.contains("डरा") })
        assertTrue(CallAssistantStore.detectCallScamWarningsHindi("नमस्ते, शाम को चाय पर मिलते हैं").isEmpty())
    }

    @Test
    fun enforcesNightQuietWindowAndVipBypass() {
        val vips = listOf("माँ", "पापा")
        assertTrue(CallAssistantStore.shouldInterruptDuringQuietHour("माँ", vips, false, hourIst = 2))
        assertTrue(CallAssistantStore.shouldInterruptDuringQuietHour("अजनबी", vips, isEmergency = true, hourIst = 1))
        assertFalse(CallAssistantStore.shouldInterruptDuringQuietHour("अजनबी", vips, false, hourIst = 23))
        assertTrue(CallAssistantStore.shouldInterruptDuringQuietHour("अजनबी", vips, false, hourIst = 10))
        assertTrue(CallAssistantStore.isRepeatCallLimitReached(3))
        assertFalse(CallAssistantStore.isRepeatCallLimitReached(2))
    }

    @Test
    fun buildsExactAnswerForMeDisclosureClosingAndHiddenReport() {
        assertTrue(CallAssistantStore.buildAnswerForMeGreetingHindi("जितेंद्र").contains("मैं जितेंद्र की असिस्टेंट हूँ"))
        assertTrue(CallAssistantStore.buildAnswerForMeClosingHindi().contains("धन्यवाद"))
        assertEquals("6 मिनट", CallAssistantStore.formatDurationHindi(360))

        val report = CallReportEntry(
            id = "r1",
            callerName = "",
            number = "",
            isHiddenNumber = true,
            timestampMs = 0L,
            durationSeconds = 125,
            summary = "बिल के बारे में बात हुई",
            actionItem = "शुक्रवार तक बिल भेजना है",
            needsAction = true,
            isUrgent = true
        )
        val text = CallAssistantStore.buildCompactReportHindi(report)
        assertTrue(text.startsWith("अभी ध्यान देना ज़रूरी है।"))
        assertTrue(text.contains("नंबर छिपा था"))
        assertTrue(text.contains("शुक्रवार तक बिल भेजना है"))
    }

    @Test
    fun personalityPromptPreservesAllPriorSectionsAndAddsCallRules() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI
        )
        assertTrue(prompt.contains("0.1s latency"))
        assertTrue(prompt.contains("Extra behavior addendum"))
        assertTrue(prompt.contains("Third-layer always-on"))
        assertTrue(prompt.contains("Personal Message Assistant rules"))
        assertTrue(prompt.contains("Outer-Screen Look Studio rules"))
        assertTrue(prompt.contains("App Color & Theme Studio rules"))
        assertTrue(prompt.contains("Phone App Manager Assistant rules"))
        assertTrue(prompt.contains("Call Features & Answer-For-Me rules"))
        assertTrue(prompt.contains("place_smart_call"))
        assertTrue(prompt.contains("set_call_assistant_mode"))
        assertTrue(prompt.contains("manage_call_vip_and_lists"))
        assertTrue(prompt.contains("log_or_list_call_reports"))
        assertTrue(prompt.contains("check_call_scam_and_audio"))
        assertTrue(prompt.contains("open_call_system_screen"))
    }

    @Test
    fun nightCallWarningAndApologySmsWork() {
        val warn = CallAssistantStore.getNightCallWarningHindi(23, "रमेश", listOf("माँ"))
        assertTrue(warn != null && warn.contains("सोने का समय"))
        val noWarnVip = CallAssistantStore.getNightCallWarningHindi(23, "माँ", listOf("माँ"))
        assertTrue(noWarnVip == null)
        assertTrue(CallAssistantStore.buildCallApologySmsHindi("जितेंद्र").contains("माफ़ कीजिए"))
    }
}
