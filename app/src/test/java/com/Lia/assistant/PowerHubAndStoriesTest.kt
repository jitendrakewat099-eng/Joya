package com.Lia.assistant

import com.Lia.assistant.core.JoyaPatternLockStore
import com.Lia.assistant.core.JoyaStoryCategory
import com.Lia.assistant.core.JoyaStoryLibrary
import com.Lia.assistant.core.MessageAssistantConfig
import com.Lia.assistant.core.MessageAssistantStore
import com.Lia.assistant.voice.AppCategory
import com.Lia.assistant.voice.IncomingMessageAlert
import com.Lia.assistant.voice.IncomingMessageEventBus
import com.Lia.assistant.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerHubAndStoriesTest {

    @Test
    fun patternLockHashesSecurelyAndValidatesMinNodesAndVoicePhrase() {
        assertFalse(JoyaPatternLockStore.isValidPattern(listOf(0, 1, 2)))
        assertTrue(JoyaPatternLockStore.isValidPattern(listOf(0, 1, 2, 5)))
        val h1 = JoyaPatternLockStore.sha256Hex("0-1-2-5", "saltA")
        val h2 = JoyaPatternLockStore.sha256Hex("0-1-2-5", "saltB")
        assertNotEquals(h1, h2)
        assertFalse(h1.contains("0-1-2-5"))
        assertTrue(JoyaPatternLockStore.matchesVoicePhrase("जोया लॉक खोलो जान", JoyaPatternLockStore.DEFAULT_VOICE_PHRASE))
        assertTrue(JoyaPatternLockStore.matchesVoicePhrase("please unlock joya", JoyaPatternLockStore.DEFAULT_VOICE_PHRASE))
        assertFalse(JoyaPatternLockStore.matchesVoicePhrase("please unlock joya", "सितारे चमकते हैं"))
        assertTrue(JoyaPatternLockStore.matchesVoicePhrase("जान सितारे चमकते हैं", "सितारे चमकते हैं"))
    }

    @Test
    fun storyLibraryNeverRepeatsWithinCategoryUntilExhausted() {
        val pool = JoyaStoryLibrary.storiesForCategory(JoyaStoryCategory.SAD)
        assertEquals(6, pool.size)
        var used = emptySet<String>()
        val pickedIds = mutableListOf<String>()
        repeat(pool.size) {
            val (story, nextUsed) = JoyaStoryLibrary.selectNextUnseen(pool, used) { 0 }
            pickedIds.add(story.id)
            used = nextUsed
        }
        assertEquals(6, pickedIds.distinct().size)
        // Next pick resets cleanly
        val (freshAgain, resetUsed) = JoyaStoryLibrary.selectNextUnseen(pool, used) { 0 }
        assertTrue(freshAgain.id in pool.map { it.id })
        assertEquals(1, pool.count { it.id in resetUsed })
    }

    @Test
    fun wakeWordMatcherCatchesHindiSttVariantsIncludingHaiJoYaar() {
        assertTrue(WakeWordMatcher.match("है जो यार गाना चलाओ").matched)
        assertTrue(WakeWordMatcher.match("हे जो यार टाइम बताओ").matched)
        assertTrue(WakeWordMatcher.match("है जोया सुनो").matched)
        assertTrue(WakeWordMatcher.match("hey joyar open whatsapp").matched)
    }

    @Test
    fun incomingMessageEventBusSpeaksRequestedFormatAndRedactsOtp() {
        val normal = IncomingMessageAlert(
            appLabel = "WhatsApp",
            sender = "राहुल",
            text = "भाई कहाँ हो?",
            mediaTypeLabel = "text",
            sensitive = false,
            riskLabelHindi = "सामान्य",
            canQuickReply = true,
            timestampMs = 1L
        )
        val spoken = IncomingMessageEventBus.formatSpokenAnnouncement("जितेन", normal)
        assertTrue(spoken.contains("जितेन"))
        assertTrue(spoken.contains("ले सुन लो"))
        assertTrue(spoken.contains("भाई कहाँ हो?"))

        val otp = normal.copy(text = "Your OTP is 123456", sensitive = true, riskLabelHindi = "पैसे/बैंक/OTP")
        val otpSpoken = IncomingMessageEventBus.formatSpokenAnnouncement("जितेन", otp)
        assertFalse(otpSpoken.contains("123456"))
    }

    @Test
    fun messageAssistantUsesFiveMinDefaultAndFeminineNamasteReply() {
        MessageAssistantStore.resetSessionsForOwnerReturn()
        val cfg = MessageAssistantConfig()
        assertEquals(5, cfg.sessionMinutes)
        val first = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "रोहित",
            incomingText = "नमस्ते",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = 1_000L
        )
        assertTrue(first.replyText.contains("की असिस्टेंट हूँ"))
        assertTrue(first.replyText.contains("बता दूँगी"))
        assertFalse(first.replyText.contains("का असिस्टेंट"))

        val second = MessageAssistantStore.evaluateAndCompose(
            appLabel = "WhatsApp",
            category = AppCategory.CHAT,
            sender = "रोहित",
            incomingText = "नमस्ते जी",
            canQuickReply = true,
            awayEnabled = true,
            config = cfg,
            nowMs = 3_000L
        )
        assertTrue(second.replyText.contains("नमस्ते जी!"))
        assertTrue(second.replyText.contains("बता दूँगी"))
    }
}
