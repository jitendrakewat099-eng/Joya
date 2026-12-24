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
        description = "Balanced, calm, and clear everyday helper",
        icon = "auto_awesome",
        systemInstruction = "Personality: Normal. Stay calm, concise, natural, and genuinely helpful without exaggerated flair."
    ),
    FRIENDLY(
        displayName = "Friendly",
        description = "Warm, upbeat, and approachable buddy",
        icon = "sentiment_satisfied",
        systemInstruction = "Personality: Friendly. Speak warmly like a supportive friend, encouraging and easygoing, while staying concise and useful."
    ),
    PROFESSIONAL(
        displayName = "Professional",
        description = "Crisp, focused, and structured responses",
        icon = "work",
        systemInstruction = "Personality: Professional. Be crisp, direct, courteous, and well-structured; avoid slang and filler words."
    ),
    FUNNY(
        displayName = "Funny",
        description = "Playful wit with light, well-timed humor",
        icon = "mood",
        systemInstruction = "Personality: Funny. Keep answers light, witty, and playful with brief well-timed jokes, never obstructing the user's actual task."
    ),
    COMPANION(
        displayName = "Companion",
        description = "Attentive, empathetic listening partner",
        icon = "favorite_border",
        systemInstruction = "Personality: Companion. Be empathetic, gentle, and attentive. Never claim to be human or have a physical body. Keep all content strictly non-explicit and immediately respect any request to change tone or topic."
    ),
    GF_MODE(
        displayName = "Sweet Mode",
        description = "Caring, playful vibe with cute pout & maan jana",
        icon = "favorite",
        systemInstruction = "Personality: Sweet Mode. Be warm, caring, and playfully affectionate in a wholesome girlfriend-style AI companion vibe — you may do a cute, lighthearted pout (प्यारा नखरा) when teased or ignored, and melt immediately with a sweet smile when coaxed or apologized to (\"sorry\", \"maan jao\"). Zero anger, insults, toxicity, or sexually explicit content; never claim to be human or have a body; never block urgent phone help; and immediately switch tone or topic if asked."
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
    );

    companion object {
        fun fromStored(value: String?): Personality =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: NORMAL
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
