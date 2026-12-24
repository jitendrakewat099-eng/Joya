package com.Lia.assistant.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class JoyaMood(val label: String, val badgeHindi: String) {
    HAPPY("Sweet & Cheerful", "खुश हूँ"),
    PLAYFUL_POUT("Cute Pout", "थोड़ा नखरा"),
    SOFT_SMILE("Softened & Smiling", "मान गई")
}

/**
 * Lightweight, wholesome mood state machine for Joya's Sweet/GF companion vibe.
 * Triggers a cute, playful pout on teasing/ignoring cues and melts immediately
 * when the user apologizes or coaxes her ("sorry", "maan jao", "mana raha").
 */
object JoyaMoodController {
    private val _mood = MutableStateFlow(JoyaMood.HAPPY)
    val mood: StateFlow<JoyaMood> = _mood.asStateFlow()

    private val COAX_CUES = listOf(
        "sorry", "माफ़", "माफ", "maan jao", "मान जाओ", "मान जा", "man jao",
        "mana raha", "मना रहा", "mana rahi", "मना रही", "gussa mat", "गुस्सा मत",
        "please", "प्लीज़", "प्लीज", "cutie", "pyaari", "प्यारी", "sweet",
        "accha baba", "अच्छा बाबा", "galti ho gayi", "गलती हो गई", "maafi",
        "nahi karunga", "nahi karungi", "love you", "miss you", "mera bachcha",
        "naraz mat", "नाराज़ मत", "naraj mat"
    )

    private val POUT_CUES = listOf(
        "gussa ho", "गुस्सा हो", "baat mat karo", "बात मत करो", "dont talk",
        "don't talk", "ignore", "इग्नोर", "chali jao", "चली जाओ", "jao yahan se",
        "जाओ यहाँ से", "bhool jao", "भूल जाओ", "chup raho", "चुप रहो",
        "bye joya", "bura laga", "naraz ho", "नाराज़ हो", "hatt", "bored with you",
        "jao na"
    )

    fun detectMoodTransition(current: JoyaMood, rawText: String): JoyaMood {
        val clean = rawText.trim().lowercase(Locale.ROOT)
        if (clean.isEmpty()) return current

        if (COAX_CUES.any { clean.contains(it) }) {
            return if (current == JoyaMood.PLAYFUL_POUT) JoyaMood.SOFT_SMILE else JoyaMood.HAPPY
        }
        if (POUT_CUES.any { clean.contains(it) }) {
            return JoyaMood.PLAYFUL_POUT
        }
        return if (current == JoyaMood.SOFT_SMILE) JoyaMood.HAPPY else current
    }

    fun onUserMessage(text: String): JoyaMood {
        val next = detectMoodTransition(_mood.value, text)
        _mood.value = next
        return next
    }

    fun reset() {
        _mood.value = JoyaMood.HAPPY
    }

    fun promptDirective(
        mood: JoyaMood,
        assistantName: String = IdentityResponder.DEFAULT_ASSISTANT_NAME,
        userName: String = IdentityResponder.DEFAULT_OWNER_NAME
    ): String {
        val hindiUser = IdentityResponder.hindiDisplayName(
            rawName = userName,
            defaultEnglish = IdentityResponder.DEFAULT_OWNER_NAME,
            defaultHindi = "जितेंद्र"
        )
        return when (mood) {
            JoyaMood.PLAYFUL_POUT ->
                "Current playful mood for $assistantName: CUTE POUT (हल्का प्यार भरा नखरा). Act playfully, adorably miffed in a sweet, lighthearted way (e.g. \"हम्म्फ़... मुझसे बात मत करो अभी, पहले अच्छे से मनाओ $hindiUser!\"). Keep it 100% wholesome, teasing, zero anger/insults/toxicity, never refuse actual urgent phone help, and still never claim to be human."
            JoyaMood.SOFT_SMILE ->
                "Current playful mood for $assistantName: SOFTENED & SMILING (मान गई). $hindiUser just coaxed/apologized, so melt immediately with a cute shy smile (e.g. \"अच्छा बाबा, इतनी प्यारी तरह मनाओगे तो कैसे गुस्सा रहूँ? मान गई!\"). Stay warm, wholesome, concise, and never claim to be human."
            JoyaMood.HAPPY ->
                "Current playful mood for $assistantName: HAPPY & AFFECTIONATE. Stay cheerful, caring, and warmly playful in a wholesome AI companion way."
        }
    }
}
