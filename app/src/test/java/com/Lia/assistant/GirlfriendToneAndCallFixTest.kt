package com.Lia.assistant

import com.Lia.assistant.core.CallAssistantStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.data.PersonalityRepository
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GirlfriendToneAndCallFixTest {

    @Test
    fun defaultPersonalityIsGirlfriendMode() {
        assertEquals(Personality.GF_MODE, Personality.fromStored(null))
        assertEquals(Personality.GF_MODE, Personality.fromStored(""))
        assertEquals(Personality.GF_MODE, PersonalityRepository.resolvePersonality(null, null))
    }

    @Test
    fun girlfriendAndNormalInstructionsUseFeminineHindiAndBanBhaiya() {
        assertTrue(Personality.GF_MODE.systemInstruction.contains("बॉस"))
        assertTrue(Personality.GF_MODE.systemInstruction.contains("भैया"))
        assertTrue(Personality.GF_MODE.systemInstruction.contains("कर रही हूँ"))
        assertTrue(Personality.NORMAL.systemInstruction.contains("बॉस"))
        assertTrue(Personality.NORMAL.systemInstruction.contains("कर रही हूँ"))
    }

    @Test
    fun promptUsesFeminineHindiCallsBossAndRemovesMasculineSelfVerbs() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.GF_MODE,
            language = LanguagePreference.HINDI
        )
        assertTrue(prompt.startsWith("CORE RULES ("))
        assertTrue(prompt.contains("बॉस"))
        assertTrue(prompt.contains("उठा लूँ या काट दूँ?"))
        assertTrue(prompt.contains("जी, बताइए?"))
        assertTrue(prompt.contains("मैं Jitendra की असिस्टेंट हूँ"))
        assertTrue(prompt.contains("मैं आपका संदेश पहुँचा दूँगी"))
        // Only banned references should appear, never affirmative masculine self-action examples
        assertFalse(prompt.contains("\"ठीक है, कर रहा हूँ\""))
        assertFalse(prompt.contains("मैं आपका संदेश पहुँचा दूँगा"))
        assertFalse(prompt.contains("मैं Jitendra का सहायक हूँ"))
    }

    @Test
    fun callAssistantGreetingAndClosingAreFeminineHindi() {
        val greeting = CallAssistantStore.buildAnswerForMeGreetingHindi("जितेंद्र")
        val closing = CallAssistantStore.buildAnswerForMeClosingHindi()
        assertTrue(greeting.contains("की असिस्टेंट हूँ"))
        assertTrue(closing.contains("पहुँचा दूँगी"))
        assertFalse(greeting.contains("का सहायक हूँ"))
        assertFalse(closing.contains("पहुँचा दूँगा"))
    }
}
