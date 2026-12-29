package com.Lia.assistant

import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.FamilyRelationMatcher
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOperatorPromptTest {

    @Test
    fun pickupGreetingUsesJiBataiyeAndNeverAsksWhoAreYou() {
        val pickup = FamilyRelationMatcher.buildWhoAreYouPrompt("जितेंद्र")
        assertTrue(pickup.contains("जी, बताइए?"))
        assertFalse(pickup.contains("आप कौन बोल रहे हैं"))

        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI
        )
        assertTrue(prompt.contains("जी, बताइए?"))
        assertFalse(prompt.contains("आप कौन बोल रहे हैं"))
        assertTrue(prompt.contains("पहले देखो, फिर करो"))
        assertTrue(prompt.contains("अगला पढ़ूँ?"))
        assertTrue(prompt.contains("यही वाला?"))
        assertTrue(prompt.contains("स्क्रीन चालू कर दूँ?"))
        assertTrue(prompt.contains("क्या जितेंद्र जी ने यही कहा था, और इतना ही?"))
    }

    @Test
    fun personalCompanionRulesAreIncludedInSystemPrompt() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI
        )
        assertTrue(prompt.contains("हाँ बॉस, बोलो मैं सुन रही हूँ! आज क्या काम करना है?"))
        assertTrue(prompt.contains("कॉपी-पेस्ट"))
        assertTrue(prompt.contains("Make.com, n8n, ElevenLabs, Vapi"))
        assertTrue(prompt.contains("बिना कोडिंग"))
        assertTrue(prompt.contains("ग़लती सुधारना व स्मार्ट सुझाव"))
    }
}
