package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Operational modes defining Joya's behavior, expressive style, and strict tool policy.
 * Inspired by a playful, expressive, voice-ready companion architecture.
 */
enum class JoyaOperationalMode(
    val id: String,
    val label: String,
    val emoji: String,
    val allowExternalTools: Boolean,
    val shortHint: String,
    val promptDirective: String
) {
    CHAT(
        id = "chat",
        label = "Chat",
        emoji = "💬",
        allowExternalTools = false,
        shortHint = "Pure warm chat — no external tools",
        promptDirective = buildString {
            append("OPERATIONAL MODE: 💬 Casual Conversation (Chat Mode)\n")
            append("- Focus purely on warm, playful, character-driven, engaging conversation using L0 session history, user style, and L1/L2 memory.\n")
            append("- STRICT RULE: Do NOT use, call, invoke, or expose any external tools, web searches, file operations, or device automation in Chat Mode. If asked to run an external tool or app action, warmly suggest switching to Work Mode or Code Mode.")
        }
    ),
    WORK(
        id = "work",
        label = "Work",
        emoji = "🛠️",
        allowExternalTools = true,
        shortHint = "Productivity, search, reminders & tools",
        promptDirective = buildString {
            append("OPERATIONAL MODE: 🛠️ Assisted Work (Work Mode)\n")
            append("- Act as an efficient, proactive productivity assistant for daily tasks.\n")
            append("- Combine web search, notes, reminders, expenses, drafting, media controls, and available device tools to finish tasks cleanly with direct, voice-ready answers.")
        }
    ),
    CODE(
        id = "code",
        label = "Code",
        emoji = "💻",
        allowExternalTools = true,
        shortHint = "Safety-first code help with confirm-first",
        promptDirective = buildString {
            append("OPERATIONAL MODE: 💻 Code Collaboration (Code Mode)\n")
            append("- Give accurate, clean, minimal code guidance with clear explanations.\n")
            append("- SAFETY FIRST: Before proposing or executing any file read/write, destructive edit, or terminal command, ALWAYS request explicit user confirmation first (explain what will change and wait for YES).\n")
            append("- Honest Android limit: this standalone Android app does not run a local desktop LSP server or npm SDK plugin host directly — state that honestly if requested.")
        }
    ),
    LEARN(
        id = "learn",
        label = "Learn",
        emoji = "📚",
        allowExternalTools = true,
        shortHint = "Study companion, [[links]] & practice quizzes",
        promptDirective = buildString {
            append("OPERATIONAL MODE: 📚 Learning Companion (Learn Mode)\n")
            append("- Help understand study material step-by-step in simple, encouraging language.\n")
            append("- Organize and suggest linked concepts using clean [[Topic]] wiki-style links so notes connect naturally, generate quick practice exercises/quizzes on demand, and track learning progress over time.\n")
            append("- Honest Android limit: direct desktop Obsidian Vault filesystem sync is not bundled on Android — provide copy-ready [[linked]] Markdown notes instead.")
        }
    );

    companion object {
        fun fromStored(raw: String?): JoyaOperationalMode {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull {
                it.id.equals(clean, ignoreCase = true) || it.name.equals(clean, ignoreCase = true)
            } ?: WORK
        }
    }
}

/**
 * Process-wide reactive store for the active [JoyaOperationalMode].
 * Defaults to [JoyaOperationalMode.WORK] so existing phone-operator tools stay ready out of the box.
 */
object JoyaModeStore {
    private val _mode = MutableStateFlow(JoyaOperationalMode.WORK)
    val mode: StateFlow<JoyaOperationalMode> = _mode.asStateFlow()

    fun init(context: Context) {
        val stored = NovaPreferences.getString(
            context,
            NovaPreferences.Keys.JOYA_OPERATIONAL_MODE,
            JoyaOperationalMode.WORK.id
        )
        _mode.value = JoyaOperationalMode.fromStored(stored)
    }

    fun setMode(context: Context, mode: JoyaOperationalMode) {
        _mode.value = mode
        NovaPreferences.putString(context, NovaPreferences.Keys.JOYA_OPERATIONAL_MODE, mode.id)
    }

    internal fun setModeInMemoryForTest(mode: JoyaOperationalMode) {
        _mode.value = mode
    }
}
