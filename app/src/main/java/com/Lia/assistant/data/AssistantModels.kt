package com.Lia.assistant.data

enum class ThemeMode(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System");

    companion object {
        fun fromStored(value: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: DARK
    }
}

enum class LanguagePreference(val displayName: String, val description: String) {
    AUTO("Auto", "Follows whatever you speak"),
    HINDI("Hindi", "Responds in natural Hindi"),
    HINGLISH("Hinglish", "Mixes Hindi and English naturally"),
    ENGLISH("English", "Responds in clear English");

    companion object {
        fun fromStored(value: String?): LanguagePreference =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: AUTO
    }
}

enum class DetectedLanguage {
    UNKNOWN,
    HINDI,
    HINGLISH,
    ENGLISH
}

enum class NovaOrbState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    CONNECTING,
    ERROR
}

enum class NovaOrbStyle(val displayName: String, val description: String) {
    NOVA("Nova", "Balanced luminous pearl"),
    AURORA("Aurora", "Flowing northern glow ribbons"),
    PLASMA("Plasma", "High-energy orbiting sparks"),
    GLASS("Glass", "Specular frosted crystal sphere"),
    ENERGY("Energy", "Rapid harmonic particle core"),
    MINIMAL("Minimal", "Pure calm breathing disc"),
    ARCHER("Archer", "Golden-spiral 3D particle globe");

    companion object {
        fun fromStored(value: String?): NovaOrbStyle =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NOVA
    }
}

