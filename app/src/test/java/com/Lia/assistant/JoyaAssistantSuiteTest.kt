package com.Lia.assistant

import com.Lia.assistant.core.FrequentCaller
import com.Lia.assistant.core.FrequentCallersStore
import com.Lia.assistant.core.HindiTimeParser
import com.Lia.assistant.core.InstagramSelectors
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.JoyaAlarmScheduler
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.AutoReplyGuard
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class JoyaAssistantSuiteTest {

    @Test
    fun istTimeHelperFormatsDeviceClockInIst() {
        val sampleUtc = ZonedDateTime.of(2026, 12, 24, 1, 30, 0, 0, ZoneId.of("UTC"))
        val json = IstTimeHelper.currentIstJson(sampleUtc)
        // 01:30 UTC == 07:00 IST
        assertEquals("07:00", json.getString("time_24h"))
        assertEquals("device_clock", json.getString("source"))
        assertTrue(json.getString("spoken_hindi").contains("सुबह के 7 बजे"))
    }

    @Test
    fun hindiTimeParserHandlesExplicitAndFlagsAmbiguousTimes() {
        val morningSix = HindiTimeParser.parseVoiceTime("मुझे सुबह छह बजे उठा देना")
        assertTrue(morningSix.isValid)
        assertEquals(6, morningSix.hour24)
        assertEquals(0, morningSix.minute)

        val sadheSaat = HindiTimeParser.parseVoiceTime("सुबह साढ़े सात बजे")
        assertTrue(sadheSaat.isValid)
        assertEquals(7, sadheSaat.hour24)
        assertEquals(30, sadheSaat.minute)

        val nightNine = HindiTimeParser.parseVoiceTime("रात 9:15 बजे")
        assertTrue(nightNine.isValid)
        assertEquals(21, nightNine.hour24)
        assertEquals(15, nightNine.minute)

        val ambiguous = HindiTimeParser.parseVoiceTime("6 बजे उठा देना")
        assertFalse(ambiguous.isValid)
        assertTrue(ambiguous.isAmbiguous)
        assertTrue(ambiguous.clarificationQuestionHindi.contains("सुबह"))
    }

    @Test
    fun alarmSchedulerPicksNextDayIfTimeAlreadyPassed() {
        val nowIst = ZonedDateTime.of(2026, 12, 24, 10, 0, 0, 0, IstTimeHelper.IST_ZONE)
        val sameDayMs = JoyaAlarmScheduler.nextTriggerMillis(11, 30, nowIst)
        val nextDayMs = JoyaAlarmScheduler.nextTriggerMillis(7, 0, nowIst)

        assertEquals(
            nowIst.withHour(11).withMinute(30).toInstant().toEpochMilli(),
            sameDayMs
        )
        assertEquals(
            nowIst.plusDays(1).withHour(7).withMinute(0).toInstant().toEpochMilli(),
            nextDayMs
        )
    }

    @Test
    fun autoReplyGuardRepliesOncePerIncomingMessage() {
        AutoReplyGuard.clear()
        assertTrue(AutoReplyGuard.tryAcquire("Rahul", "Kahan ho?", nowMs = 1_000L))
        assertFalse(AutoReplyGuard.tryAcquire("rahul", "kahan   ho?", nowMs = 5_000L))
        assertTrue(AutoReplyGuard.tryAcquire("Rahul", "Urgent call", nowMs = 6_000L))
        assertTrue(AutoReplyGuard.tryAcquire("Aman", "Kahan ho?", nowMs = 7_000L))
        assertFalse(AutoReplyGuard.DEFAULT_FIXED_REPLY.contains("₹"))
    }

    @Test
    fun frequentCallersPromotesOnlyRepeatCallers() {
        val entries = listOf(
            FrequentCaller("Once", "111", 1, 100L),
            FrequentCaller("Mummy", "222", 5, 200L),
            FrequentCaller("Rahul", "333", 2, 150L)
        )
        val favorites = FrequentCallersStore.filterFavorites(entries)
        assertEquals(listOf("Mummy", "Rahul"), favorites.map { it.name })
    }

    @Test
    fun instagramSelectorsRecognizeLikedLabelsAndPromptHasStrictRules() {
        assertTrue(InstagramSelectors.isLikedLabel("Liked"))
        assertTrue(InstagramSelectors.isLikedLabel("Unlike"))
        assertFalse(InstagramSelectors.isLikedLabel("Like"))

        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("get_current_time()"))
        assertTrue(prompt.contains("set_voice_alarm"))
        assertTrue(prompt.contains("NEVER add extra words, emojis"))
        assertTrue(prompt.contains("instagram_action"))
        assertTrue(prompt.contains("share_location"))
    }

    @Test
    fun blockedCallersAutoBlocksOnlyRepeatUnsavedNumbers() {
        com.Lia.assistant.core.BlockedCallersStore.clearRingHistoryForTests()
        val spam = "+919999988888"
        assertFalse(com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(spam, isSavedContact = false, isFavorite = false, nowMs = 1_000L))
        assertFalse(com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(spam, isSavedContact = false, isFavorite = false, nowMs = 2_000L))
        assertTrue(com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(spam, isSavedContact = false, isFavorite = false, nowMs = 3_000L))

        val saved = "+919888877777"
        assertFalse(com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(saved, isSavedContact = true, isFavorite = false, nowMs = 1_000L))
        assertFalse(com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(saved, isSavedContact = true, isFavorite = false, nowMs = 2_000L))
        assertFalse(com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(saved, isSavedContact = true, isFavorite = false, nowMs = 3_000L))
    }

    @Test
    fun offlineCommandRouterClassifiesLocalAndOnlineIntents() {
        assertEquals(com.Lia.assistant.core.OfflineIntent.TIME_IST, com.Lia.assistant.core.OfflineCommandRouter.classify("अभी कितना बजा है"))
        assertEquals(com.Lia.assistant.core.OfflineIntent.BATTERY, com.Lia.assistant.core.OfflineCommandRouter.classify("बैटरी कितना है"))
        assertEquals(com.Lia.assistant.core.OfflineIntent.STORAGE, com.Lia.assistant.core.OfflineCommandRouter.classify("स्टोरेज कितना खाली है"))
        assertEquals(com.Lia.assistant.core.OfflineIntent.TORCH_ON, com.Lia.assistant.core.OfflineCommandRouter.classify("टॉर्च चालू करो"))
        assertEquals(com.Lia.assistant.core.OfflineIntent.TORCH_OFF, com.Lia.assistant.core.OfflineCommandRouter.classify("flashlight off"))
        assertEquals(com.Lia.assistant.core.OfflineIntent.REQUIRES_INTERNET, com.Lia.assistant.core.OfflineCommandRouter.classify("व्हाट्सएप खोलो"))
    }
}
