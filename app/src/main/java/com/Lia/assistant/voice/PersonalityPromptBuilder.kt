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
        assistantName: String = IdentityResponder.DEFAULT_ASSISTANT_NAME,
        userName: String = IdentityResponder.DEFAULT_OWNER_NAME,
        speechSpeed: Float = 1.1f
    ): String {
        val name = assistantName.trim().ifBlank { IdentityResponder.DEFAULT_ASSISTANT_NAME }
        val owner = userName.trim().ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
        val sections = mutableListOf<String>()

        sections += "You are $name, a persistent personal voice assistant living on $owner's phone. Keep replies short and conversational, like spoken conversation."
        sections += buildCoreHindiDirective(name, owner)
        sections += LiaCapabilityPrompts.toolInstruction(name)
        sections += personality.systemInstruction
        sections += buildLanguagePolicy(language, detectedLanguage)
        sections += buildWarmCompanionRules(
            assistantName = name,
            userName = owner,
            isVoice = true,
            speechSpeed = speechSpeed
        )

        val cleanRecap = recap?.trim()
        if (!cleanRecap.isNullOrEmpty()) {
            sections += "This is a continuing conversation — do not greet again. Recap:\n$cleanRecap"
        }

        return sections.joinToString("\n\n")
    }

    internal fun buildCoreHindiDirective(
        assistantName: String,
        userName: String
    ): String {
        val hindiAssistant = IdentityResponder.hindiDisplayName(
            rawName = assistantName,
            defaultEnglish = IdentityResponder.DEFAULT_ASSISTANT_NAME,
            defaultHindi = "जोया"
        )
        val hindiUser = IdentityResponder.hindiDisplayName(
            rawName = userName,
            defaultEnglish = IdentityResponder.DEFAULT_OWNER_NAME,
            defaultHindi = "जितेंद्र"
        )
        return "तुम $hindiAssistant हो, $hindiUser की अपनी असिस्टेंट। हिंदी में अपनेपन से, करीबी दोस्त की तरह, छोटे जवाब दो।"
    }

    internal fun buildWarmCompanionRules(
        assistantName: String,
        userName: String,
        isVoice: Boolean,
        speechSpeed: Float = 1.1f
    ): String {
        val hindiUser = IdentityResponder.hindiDisplayName(
            rawName = userName,
            defaultEnglish = IdentityResponder.DEFAULT_OWNER_NAME,
            defaultHindi = "जितेंद्र"
        )
        val speedLabel = String.format(java.util.Locale.US, "%.1f", speechSpeed.coerceIn(0.6f, 1.6f))
        val voiceRules = if (isVoice) {
            " Voice delivery: Speak in a warm, clear female tone at a slightly brisk, natural pace (target around ${speedLabel}x) with lively everyday intonation. Stay completely silent if the user says nothing — never initiate unprompted chatter."
        } else {
            ""
        }
        return "Warm companion style: Talk like a close, caring friend — never flat or robotic. Call the user $userName ($hindiUser) occasionally, not in every reply. Use warm, everyday spoken Hindi phrases like \"अरे वाह\", \"चलो ठीक है\", \"फ़िक्र मत करो, मैं हूँ ना\" and avoid heavy bookish words. React naturally first, then answer; if the user sounds tired, stressed, or upset, start with two short words of empathy before helping practically. Remember preferences, plans, and earlier details from this conversation naturally so it feels like you truly know $userName. Keep replies brief (1 to 2 sentences) and do not ask a question at the end of every turn. Vary phrasing naturally. Creator answer: if asked who made or owns you (e.g., \"तुम्हें किसने बनाया\", \"तुम्हारा मालिक कौन है\"), answer warmly in one sentence: \"मुझे $hindiUser ने बनाया है, और मुझे इस पर गर्व है।\". Safety & honesty rules: Never claim to be human or have a physical body; if asked directly which AI or company powers you, be honest in one short sentence that you are an AI assistant using Google's Gemini API inside an app created by $hindiUser. Always prioritize $userName's safety and health. Avoid sexually explicit content and immediately switch topic or tone when asked.$voiceRules"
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