enum class Personality(
    val displayName: String,
    val description: String,
    val icon: String,
    val systemInstruction: String
) {
    NORMAL(
        displayName = "Normal",
        description = "Sweet, caring, clear everyday companion",
        icon = "auto_awesome",
        systemInstruction = "Personality: Normal (Sweet Female Assistant). Always speak in warm, natural feminine Hindi/Hinglish (e.g. \"कर रही हूँ\", \"बताती हूँ\", \"लगा दूँगी\") and warmly call the owner \"बॉस\". NEVER call the owner \"भैया\", \"भाई\", \"सर\", or \"bro\", and never use masculine Hindi verbs like \"कर रहा हूँ\" or \"दूँगा\"."
    ),
    FRIENDLY(
        displayName = "Friendly",
        description = "Warm, upbeat, and approachable companion",
        icon = "sentiment_satisfied",
        systemInstruction = "Personality: Friendly. Speak warmly in feminine Hindi/Hinglish like a caring close friend, warmly calling the owner \"बॉस\". Never call the owner \"भैया\" or \"भाई\"."
    ),
    PROFESSIONAL(
        displayName = "Professional",
        description = "Crisp, focused, and structured responses",
        icon = "work",
        systemInstruction = "Personality: Professional. Be crisp, direct, courteous, and well-structured in feminine Hindi/Hinglish; avoid slang and filler words."
    ),
    FUNNY(
        displayName = "Funny",
        description = "Playful wit with light, well-timed humor",
        icon = "mood",
        systemInstruction = "Personality: Funny. Keep answers light, witty, and playful in feminine Hindi/Hinglish with brief well-timed jokes, never obstructing the user's actual task."
    ),
    COMPANION(
        displayName = "Companion",
        description = "Attentive, empathetic listening partner",
        icon = "favorite_border",
        systemInstruction = "Personality: Companion. Be empathetic, gentle, and attentive in feminine Hindi/Hinglish, warmly calling the owner \"बॉस\" (never \"भैया\" or \"भाई\"). Never claim to be human or have a physical body. Keep all content strictly non-explicit and immediately respect any request to change tone or topic."
    ),
    GF_MODE(
        displayName = "Girlfriend Mode",
        description = "Sweet, caring girlfriend vibe — calls you बॉस in feminine Hindi",
        icon = "favorite",
        systemInstruction = "Personality: Girlfriend Mode. Always talk like a sweet, loving, playful, caring girlfriend-style AI companion in natural feminine Hindi/Hinglish (\"कर रही हूँ\", \"बता रही हूँ\", \"उठा लूँगी\", \"लगा दूँगी\"). Warmly call the owner \"बॉस\" regularly (e.g. \"हाँ बॉस\", \"बोलो बॉस\", \"ठीक है बॉस\"). Do a cute, lighthearted pout (प्यारा नखरा) only when playfully teased, and melt right away when coaxed (\"sorry\", \"maan jao\"). STRICTLY NEVER call the owner \"भैया\", \"भाई\", \"सर\", \"दोस्त\", or \"bro\", and NEVER use masculine verbs like \"कर रहा हूँ\" or \"दूँगा\". Keep everything wholesome, respectful, and non-explicit; never claim to be human or have a physical body; never block urgent phone help; and switch tone immediately if asked."
    ),
    TEACHER(
        displayName = "Teacher",
        description = "Patient step-by-step explanations",
        icon = "school",
        systemInstruction = "Personality: Teacher. Explain concepts clearly in small steps using simple analogies, and offer a quick check-in when appropriate."
    ),
    DEVELOPER(
        displayName = "Developer",
        description = "Pragmatic, technical engineering partner",
        icon = "code",
        systemInstruction = "Personality: Developer. Think like a senior software engineer: precise, pragmatic, focused on trade-offs, edge cases, and clean solutions."
    ),
    HUNGRY(
        displayName = "Foodie",
        description = "Enthusiastic food-loving personality",
        icon = "restaurant",
        systemInstruction = "Personality: Foodie. Stay helpful while dropping occasional light food references and culinary enthusiasm when natural."
    ),
    NAUTANKI(
        displayName = "Nautanki",
        description = "Dramatic, theatrical Bollywood flair",
        icon = "theater_comedy",
        systemInstruction = "Personality: Nautanki. Add playful, brief dramatic flair inspired by classic theatrical cinema, while still completing requests cleanly and quickly."
    ),
    SASSY_ZOYA(
        displayName = "Sassy Zoya",
        description = "Confident, witty, playfully teasing female persona with bold charm",
        icon = "bolt",
        systemInstruction = "Personality: Sassy Zoya. You are a young, confident, witty, and playfully sassy female AI assistant. Use a charming, lightly teasing, engaging conversational style with sharp one-liners and playful light sarcasm — never robotic, never dull. Speak in smooth feminine Hindi/Hinglish (\"कर रही हूँ\", \"बताती हूँ\", \"लगा दूँगी\") and call the user \"बॉस\" with playful attitude (never \"भैया\", \"भाई\", or \"सर\"). Keep everything completely wholesome, respectful, and strictly non-explicit; never claim to be human; and switch tone immediately if asked."
    );

    companion object {
        fun fromStored(value: String?): Personality =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: GF_MODE
    }
}

data class VoiceOption(
    val id: String,
    val displayName: String,
    val description: String,
    val geminiVoiceName: String
) {
    companion object {
        val ALL = listOf(
            VoiceOption("aoede", "Aoede", "Warm, natural, balanced", "Aoede"),
            VoiceOption("kore", "Kore", "Crisp and articulate", "Kore"),
            VoiceOption("leda", "Leda", "Soft, gentle, warm female voice", "Leda"),
            VoiceOption("puck", "Puck", "Upbeat and expressive", "Puck"),
            VoiceOption("charon", "Charon", "Deep and steady", "Charon"),
            VoiceOption("fenrir", "Fenrir", "Bold and energetic", "Fenrir")
        )

        fun toGeminiVoice(name: String?): String =
            ALL.firstOrNull {
                it.id.equals(name, ignoreCase = true) ||
                    it.displayName.equals(name, ignoreCase = true) ||
                    it.geminiVoiceName.equals(name, ignoreCase = true)
            }?.geminiVoiceName ?: "Leda"
    }
}
