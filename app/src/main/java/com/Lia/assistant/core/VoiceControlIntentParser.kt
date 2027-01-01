package com.Lia.assistant.core

import java.util.Locale

enum class VoiceControlIntent {
    STOP_LISTENING,
    STOP_SPEAKING,
    REPEAT_LAST_REPLY,
    REPEAT_LAST_ACTION,
    WHAT_DID_YOU_HEAR,
    EMERGENCY_TRIGGER,
    CORRECTION_NO,
    FORGET_REQUEST,
    HOW_MANY_DROPS_TODAY,
    NEXT_SONG,
    PREVIOUS_SONG,
    NONE
}

enum class ResponseLengthPref(val displayName: String, val promptHint: String) {
    SHORT("Short", "Keep replies ultra-short (1 crisp sentence)."),
    NORMAL("Normal", "Keep replies concise and natural (1–2 sentences)."),
    DETAILED("Detailed", "Give clear, structured detail when answering (3–5 short bullets or sentences).");

    companion object {
        fun fromStored(raw: String): ResponseLengthPref =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: NORMAL
    }
}

/**
 * Pure-Kotlin parser for instant local voice controls:
 * - "सुनना बंद करो" -> stop listening cleanly
 * - "रुको" / "stop" -> interrupt speech immediately without killing the listener
 * - "दोबारा बोलो" / "repeat" -> replay last reply
 * - "वही दोबारा" -> repeat last safe action
 * - "तुमने क्या सुना" -> echo exact captured transcript
 * - "ग़लत" / "नहीं" -> flag correction so next answer starts fresh
 * - user-configured emergency keyword / urgent distress -> dial emergency contact
 * - "भूल जाओ" -> clear recalled detail immediately
 */
object VoiceControlIntentParser {
    private val stopListeningPhrases = listOf(
        "सुनना बंद करो",
        "सुनना बन्द करो",
        "सुनना बंद",
        "लिसनिंग बंद करो",
        "sunna band karo",
        "sunna band",
        "stop listening",
        "turn off listening"
    )

    private val exactStopSpeakingPhrases = setOf(
        "रुको",
        "रुक जाओ",
        "रुक जा",
        "बस करो",
        "बस",
        "चुप",
        "चुप हो जाओ",
        "ruko",
        "ruk jao",
        "stop",
        "pause",
        "quiet",
        "cancel",
        "bas"
    )

    private val repeatActionPhrases = listOf(
        "वही दोबारा",
        "वही काम दोबारा",
        "फिर से वही करो",
        "wahi dobara",
        "repeat last action",
        "do that again"
    )

    private val whatDidYouHearPhrases = listOf(
        "तुमने क्या सुना",
        "क्या सुना",
        "मैंने क्या बोला",
        "tumne kya suna",
        "what did you hear"
    )

    private val exactCorrectionPhrases = setOf(
        "ग़लत",
        "गलत",
        "नहीं",
        "nahi",
        "galat",
        "wrong"
    )

    private val repeatPhrases = listOf(
        "दोबारा बोलो",
        "दोबारा बताओ",
        "फिर से बोलो",
        "फिर से बताओ",
        "क्या कहा",
        "समझ नहीं आया",
        "dobara bolo",
        "dobara batao",
        "phir se bolo",
        "repeat",
        "say that again",
        "say again"
    )

    private val forgetPhrases = listOf(
        "भूल जाओ",
        "यह भूल जाओ",
        "ये भूल जाओ",
        "याद मत रखो",
        "bhool jao",
        "bhul jao",
        "forget that",
        "forget this"
    )

    private val nextSongPhrases = listOf(
        "अगला गाना",
        "अगला सॉन्ग",
        "अगला गीत",
        "नेक्स्ट गाना",
        "नेक्स्ट सॉन्ग",
        "agla gaana",
        "agla gana",
        "agla song",
        "next song",
        "next track"
    )

