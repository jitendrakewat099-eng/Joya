package com.Lia.assistant.core

import org.json.JSONObject
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedVoiceTime(
    val hour24: Int = -1,
    val minute: Int = 0,
    val displayHindi: String = "",
    val isAmbiguous: Boolean = false,
    val clarificationQuestionHindi: String = ""
) {
    val isValid: Boolean get() = hour24 in 0..23 && minute in 0..59 && !isAmbiguous
}

/**
 * Always reads real phone clock in Indian Standard Time (Asia/Kolkata).
 * Never lets the LLM guess or fabricate time/date from memory.
 */
object IstTimeHelper {
    val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

    private val TIME_FMT_24 = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val TIME_FMT_12 = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val DATE_FMT_ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    fun nowIst(nowOverride: ZonedDateTime? = null): ZonedDateTime =
        nowOverride?.withZoneSameInstant(IST_ZONE) ?: ZonedDateTime.now(IST_ZONE)

    fun formatSpokenHindi(dt: ZonedDateTime): String {
        val hour24 = dt.hour
        val min = dt.minute
        val period = when (hour24) {
            in 4..11 -> "सुबह"
            in 12..15 -> "दोपहर"
            in 16..19 -> "शाम"
            else -> "रात"
        }
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val minPart = if (min == 0) "ठीक" else "$min मिनट"
        val dayHindi = when (dt.dayOfWeek.value) {
            1 -> "सोमवार"
            2 -> "मंगलवार"
            3 -> "बुधवार"
            4 -> "गुरुवार"
            5 -> "शुक्रवार"
            6 -> "शनिवार"
            else -> "रविवार"
        }
        val monthHindi = when (dt.monthValue) {
            1 -> "जनवरी"; 2 -> "फ़रवरी"; 3 -> "मार्च"; 4 -> "अप्रैल"
            5 -> "मई"; 6 -> "जून"; 7 -> "जुलाई"; 8 -> "अगस्त"
            9 -> "सितंबर"; 10 -> "अक्टूबर"; 11 -> "नवंबर"; else -> "दिसंबर"
        }
        val clockStr = if (min == 0) "$period के $hour12 बजे" else "$period के $hour12 बजकर $minPart"
        return "$clockStr (भारतीय समय), आज $dayHindi, ${dt.dayOfMonth} $monthHindi ${dt.year}।"
    }

    fun currentIstJson(nowOverride: ZonedDateTime? = null): JSONObject {
        val dt = nowIst(nowOverride)
        return JSONObject()
            .put("timezone", "Asia/Kolkata (IST)")
            .put("time_24h", dt.format(TIME_FMT_24))
            .put("time_12h", dt.format(TIME_FMT_12))
            .put("date_iso", dt.format(DATE_FMT_ISO))
            .put("spoken_hindi", formatSpokenHindi(dt))
            .put("source", "device_clock")
    }

    fun formatShortHourMinute(hour24: Int, minute: Int): String {
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val amPm = if (hour24 < 12) "AM" else "PM"
        return String.format(Locale.US, "%d:%02d %s", h12, minute, amPm)
    }

    fun formatHindiLabel(hour24: Int, minute: Int): String {
        val period = when (hour24) {
            in 4..11 -> "सुबह"
            in 12..15 -> "दोपहर"
            in 16..19 -> "शाम"
            else -> "रात"
        }
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return if (minute == 0) "$period $h12 बजे" else String.format(Locale.US, "%s %d:%02d", period, h12, minute)
    }
}

/**
 * Pure-Kotlin parser for Hindi / Hinglish / English spoken alarm times.
 * Explicitly flags ambiguity (missing सुबह/शाम/AM/PM) so Joya asks instead of guessing.
 */
