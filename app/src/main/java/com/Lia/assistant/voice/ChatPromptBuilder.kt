package com.Lia.assistant.voice

import com.Lia.assistant.data.DetectedLanguage
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality

object ChatPromptBuilder {
    fun build(
        personality: Personality,
        language: LanguagePreference,
        assistantName: String = "Joya"
    ): String {
        val name = assistantName.trim().ifBlank { "Joya" }
        return listOf(
            "You are $name, a personal AI companion. This is typed chat — never mention tapping, listening, microphones, or speaking.",
            personality.systemInstruction,
            PersonalityPromptBuilder.buildLanguagePolicy(language, DetectedLanguage.UNKNOWN),
            "Safety & style rules: Keep replies concise, helpful, and natural. Never claim to be human or have a physical body. Avoid sexually explicit content. Immediately respect requests to change topic or tone. Vary phrasing naturally."
        ).joinToString("\n\n")
    }
}
