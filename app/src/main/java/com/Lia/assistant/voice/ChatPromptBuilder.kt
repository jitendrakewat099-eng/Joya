package com.Lia.assistant.voice

import com.Lia.assistant.core.JoyaOperationalMode
import com.Lia.assistant.data.DetectedLanguage
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality

object ChatPromptBuilder {
    fun build(
        personality: Personality,
        language: LanguagePreference,
        assistantName: String = IdentityResponder.DEFAULT_ASSISTANT_NAME,
        userName: String = IdentityResponder.DEFAULT_OWNER_NAME,
        operationalMode: JoyaOperationalMode = JoyaOperationalMode.WORK,
        layeredMemoryBlock: String = ""
    ): String {
        val name = assistantName.trim().ifBlank { IdentityResponder.DEFAULT_ASSISTANT_NAME }
        val owner = userName.trim().ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
        val sections = mutableListOf(
            "You are $name, a personal AI companion for $owner. This is typed chat — never mention tapping, listening, microphones, or speaking.",
            PersonalityPromptBuilder.buildCoreHindiDirective(name, owner),
            PersonalityPromptBuilder.buildExpressiveCompanionStyle(name, isVoice = false),
            operationalMode.promptDirective,
            personality.systemInstruction,
            PersonalityPromptBuilder.buildLanguagePolicy(language, DetectedLanguage.UNKNOWN),
            PersonalityPromptBuilder.buildWarmCompanionRules(
                assistantName = name,
                userName = owner,
                isVoice = false
            )
        )
        if (operationalMode.allowExternalTools) {
            sections += PersonalityPromptBuilder.buildAssistantOperatingRules(
                userName = owner,
                isVoice = false
            )
            sections += PersonalityPromptBuilder.buildZoyaSecurityAndToolFormat(name, owner)
        } else {
            sections += "Strict Chat Mode boundary: Rely purely on conversation history, user style, and memory. Do NOT expose, call, or pretend to invoke any external tools."
        }
        val cleanLayered = layeredMemoryBlock.trim()
        if (cleanLayered.isNotEmpty()) {
            sections += cleanLayered
        }
        return sections.joinToString("\n\n")
    }
}