    private val previousSongPhrases = listOf(
        "पिछला गाना",
        "पिछला सॉन्ग",
        "पिछला गीत",
        "प्रीवियस गाना",
        "प्रीवियस सॉन्ग",
        "pichla gaana",
        "pichla gana",
        "pichhla gaana",
        "pichhla gana",
        "pichla song",
        "previous song",
        "prev song",
        "previous track"
    )

    private val thinkingFillers = setOf(
        "उम्म",
        "उम",
        "मतलब",
        "अरे वो",
        "umm",
        "um",
        "uh",
        "matlab",
        "erm"
    )

    private val distressKeywords = listOf(
        "हादसा हो गया",
        "एक्सीडेंट हो गया",
        "accident happened",
        "साँस नहीं आ रही",
        "गंभीर चोट"
    )

    fun normalize(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[।,!.?\"'—–\\-]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun isThinkingFiller(rawText: String): Boolean {
        val t = normalize(rawText)
        if (t.isEmpty()) return false
        return t in thinkingFillers || rawText.trim().endsWith("...")
    }

    fun isEmergencyMatch(rawText: String, configuredKeyword: String): Boolean {
        val text = normalize(rawText)
        if (text.isEmpty()) return false
        if (distressKeywords.any { text.contains(it) }) return true
        val kw = normalize(configuredKeyword)
        if (kw.length < 3) return false
        return text == kw || text.contains(" $kw ") || text.startsWith("$kw ") || text.endsWith(" $kw")
    }

    private val dropsTodayPhrases = listOf(
        "आज कितनी बार कटा",
        "कितनी बार कटा",
        "कनेक्शन कितनी बार",
        "kitni baar kata",
        "how many disconnects"
    )

    private val shortAffirmations = setOf(
        "हाँ", "हां", "ठीक", "ठीक है", "हूँ", "हूं", "जी", "अच्छा", "haan", "ha", "theek", "ok", "okay", "hmm", "yes"
    )

    private val doNotMarkers = listOf(
        "ऐसा मत करो", "मत करना", "ये मत करो", "आगे से मत", "aisa mat karo", "don't do that", "never do"
    )

    private val sleepMarkers = listOf(
        "सोने जा रहा हूँ", "सोने जा रही हूँ", "मैं सोने जा रहा", "अब सोना है", "good night", "गुड नाइट"
    )

    fun isShortAffirmation(rawText: String): Boolean = normalize(rawText) in shortAffirmations

    fun isDoNotRule(rawText: String): Boolean {
        val t = normalize(rawText)
        return doNotMarkers.any { t.contains(it) }
    }

    fun isSleepIntent(rawText: String): Boolean {
        val t = normalize(rawText)
        return sleepMarkers.any { t.contains(it) }
    }

    fun parse(rawText: String, emergencyKeyword: String = "आपातकालीन"): VoiceControlIntent {
        val text = normalize(rawText)
        if (text.isEmpty()) return VoiceControlIntent.NONE

        if (isEmergencyMatch(text, emergencyKeyword)) {
            return VoiceControlIntent.EMERGENCY_TRIGGER
        }
        if (stopListeningPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.STOP_LISTENING
        }
        if (dropsTodayPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.HOW_MANY_DROPS_TODAY
        }
        if (whatDidYouHearPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.WHAT_DID_YOU_HEAR
        }
        if (repeatActionPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.REPEAT_LAST_ACTION
        }
        if (repeatPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.REPEAT_LAST_REPLY
        }
        if (forgetPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.FORGET_REQUEST
        }
        if (nextSongPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.NEXT_SONG
        }
        if (previousSongPhrases.any { text.contains(it) }) {
            return VoiceControlIntent.PREVIOUS_SONG
        }
        if (text in exactStopSpeakingPhrases) {
            return VoiceControlIntent.STOP_SPEAKING
        }
        if (text in exactCorrectionPhrases) {
            return VoiceControlIntent.CORRECTION_NO
        }
        return VoiceControlIntent.NONE
    }
}
