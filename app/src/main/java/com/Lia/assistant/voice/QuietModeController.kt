package com.Lia.assistant.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class QuietPhase {
    OFF,
    ARMING_ACK,
    SILENT
}

enum class QuietEndReason {
    TIMER_EXPIRED,
    WOKE_BY_USER
}

data class QuietResumeInfo(
    val reason: QuietEndReason,
    val minutesConfigured: Int,
    val heardDuringSilence: List<String>
)

/**
 * Real, deterministic quiet-mode state controller.
 * - Default duration is 10 minutes when the user doesn't specify a duration.
 * - Allows the brief acknowledgment line ("ठीक है, X मिनट शांत हूँ।") to finish, then mutes output.
 * - Records what the user says during silence so Joya can summarize/reply upon waking.
 */
object QuietModeController {
    const val DEFAULT_QUIET_MINUTES = 10
    private const val MAX_QUIET_MINUTES = 180
    private const val MAX_BUFFERED_UTTERANCES = 30

    private val lock = Any()
    private val heardBuffer = mutableListOf<String>()

    private val _phase = MutableStateFlow(QuietPhase.OFF)
    val phase: StateFlow<QuietPhase> = _phase.asStateFlow()

    @Volatile
    var endTimeMs: Long = 0L
        private set

    @Volatile
    var configuredMinutes: Int = DEFAULT_QUIET_MINUTES
        private set

    fun isActive(): Boolean = _phase.value != QuietPhase.OFF
    fun isSilencedNow(): Boolean = _phase.value == QuietPhase.SILENT

    fun beginQuiet(minutes: Int = DEFAULT_QUIET_MINUTES, nowMs: Long = System.currentTimeMillis()): Int {
        val safeMinutes = minutes.coerceIn(1, MAX_QUIET_MINUTES)
        synchronized(lock) {
            heardBuffer.clear()
            configuredMinutes = safeMinutes
            endTimeMs = nowMs + safeMinutes * 60_000L
            _phase.value = QuietPhase.ARMING_ACK
        }
        return safeMinutes
    }

    fun activateSilenceNow() {
        synchronized(lock) {
            if (_phase.value == QuietPhase.ARMING_ACK) {
                _phase.value = QuietPhase.SILENT
            }
        }
    }

