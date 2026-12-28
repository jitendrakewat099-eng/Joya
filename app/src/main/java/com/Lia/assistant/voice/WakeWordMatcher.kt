package com.Lia.assistant.voice

/**
 * Result of checking spoken text for a wake phrase.
 */
data class WakeMatchResult(
    val matched: Boolean,
    val matchedPhrase: String = "",
    val trailingCommand: String = ""
)

/**
 * Pure Kotlin Hindi/Hinglish/English wake-phrase matcher supporting natural variants
 * ("हे जोया", "हे ज़ोया", "सुनो जोया", "hey joya", "hey zoya", custom phrases).
 */
object WakeWordMatcher {
    const val DEFAULT_WAKE_PHRASE = "हे जोया"

    val PRESET_PHRASES: List<String> = listOf(
        "हे जोया",
        "सुनो जोया",
        "हेलो जोया",
        "Hey Joya",
        "Hey Zoya"
    )

    private val BUILT_IN_VARIANTS = listOf(
        "हे जोया", "हे ज़ोया", "हे जॉय", "हेय जोया", "हेय ज़ोया",
        "है जोया", "है ज़ोया", "हे जो यार", "है जो यार", "हाय जो यार", "ओ जोया", "अरे जो यार",
        "सुनो जोया", "सुनो ज़ोया", "हेलो जोया", "हेलो ज़ोया",
        "हाय जोया", "हाय ज़ोया", "अरे जोया", "अरे ज़ोया",
        "ओके जोया", "ओके ज़ोया",
        "hey joya", "hey zoya", "hi joya", "hi zoya",
        "hay joya", "he joya", "hey joyar", "hai joya", "hai joyar",
        "hello joya", "hello zoya", "ok joya", "ok zoya",
        "suno joya", "suno zoya", "are joya", "are zoya",
        "hey lia", "hi lia", "hello lia"
    )

    fun normalize(input: String): String = input
        .lowercase()
        .replace("\u093C", "")
        .replace("ज़", "ज")
        .replace("फ़", "फ")
        .replace("क़", "क")
        .replace("ख़", "ख")
        .replace("ग़", "ग")
        .replace(Regex("[,!.?।\"'`;:()\\-—]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun buildCandidatePhrases(customPhrase: String, assistantName: String): List<String> {
        val candidates = linkedSetOf<String>()
        val cleanCustom = normalize(customPhrase)
        if (cleanCustom.isNotEmpty()) {
            candidates.add(cleanCustom)
        }
        val cleanName = normalize(assistantName)
        if (cleanName.isNotEmpty()) {
            candidates.add("हे $cleanName")
            candidates.add("सुनो $cleanName")
            candidates.add("हेलो $cleanName")
            candidates.add("hey $cleanName")
            candidates.add("hi $cleanName")
            candidates.add("hello $cleanName")
            candidates.add("ok $cleanName")
            candidates.add(cleanName)
        }
        BUILT_IN_VARIANTS.forEach { candidates.add(normalize(it)) }
        candidates.add("जोया")
        candidates.add("joya")
        candidates.add("zoya")
        // Longest phrases first so "हे जोया समय बताओ" matches "हे जोया" before bare "जोया"
        return candidates.sortedByDescending { it.length }
    }

    fun match(
        transcript: String,
        customPhrase: String = DEFAULT_WAKE_PHRASE,
        assistantName: String = IdentityResponder.DEFAULT_ASSISTANT_NAME
    ): WakeMatchResult {
        val norm = normalize(transcript)
        if (norm.isEmpty()) return WakeMatchResult(matched = false)

        val candidates = buildCandidatePhrases(customPhrase, assistantName)
        for (phrase in candidates) {
            if (phrase.isEmpty()) continue
            val idx = findPhraseBoundary(norm, phrase)
            if (idx >= 0) {
                val after = norm.substring(idx + phrase.length).trim()
                return WakeMatchResult(
                    matched = true,
                    matchedPhrase = phrase,
                    trailingCommand = after
                )
            }
        }
        return WakeMatchResult(matched = false)
    }

    private fun findPhraseBoundary(text: String, phrase: String): Int {
        var start = 0
        while (start <= text.length - phrase.length) {
            val idx = text.indexOf(phrase, start)
            if (idx < 0) return -1
            val beforeOk = idx == 0 || text[idx - 1] == ' '
            val end = idx + phrase.length
            val afterOk = end == text.length || text[end] == ' '
            if (beforeOk && afterOk) return idx
            start = idx + 1
        }
        return -1
    }
}