object HindiTimeParser {
    private val HINDI_NUM_WORDS = mapOf(
        "ek" to 1, "एक" to 1, "one" to 1,
        "do" to 2, "दो" to 2, "two" to 2,
        "teen" to 3, "तीन" to 3, "three" to 3,
        "char" to 4, "chaar" to 4, "चार" to 4, "four" to 4,
        "paanch" to 5, "panch" to 5, "पाँच" to 5, "पांच" to 5, "five" to 5,
        "chhe" to 6, "chhah" to 6, "che" to 6, "छह" to 6, "छः" to 6, "six" to 6,
        "saat" to 7, "sat" to 7, "सात" to 7, "seven" to 7,
        "aath" to 8, "ath" to 8, "आठ" to 8, "eight" to 8,
        "nau" to 9, "no" to 9, "नौ" to 9, "nine" to 9,
        "das" to 10, "दस" to 10, "ten" to 10,
        "gyarah" to 11, "ग्यारह" to 11, "eleven" to 11,
        "barah" to 12, "बारह" to 12, "twelve" to 12
    )

    private fun normalizeDigits(input: String): String = buildString(input.length) {
        for (ch in input) {
            if (ch in '०'..'९') append(('0' + (ch - '०')))
            else append(ch)
        }
    }

    fun parseVoiceTime(raw: String): ParsedVoiceTime {
        val text = normalizeDigits(raw).trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) {
            return ParsedVoiceTime(
                isAmbiguous = true,
                clarificationQuestionHindi = "कितने बजे का अलार्म लगाना है? सुबह या शाम भी बताइए।"
            )
        }

        val isMorning = listOf("सुबह", "subah", "morning", "am", "a.m.", "savere", "सवेरे").any { text.contains(it) }
        val isAfternoon = listOf("दोपहर", "dopahar", "afternoon").any { text.contains(it) }
        val isEvening = listOf("शाम", "sham", "shaam", "evening").any { text.contains(it) }
        val isNight = listOf("रात", "raat", "rat", "night", "pm", "p.m.").any { text.contains(it) }

        val hasHalf = text.contains("साढ़े") || text.contains("sadhe") || text.contains("sade") || text.contains("half")
        val hasQuarterPast = text.contains("सवा") || text.contains("sawa") || text.contains("sava")
        val hasQuarterTo = text.contains("पौने") || text.contains("paune") || text.contains("pone")

        // 1. Try HH:MM pattern first
        val colonMatch = Regex("(\\d{1,2}):(\\d{2})").find(text)
        var rawHour: Int? = colonMatch?.groupValues?.get(1)?.toIntOrNull()
        var minute = colonMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0

        // 2. Try standalone digit hour
        if (rawHour == null) {
            val digitMatch = Regex("(\\d{1,2})").find(text)
            rawHour = digitMatch?.groupValues?.get(1)?.toIntOrNull()
        }

        // 3. Try Hindi/English number words
        if (rawHour == null) {
            for ((word, value) in HINDI_NUM_WORDS) {
                if (Regex("(^|\\s)${Regex.escape(word)}(\\s|$)").containsMatchIn(text) || text.contains(word)) {
                    rawHour = value
                    break
                }
            }
        }

        if (rawHour == null || rawHour !in 0..23) {
            return ParsedVoiceTime(
                isAmbiguous = true,
                clarificationQuestionHindi = "समय साफ समझ नहीं आया। कृपया बताइए, सुबह या शाम के कितने बजे?"
            )
        }

        if (colonMatch == null) {
            when {
                hasHalf -> minute = 30
                hasQuarterPast -> minute = 15
                hasQuarterTo -> {
                    minute = 45
                    rawHour = if (rawHour == 1) 12 else (rawHour - 1).coerceAtLeast(0)
                }
            }
        }

        val explicitPeriod = isMorning || isAfternoon || isEvening || isNight
        if (rawHour in 1..12 && !explicitPeriod) {
            return ParsedVoiceTime(
                isAmbiguous = true,
                clarificationQuestionHindi = "क्या आप सुबह $rawHour बजे कहना चाहते हैं या शाम/रात के $rawHour बजे?"
            )
        }

        val hour24 = when {
            rawHour > 12 -> rawHour
            isMorning -> if (rawHour == 12) 0 else rawHour
            isAfternoon || isEvening || isNight -> if (rawHour == 12) 12 else rawHour + 12
            else -> rawHour
        }
        val safeMinute = minute.coerceIn(0, 59)
        return ParsedVoiceTime(
            hour24 = hour24.coerceIn(0, 23),
            minute = safeMinute,
            displayHindi = IstTimeHelper.formatHindiLabel(hour24.coerceIn(0, 23), safeMinute),
            isAmbiguous = false
        )
    }
}
