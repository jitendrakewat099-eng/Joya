package com.Lia.assistant.voice

import com.Lia.assistant.data.DetectedLanguage

object LanguageDetector {
    private val SPLIT_REGEX = Regex("[^a-zA-Z']+")

    private val HINGLISH_MARKERS = setOf(
        "hai", "hain", "ho", "hoon", "tha", "thi", "kya", "kyun", "kyu", "kaise", "kaisa",
        "nahi", "nahin", "haan", "han", "mujhe", "mujhko", "tumhe", "tujhe", "aap", "aapka",
        "mera", "meri", "mere", "tera", "teri", "yaar", "bhai", "dost", "accha", "acha", "theek",
        "thik", "matlab", "karna", "karo", "karenge", "kar", "raha", "rahi", "rahe", "chahiye",
        "batao", "bata", "suno", "sun", "dekho", "dekh", "abhi", "phir", "fir", "lekin", "magar",
        "bahut", "bohot", "thoda", "thodi", "kuch", "sab", "wala", "wali", "wale", "kholo",
        "banao", "bana", "bhejo", "bhej", "haanji", "namaste", "shukriya", "chal", "chalo",
        "mein", "par", "se", "ko", "ka", "ki", "ke", "ne", "ek", "aur", "bhi", "toh", "woh", "yeh"
    )

    fun detect(text: String): DetectedLanguage {
        if (text.isBlank()) return DetectedLanguage.UNKNOWN
        if (text.any { it in '\u0900'..'\u097F' }) {
            return DetectedLanguage.HINDI
        }
        val tokens = text.lowercase()
            .split(SPLIT_REGEX)
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return DetectedLanguage.UNKNOWN

        val hits = tokens.count { it in HINGLISH_MARKERS }
        return if (tokens.size <= 4) {
            if (hits >= 1) DetectedLanguage.HINGLISH else DetectedLanguage.ENGLISH
        } else {
            val ratio = hits.toDouble() / tokens.size.toDouble()
            if (hits >= 2 || ratio >= 0.15) DetectedLanguage.HINGLISH else DetectedLanguage.ENGLISH
        }
    }
}