    fun recordHeardDuringSilence(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            if (_phase.value != QuietPhase.SILENT) return
            if (heardBuffer.lastOrNull() == clean) return
            heardBuffer.add(clean)
            if (heardBuffer.size > MAX_BUFFERED_UTTERANCES) {
                heardBuffer.removeAt(0)
            }
        }
    }

    fun remainingMs(nowMs: Long = System.currentTimeMillis()): Long {
        if (_phase.value == QuietPhase.OFF) return 0L
        return (endTimeMs - nowMs).coerceAtLeast(0L)
    }

    fun endQuiet(reason: QuietEndReason): QuietResumeInfo? {
        return synchronized(lock) {
            if (_phase.value == QuietPhase.OFF) return null
            val notes = heardBuffer.toList()
            val mins = configuredMinutes
            heardBuffer.clear()
            endTimeMs = 0L
            _phase.value = QuietPhase.OFF
            QuietResumeInfo(reason = reason, minutesConfigured = mins, heardDuringSilence = notes)
        }
    }

    fun reset() {
        synchronized(lock) {
            heardBuffer.clear()
            endTimeMs = 0L
            configuredMinutes = DEFAULT_QUIET_MINUTES
            _phase.value = QuietPhase.OFF
        }
    }

    /**
     * Parses a quiet-mode command in Hindi, Hinglish, or English.
     * Returns requested duration in minutes (defaults to 10 if no duration given), or null if not a quiet command.
     */
    fun parseStartMinutes(rawText: String): Int? {
        val normalized = normalizeDigitsAndText(rawText)
        if (normalized.isEmpty()) return null

        val triggerPhrases = listOf(
            "शांत रहो",
            "शांत रह",
            "शांत हो जाओ",
            "शांत हो जा",
            "चुप रहो",
            "चुप रह",
            "चुप हो जाओ",
            "चुप हो जा",
            "मौन रहो",
            "बिल्कुल चुप",
            "shant raho",
            "shant rah",
            "shant ho jao",
            "shaant raho",
            "chup raho",
            "chup rah",
            "chup ho jao",
            "chup chap",
            "be quiet",
            "stay quiet",
            "stay silent",
            "be silent",
            "quiet mode",
            "silence mode"
        )
        if (triggerPhrases.none { normalized.contains(it) }) return null

        if (normalized.contains("आधे घंटे") || normalized.contains("आधा घंटा") ||
            normalized.contains("aadhe ghante") || normalized.contains("aadha ghanta") ||
            normalized.contains("half hour") || normalized.contains("half an hour")
        ) {
            return 30
        }

        val hourMatch = Regex("""(\d+)\s*(?:घंटा|घंटे|ghanta|ghante|hour|hours|hr|hrs)""")
            .find(normalized)
        if (hourMatch != null) {
            val hours = hourMatch.groupValues[1].toIntOrNull()
            if (hours != null && hours > 0) {
                return (hours * 60).coerceIn(1, MAX_QUIET_MINUTES)
            }
        }

        val minMatch = Regex("""(\d+)\s*(?:मिनट|मिनिट|minute|minutes|min|mins|m\b)""")
            .find(normalized)
        if (minMatch != null) {
            val mins = minMatch.groupValues[1].toIntOrNull()
            if (mins != null && mins > 0) {
                return mins.coerceIn(1, MAX_QUIET_MINUTES)
            }
        }

        // Bare number accompanying quiet phrase (e.g., "10 minute" already caught above, fallback to any 1-180 number)
        val bareNum = Regex("""\b(\d{1,3})\b""").find(normalized)?.groupValues?.get(1)?.toIntOrNull()
        if (bareNum != null && bareNum in 1..MAX_QUIET_MINUTES) {
            return bareNum
        }

        return DEFAULT_QUIET_MINUTES
    }

    /**
     * Parses wake-up commands to end quiet mode immediately.
     */
    fun isWakeCommand(rawText: String): Boolean {
        val normalized = normalizeDigitsAndText(rawText)
        if (normalized.isEmpty()) return false
        val negatedPhrases = listOf(
            "मत बोलो", "मत बोल", "नहीं बोलो", "नही बोलो", "बिल्कुल मत बोलो",
            "मत सुनो", "मत उठो", "मत आओ", "वापस मत आओ",
            "mat bolo", "mat bol", "nahi bolo", "mat suno", "mat utho", "mat aao",
            "don't speak", "dont speak", "don't talk", "dont talk", "do not speak", "do not talk",
            "don't wake", "dont wake"
        )
        if (negatedPhrases.any { normalized.contains(it) }) return false
        val wakePhrases = listOf(
            "उठो",
            "उठ जाओ",
            "उठ जा",
            "वापस आओ",
            "वापस आ जाओ",
            "वापस आ",
            "आ जाओ",
            "अब बोलो",
            "बोलो अब",
            "चुप्पी खत्म",
            "शांत रहना बंद",
            "जागो",
            "जाग जाओ",
            "सुनो जोया",
            "जोया सुनो",
            "utho",
            "uth jao",
            "uth ja",
            "wapas aao",
            "vapas aao",
            "wapas aa jao",
            "vapas aa jao",
            "ab bolo",
            "bolo ab",
            "jago",
            "jaag jao",
            "chuppi khatam",
            "wake up",
            "come back",
            "speak now",
            "unmute yourself",
            "quiet off",
            "stop being quiet"
        )
        if (wakePhrases.any { normalized.contains(it) }) return true
        return normalized == "बोलो" || normalized == "सुनो" || normalized == "bolo" || normalized == "suno"
    }

    fun ackLineHindi(minutes: Int): String = "ठीक है, $minutes मिनट शांत हूँ।"

    fun buildResumePrompt(info: QuietResumeInfo): String {
        val reasonNote = when (info.reason) {
            QuietEndReason.TIMER_EXPIRED ->
                "Your ${info.minutesConfigured}-minute quiet time just finished automatically."
            QuietEndReason.WOKE_BY_USER ->
                "The user just called you back before your ${info.minutesConfigured}-minute quiet time ended."
        }
        return if (info.heardDuringSilence.isEmpty()) {
            "$reasonNote First announce briefly in warm spoken Hindi that quiet time is over (\"चुप्पी खत्म हो गई\"), then warmly ask what they want to talk about."
        } else {
            val recap = info.heardDuringSilence.joinToString(separator = " | ")
            "$reasonNote While you were silent, the user said: [$recap]. First announce briefly in warm spoken Hindi that quiet time is over (\"चुप्पी खत्म हो गई\"), then reply briefly and clearly to what they said during silence."
        }
    }

    private fun normalizeDigitsAndText(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw.trim().lowercase(Locale.ROOT)) {
            when (ch) {
                '०' -> sb.append('0')
                '१' -> sb.append('1')
                '२' -> sb.append('2')
                '३' -> sb.append('3')
                '४' -> sb.append('4')
                '५' -> sb.append('5')
                '६' -> sb.append('6')
                '७' -> sb.append('7')
                '८' -> sb.append('8')
                '९' -> sb.append('9')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .replace(Regex("[?.,!।\"'():;]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
