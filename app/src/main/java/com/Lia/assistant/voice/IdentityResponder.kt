package com.Lia.assistant.voice

import java.util.Locale

/**
 * Instant, offline identity replies so creator/owner questions never need a network call.
 */
object IdentityResponder {
    const val DEFAULT_OWNER_NAME = "Jitendra"
    const val DEFAULT_ASSISTANT_NAME = "Joya"

    private val creatorPatterns = listOf(
        // Hindi (Devanagari)
        "तुम्हें किसने बनाया",
        "तुमको किसने बनाया",
        "आपको किसने बनाया",
        "तुझे किसने बनाया",
        "किसने बनाया है तुम्हें",
        "किसने बनाया तुम्हें",
        "तुम्हारा मालिक कौन",
        "तुम्हारे मालिक कौन",
        "आपका मालिक कौन",
        "तुम्हारा क्रिएटर कौन",
        "तुम्हारे क्रिएटर कौन",
        "तुम्हारा बनाने वाला",
        "तुम्हें किसने क्रिएट किया",
        "तुम्हें किसने डेवलप किया",
        // Hinglish (Roman)
        "tumhe kisne banaya",
        "tumhen kisne banaya",
        "tumko kisne banaya",
        "aapko kisne banaya",
        "tujhe kisne banaya",
        "kisne banaya hai tumhe",
        "kisne banaya tumhe",
        "tumhara malik kaun",
        "tumhare malik kaun",
        "tumhara maalik kaun",
        "aapka malik kaun",
        "tumhara creator kaun",
        "tumhare creator kaun",
        "tumhara owner kaun",
        "tumhe kisne create kiya",
        "tumhe kisne develop kiya",
        // English
        "who made you",
        "who created you",
        "who built you",
        "who owns you",
        "who is your owner",
        "who is your creator",
        "who is your maker",
        "who is your developer",
        "who developed you"
    )

    private val modelDisclosurePatterns = listOf(
        "कौन सा एआई",
        "कौन सा मॉडल",
        "कौन सी कंपनी",
        "असली कंपनी",
        "तुम कौन सी ai",
        "तुम कौन सा मॉडल",
        "तुम इंसान हो",
        "क्या तुम इंसान हो",
        "क्या तुम असली हो",
        "kaun sa ai",
        "kaun sa model",
        "kaunsi company",
        "which model",
        "what model are you",
        "which ai are you",
        "what ai are you",
        "which company made",
        "are you gemini",
        "are you chatgpt",
        "are you human",
        "are you real"
    )

    private val voiceLockPatterns = listOf(
        "सिर्फ मेरी आवाज़",
        "केवल मेरी आवाज़",
        "मेरी आवाज़ पहचान",
        "only my voice",
        "voice recognition",
        "voice lock",
        "voiceprint",
        "meri aawaz pehchan",
        "sirf meri awaz"
    )

    fun matchLocalReply(
        input: String,
        ownerName: String = DEFAULT_OWNER_NAME
    ): String? {
        return creatorReply(input, ownerName)
            ?: modelDisclosureReply(input, ownerName)
            ?: voiceLockReply(input, ownerName)
    }

    fun creatorReply(
        input: String,
        ownerName: String = DEFAULT_OWNER_NAME
    ): String? {
        val normalized = normalize(input)
        if (normalized.isEmpty()) return null
        val matched = creatorPatterns.any { normalized.contains(it) }
        if (!matched) return null
        val owner = hindiDisplayName(ownerName, DEFAULT_OWNER_NAME, "जितेंद्र")
        return "मुझे $owner ने बनाया है, और मुझे इस पर गर्व है।"
    }

    fun modelDisclosureReply(
        input: String,
        ownerName: String = DEFAULT_OWNER_NAME
    ): String? {
        val normalized = normalize(input)
        if (normalized.isEmpty()) return null
        val matched = modelDisclosurePatterns.any { normalized.contains(it) }
        if (!matched) return null
        val owner = hindiDisplayName(ownerName, DEFAULT_OWNER_NAME, "जितेंद्र")
        return "मैं एक AI असिस्टेंट हूँ (Google की Gemini API पर चलती हूँ), और यह ऐप $owner ने बनाया है।"
    }

    fun voiceLockReply(
        input: String,
        ownerName: String = DEFAULT_OWNER_NAME
    ): String? {
        val normalized = normalize(input)
        if (normalized.isEmpty()) return null
        val matched = voiceLockPatterns.any { normalized.contains(it) }
        if (!matched) return null
        val owner = hindiDisplayName(ownerName, DEFAULT_OWNER_NAME, "जितेंद्र")
        return "साफ़ बता दूँ: अभी इस ऐप में केवल $owner की आवाज़ पहचानने वाला वॉइस-लॉक फ़ीचर नहीं है, लेकिन मैं किसी भी निजी या जोखिम वाले काम से पहले हमेशा पूछूँगी।"
    }

    internal fun hindiDisplayName(
        rawName: String,
        defaultEnglish: String,
        defaultHindi: String
    ): String {
        val clean = rawName.trim()
        return when {
            clean.isEmpty() -> defaultHindi
            clean.equals(defaultEnglish, ignoreCase = true) -> defaultHindi
            clean.equals(defaultHindi, ignoreCase = true) -> defaultHindi
            defaultHindi == "जोया" && (clean.equals("Joya", ignoreCase = true) || clean.equals("Zoya", ignoreCase = true)) -> "जोया"
            else -> clean
        }
    }

    private fun normalize(text: String): String {
        return text.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[?.,!।\"'():;]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
