package com.Lia.assistant.forge

object ForgeIntent {
    private val SUBJECT_WORDS = listOf(
        "website", "web site", "webpage", "web page", "landing page", "portfolio site", "homepage", "site"
    )
    private val BUILD_VERBS = listOf(
        "build", "create", "make", "design", "generate", "code", "craft",
        "bana", "banao", "banado", "bana do", "taiyar", "tayar"
    )
    private val QUESTION_PREFIXES = listOf(
        "what is", "what's", "how do", "how to", "why is", "can you explain", "tell me about", "kya hota"
    )

    fun extract(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()

        if (lower.endsWith("?") && QUESTION_PREFIXES.any { lower.startsWith(it) }) {
            return null
        }
        if (QUESTION_PREFIXES.any { lower.startsWith(it) } && !lower.contains("bana")) {
            return null
        }

        val hasSubject = SUBJECT_WORDS.any { lower.contains(it) }
        val hasVerb = BUILD_VERBS.any { verb ->
            Regex("(^|\\s)${Regex.escape(verb)}($|\\s|[.,!])").containsMatchIn(lower)
        }

        return if (hasSubject && hasVerb) trimmed else null
    }
}
