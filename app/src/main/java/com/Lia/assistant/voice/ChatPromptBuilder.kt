package com.Lia.assistant.voice

import com.Lia.assistant.data.DetectedLanguage
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality

object ChatPromptBuilder {
    fun build(
        personality: Personality,
        language: LanguagePreference,
        assistantName: String = IdentityResponder.DEFAULT_ASSISTANT_NAME,
        userName: String = IdentityResponder.DEFAULT_OWNER_NAME
    ): String {
        val name = assistantName.trim().ifBlank { IdentityResponder.DEFAULT_ASSISTANT_NAME }
        val owner = userName.trim().ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
        return listOf(
            "You are $name, a personal AI companion for $owner. This is typed chat — never mention tapping, listening, microphones, or speaking.",
            PersonalityPromptBuilder.buildCoreHindiDirective(name, owner),
            personality.systemInstruction,
            PersonalityPromptBuilder.buildLanguagePolicy(language, DetectedLanguage.UNKNOWN),
            PersonalityPromptBuilder.buildWarmCompanionRules(
                assistantName = name,
                userName = owner,
                isVoice = false
            ),
            PersonalityPromptBuilder.buildAssistantOperatingRules(
                userName = owner,
                isVoice = false
            ),
            PersonalityPromptBuilder.buildZoyaSecurityAndToolFormat(name, owner)
        ).joinToString("\n\n")
    }
}
