package com.Lia.assistant

import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.JoyaMood
import com.Lia.assistant.voice.JoyaMoodController
import com.Lia.assistant.voice.PersonalityPromptBuilder
import com.Lia.assistant.voice.SingleSendGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyaFeaturesTest {

    @Test
    fun singleSendGuardAllowsFirstAndBlocksDuplicateInsideCooldown() {
        val guard = SingleSendGuard(cooldownMs = 60_000L, maxEntries = 10)
        assertTrue(guard.tryAcquireSend("whatsapp", "Rahul", "Hello bhai", nowMs = 1_000L))
        assertFalse(guard.tryAcquireSend("WhatsApp", "  rahul ", "hello   bhai", nowMs = 30_000L))
        assertTrue(guard.tryAcquireSend("whatsapp", "Aman", "Hello bhai", nowMs = 31_000L))
        assertTrue(guard.tryAcquireSend("whatsapp", "Rahul", "Dusra message", nowMs = 32_000L))
        assertTrue(guard.tryAcquireSend("sms", "Rahul", "Hello bhai", nowMs = 33_000L))
    }

    @Test
    fun singleSendGuardAllowsAfterCooldownAndRelease() {
        val guard = SingleSendGuard(cooldownMs = 10_000L, maxEntries = 10)
        assertTrue(guard.tryAcquireSend("whatsapp", "Rahul", "Hi", nowMs = 1_000L))
        assertFalse(guard.tryAcquireSend("whatsapp", "Rahul", "Hi", nowMs = 9_999L))
        assertTrue(guard.tryAcquireSend("whatsapp", "Rahul", "Hi", nowMs = 11_000L))

        guard.releaseSend("whatsapp", "Rahul", "Hi")
        assertTrue(guard.tryAcquireSend("whatsapp", "Rahul", "Hi", nowMs = 11_500L))
    }

    @Test
    fun singleSendGuardBoundsMaxEntries() {
        val guard = SingleSendGuard(cooldownMs = 60_000L, maxEntries = 5)
        for (i in 1..12) {
            assertTrue(guard.tryAcquireSend("whatsapp", "User$i", "Msg $i", nowMs = 1_000L + i))
        }
        assertTrue(guard.trackedSize() <= 5)
    }

    @Test
    fun joyaMoodTransitionsCutePoutAndSoftSmile() {
        val pout = JoyaMoodController.detectMoodTransition(JoyaMood.HAPPY, "Ja baat mat karo mujhse")
        assertEquals(JoyaMood.PLAYFUL_POUT, pout)

        val softened = JoyaMoodController.detectMoodTransition(pout, "Sorry na, maan jao please")
        assertEquals(JoyaMood.SOFT_SMILE, softened)

        val backToHappy = JoyaMoodController.detectMoodTransition(softened, "Aaj ka weather kaisa hai?")
        assertEquals(JoyaMood.HAPPY, backToHappy)
    }

    @Test
    fun promptBuilderIncludesHonestUnlockSingleSendAndCallRules() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.GF_MODE,
            language = LanguagePreference.HINGLISH,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("already_sent_once"))
        assertTrue(prompt.contains("lock_screen"))
        assertTrue(prompt.contains("utha lo"))
        assertTrue(prompt.contains("kat de"))
        assertTrue(prompt.contains("custom voiceprint or a static photo"))
        val directive = JoyaMoodController.promptDirective(JoyaMood.PLAYFUL_POUT, "Joya", "Jitendra")
        assertTrue(directive.contains("never claim to be human"))
    }
}
