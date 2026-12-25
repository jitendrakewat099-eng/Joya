package com.Lia.assistant

import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreCompactPromptTest {

    @Test
    fun coreCompactPromptIsPlacedAtVeryTopOfSystemInstruction() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI
        )
        assertTrue("Expected CORE RULES at very start of prompt", prompt.startsWith("CORE RULES ("))

        val topSlice = prompt.take(1600)
        listOf(
            "हे जोया",
            "सुनना बंद करो",
            "3 सेकंड",
            "2 सेकंड",
            "रुको",
            "OTP",
            "बिना इंटरनेट",
            "112"
        ).forEach { token ->
            assertTrue("Missing compact top-rule token: $token", topSlice.contains(token))
        }
    }

    @Test
    fun allElevenPriorSectionsRemainIntactAfterAddingTopCorePrompt() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI
        )
        listOf(
            "0.1s latency",
            "Extra behavior addendum",
            "Third-layer always-on",
            "Personal Message Assistant rules",
            "Outer-Screen Look Studio rules",
            "App Color & Theme Studio rules",
            "Phone App Manager Assistant rules",
            "Call Features & Answer-For-Me rules",
            "Universal App Control rules",
            "Network & Touch Control rules",
            "Life Hub rules"
        ).forEach { marker ->
            assertTrue("Missing section marker: $marker", prompt.contains(marker))
        }
    }
}
