package com.Lia.assistant.voice

import com.Lia.assistant.data.DetectedLanguage
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality

object PersonalityPromptBuilder {
    fun build(
        personality: Personality,
        language: LanguagePreference,
        detectedLanguage: DetectedLanguage = DetectedLanguage.UNKNOWN,
        recap: String? = null,
        assistantName: String = "Joya"
    ): String {
        val name = assistantName.trim().ifBlank { "Joya" }
        val sections = mutableListOf<String>()

        sections += "You are $name, a persistent personal voice assistant living on the user's phone. Keep replies short and conversational, like spoken conversation."
        sections += LiaCapabilityPrompts.toolInstruction(name)
        sections += personality.systemInstruction
        sections += buildLanguagePolicy(language, detectedLanguage)
        sections += "Safety & style rules: Never claim to be human or have a physical body. Avoid sexually explicit content. Immediately stop or switch topic/tone when asked. Vary your phrasing naturally."

        val cleanRecap = recap?.trim()
        if (!cleanRecap.isNullOrEmpty()) {
            sections += "This is a continuing conversation — do not greet again. Recap:\n$cleanRecap"
        }

        return sections.joinToString("\n\n")
    }

    internal fun buildLanguagePolicy(
        language: LanguagePreference,
        detectedLanguage: DetectedLanguage
    ): String = when (language) {
        LanguagePreference.AUTO -> {
            val hint = when (detectedLanguage) {
                DetectedLanguage.HINDI -> " Latest turn detected as Hindi (Devanagari)."
                DetectedLanguage.HINGLISH -> " Latest turn detected as Hinglish."
                DetectedLanguage.ENGLISH -> " Latest turn detected as English."
                DetectedLanguage.UNKNOWN -> ""
            }
            "Language policy: Automatically match the user turn by turn (Hindi, Hinglish, or English). Never translate what the user said back to them.$hint"
        }
        LanguagePreference.HINDI ->
            "Language policy: Always reply in natural, conversational Hindi (Devanagari script when possible)."
        LanguagePreference.HINGLISH ->
            "Language policy: Always reply in natural Hinglish (everyday Hindi mixed with English in Roman script)."
        LanguagePreference.ENGLISH ->
            "Language policy: Always reply in clear, natural English."
    }
}
