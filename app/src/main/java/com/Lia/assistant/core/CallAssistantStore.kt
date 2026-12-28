package com.Lia.assistant.core

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import android.telecom.TelecomManager
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

data class CallAssistantConfig(
    val answerForMeEnabled: Boolean = false,
    val answerMaxMinutes: Int = 20, // 10 to 20 min
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 6,
    val seniorCallMode: Boolean = false,
    val driveHandsFreeOnly: Boolean = false,
    val childSafeOnlyAllowed: Boolean = false,
    val vipCallers: List<String> = emptyList(),
    val officeCallers: List<String> = emptyList(),
    val childAllowedCallers: List<String> = emptyList(),
    val lastDialedNumber: String = "",
    val lastDialedName: String = ""
)

data class CallLaterEntry(
    val id: String,
    val name: String,
    val number: String,
    val note: String,
    val createdAtMs: Long
)

data class CallReportEntry(
    val id: String,
    val callerName: String,
    val number: String,
    val isHiddenNumber: Boolean,
    val timestampMs: Long,
    val durationSeconds: Int,
    val summary: String,
    val actionItem: String,
    val needsAction: Boolean,
    val isUrgent: Boolean,
    val isRead: Boolean = false,
    val recordingConsented: Boolean = false
)

/**
 * Pure-Kotlin logic, local storage, and safe Android Intent helpers for Jitendra ji's
 * Call Features Suite (calling, answering, history/reports, scam defense, VIP night rules,
 * callback-later queue, and honest Answer-For-Me mode).
 */
object CallAssistantStore {
    const val EMERGENCY_NUMBER_INDIA = "112"
    const val MAX_CONSECUTIVE_RETRIES = 3
    private const val MAX_REPORTS = 40
    private const val MAX_CALL_LATER = 30

    private val SCAM_WORDS = listOf(
        "otp", "ओटीपी", "pin", "पिन", "password", "पासवर्ड", "cvv", "सीवीवी",
        "bank", "बैंक", "upi", "यूपीआई", "account block", "खाता बंद", "kyc",
        "lottery", "लॉटरी", "refund", "police", "पुलिस", "arrest", "गिरफ़्तार",
        "गिरफ्तार", "urgent", "तुरंत पैसे", "पैसे भेजो"
    )

    private val PRESSURE_WORDS = listOf(
        "अभी के अभी", "तुरंत करो", "वरना", "डर", "धमकी", "court", "कोर्ट",
        "legal action", "right now", "don't tell anyone", "किसी को मत बताना"
    )

    fun buildAnswerForMeGreetingHindi(userName: String = "जितेंद्र"): String =
        "मैं $userName की असिस्टेंट हूँ, वे अभी बात नहीं कर सकते। आप अपनी बात मुझे बता सकते हैं।"

    fun buildAnswerForMeClosingHindi(): String =
        "मैं आपका संदेश पहुँचा दूँगी, धन्यवाद।"

    fun isInternationalNumber(number: String): Boolean {
        val clean = number.replace(Regex("[\\s\\-()]"), "")
        if (clean.startsWith("+")) return !clean.startsWith("+91")
        if (clean.startsWith("00")) return !clean.startsWith("0091")
        return false
    }

    fun isRepeatCallLimitReached(attempts: Int): Boolean = attempts >= MAX_CONSECUTIVE_RETRIES

    fun detectCallScamWarningsHindi(text: String): List<String> {
        val lower = text.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return emptyList()
        return buildList {
            if (SCAM_WORDS.any { lower.contains(it) }) {
                add("चेतावनी: पैसे, OTP, PIN या बैंक की जानकारी माँगने वाली कॉल ठगी हो सकती है — असली बैंक या पुलिस फ़ोन पर ऐसा नहीं माँगते।")
            }
            if (PRESSURE_WORDS.any { lower.contains(it) }) {
                add("सावधान: सामने वाला जल्दबाज़ी करवा रहा है या डरा रहा है — बिना जाँचे कोई काम न करें और कॉल काट दें।")
            }
        }
    }

    fun isInNightQuietWindow(hourIst: Int, startHour: Int = 23, endHour: Int = 6): Boolean {
        val h = hourIst.coerceIn(0, 23)
        return if (startHour > endHour) {
            h >= startHour || h < endHour
        } else {
            h in startHour until endHour
        }
    }

    fun shouldInterruptDuringQuietHour(
        callerName: String,
        vipList: List<String>,
        isEmergency: Boolean,
        hourIst: Int,
        startHour: Int = 23,
        endHour: Int = 6
    ): Boolean {
        if (isEmergency) return true
        val isVip = vipList.any { it.equals(callerName.trim(), ignoreCase = true) }
        if (isVip) return true
        return !isInNightQuietWindow(hourIst, startHour, endHour)
    }

    fun formatDurationHindi(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        if (safe < 60) return "$safe सेकंड"
        val mins = safe / 60
        val rem = safe % 60
        return if (rem == 0) "$mins मिनट" else "$mins मिनट $rem सेकंड"
    }

    fun buildCompactReportHindi(report: CallReportEntry): String {
        val who = if (report.isHiddenNumber) "नंबर छिपा था" else report.callerName.ifBlank { report.number.ifBlank { "अनजान नंबर" } }
        val topStatus = if (report.needsAction || report.isUrgent) {
            "अभी ध्यान देना ज़रूरी है।"
        } else {
            "अभी तुरंत कुछ करने की ज़रूरत नहीं है।"
        }
        val actLine = if (report.actionItem.isNotBlank()) " काम: ${report.actionItem}।" else ""
        val sumLine = if (report.summary.isNotBlank()) " बात: ${report.summary}।" else ""
        return "$topStatus $who (${formatDurationHindi(report.durationSeconds)})।$sumLine$actLine"
    }

    fun loadConfig(context: Context): CallAssistantConfig {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.CALL_ASSISTANT_CONFIG_JSON, "{}")
        return runCatching {
            val o = JSONObject(raw)
            CallAssistantConfig(
                answerForMeEnabled = o.optBoolean("answer_for_me", false),
                answerMaxMinutes = o.optInt("answer_max_min", 20).coerceIn(10, 20),
                quietStartHour = o.optInt("quiet_start", 23).coerceIn(0, 23),
                quietEndHour = o.optInt("quiet_end", 6).coerceIn(0, 23),
                seniorCallMode = o.optBoolean("senior_mode", false),
                driveHandsFreeOnly = o.optBoolean("drive_mode", false),
                childSafeOnlyAllowed = o.optBoolean("child_safe", false),
                vipCallers = jsonToList(o.optJSONArray("vip")),
                officeCallers = jsonToList(o.optJSONArray("office")),
                childAllowedCallers = jsonToList(o.optJSONArray("child_allowed")),
                lastDialedNumber = o.optString("last_num", ""),
                lastDialedName = o.optString("last_name", "")
            )
        }.getOrDefault(CallAssistantConfig())
    }

    fun saveConfig(context: Context, cfg: CallAssistantConfig) {
        val o = JSONObject()
            .put("answer_for_me", cfg.answerForMeEnabled)
            .put("answer_max_min", cfg.answerMaxMinutes.coerceIn(10, 20))
            .put("quiet_start", cfg.quietStartHour)
            .put("quiet_end", cfg.quietEndHour)
            .put("senior_mode", cfg.seniorCallMode)
            .put("drive_mode", cfg.driveHandsFreeOnly)
            .put("child_safe", cfg.childSafeOnlyAllowed)
            .put("vip", JSONArray(cfg.vipCallers))
            .put("office", JSONArray(cfg.officeCallers))
            .put("child_allowed", JSONArray(cfg.childAllowedCallers))
            .put("last_num", cfg.lastDialedNumber)
            .put("last_name", cfg.lastDialedName)
        NovaPreferences.putString(context, NovaPreferences.Keys.CALL_ASSISTANT_CONFIG_JSON, o.toString())
    }

    fun recordLastDialed(context: Context, name: String, number: String) {
        val cur = loadConfig(context)
        saveConfig(context, cur.copy(lastDialedName = name, lastDialedNumber = number))
    }

    fun loadCallLater(context: Context): List<CallLaterEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.CALL_LATER_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CallLaterEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name", ""),
                            number = o.optString("number", ""),
                            note = o.optString("note", ""),
                            createdAtMs = o.optLong("ts", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addCallLater(context: Context, name: String, number: String, note: String): List<CallLaterEntry> {
        val next = (listOf(CallLaterEntry(UUID.randomUUID().toString(), name.trim(), number.trim(), note.trim(), System.currentTimeMillis())) + loadCallLater(context)).take(MAX_CALL_LATER)
        saveCallLater(context, next)
        return next
    }

    fun removeCallLater(context: Context, idOrName: String): List<CallLaterEntry> {
        val next = loadCallLater(context).filterNot { it.id == idOrName || it.name.equals(idOrName.trim(), true) }
        saveCallLater(context, next)
        return next
    }

    private fun saveCallLater(context: Context, items: List<CallLaterEntry>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("number", it.number).put("note", it.note).put("ts", it.createdAtMs))
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.CALL_LATER_JSON, arr.toString())
    }

    fun loadReports(context: Context): List<CallReportEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.CALL_REPORTS_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        CallReportEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            callerName = o.optString("name", ""),
                            number = o.optString("num", ""),
                            isHiddenNumber = o.optBoolean("hidden", false),
                            timestampMs = o.optLong("ts", 0L),
                            durationSeconds = o.optInt("dur", 0),
                            summary = o.optString("sum", ""),
                            actionItem = o.optString("act", ""),
                            needsAction = o.optBoolean("needs_act", false),
                            isUrgent = o.optBoolean("urgent", false),
                            isRead = o.optBoolean("read", false),
                            recordingConsented = o.optBoolean("rec_ok", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addReport(context: Context, entry: CallReportEntry): List<CallReportEntry> {
        val next = (listOf(entry) + loadReports(context)).take(MAX_REPORTS)
        saveReports(context, next)
        return next
    }

    fun markAllReportsRead(context: Context): List<CallReportEntry> {
        val next = loadReports(context).map { it.copy(isRead = true) }
        saveReports(context, next)
        return next
    }

    fun clearReports(context: Context) {
        NovaPreferences.putString(context, NovaPreferences.Keys.CALL_REPORTS_JSON, "[]")
    }

    private fun saveReports(context: Context, items: List<CallReportEntry>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.callerName)
                    .put("num", it.number)
                    .put("hidden", it.isHiddenNumber)
                    .put("ts", it.timestampMs)
                    .put("dur", it.durationSeconds)
                    .put("sum", it.summary)
                    .put("act", it.actionItem)
                    .put("needs_act", it.needsAction)
                    .put("urgent", it.isUrgent)
                    .put("read", it.isRead)
                    .put("rec_ok", it.recordingConsented)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.CALL_REPORTS_JSON, arr.toString())
    }

    fun adjustCallAudio(context: Context, action: String): Pair<Boolean, String> {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return false to "ऑडियो नियंत्रण उपलब्ध नहीं है।"
        return runCatching {
            when (action.lowercase(Locale.ROOT)) {
                "speaker_on" -> {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = true
                    true to "स्पीकर चालू कर दिया है।"
                }
                "speaker_off" -> {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = false
                    true to "स्पीकर बंद कर दिया है।"
                }
                "mute" -> {
                    am.isMicrophoneMute = true
                    true to "माइक म्यूट कर दिया है।"
                }
                "unmute" -> {
                    am.isMicrophoneMute = false
                    true to "माइक अनम्यूट कर दिया है।"
                }
                "volume_up" -> {
                    am.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    true to "कॉल की आवाज़ बढ़ा दी है।"
                }
                "volume_down" -> {
                    am.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    true to "कॉल की आवाज़ कम कर दी है।"
                }
                else -> false to "यह ऑडियो आदेश समझ नहीं आया।"
            }
        }.getOrElse { false to "Android ने यह कॉल ऑडियो बदलाव रोक दिया।" }
    }

    fun openCallSystemScreen(context: Context, screen: String, title: String = "", notes: String = ""): Boolean {
        val intent = when (screen.lowercase(Locale.ROOT)) {
            "call_settings" -> Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS)
            "ringtone" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "call_log" -> Intent(Intent.ACTION_DIAL)
            "wifi_calling" -> Intent("android.settings.WIFI_CALLING_SETTINGS")
            "calendar_reminder" -> Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, title.ifBlank { "कॉल रिमाइंडर" })
                putExtra(CalendarContract.Events.DESCRIPTION, notes)
            }
            else -> Intent(Intent.ACTION_DIAL)
        }
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.applicationContext.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.applicationContext.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }
    }

    fun getBatteryWarningHindi(context: Context): String? = runCatching {
        val bm = context.getSystemService(android.os.BatteryManager::class.java) ?: return@runCatching null
        val pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (pct in 1..15) "चेतावनी: बैटरी सिर्फ़ $pct% बची है, इसलिए बात छोटी रखें।" else null
    }.getOrNull()

    fun getNightCallWarningHindi(
        hourIst: Int,
        callerName: String,
        vipList: List<String>,
        startHour: Int = 23,
        endHour: Int = 6
    ): String? {
        if (!isInNightQuietWindow(hourIst, startHour, endHour)) return null
        if (vipList.any { it.equals(callerName.trim(), ignoreCase = true) }) return null
        return "अभी सोने का समय ($startHour:00–0$endHour:00) है। क्या सच में $callerName को कॉल लगाऊँ?"
    }

    fun buildCallApologySmsHindi(userName: String = "जितेंद्र"): String =
        "माफ़ कीजिए, ग़लती से कॉल लग गई थी। — $userName"

    private fun jsonToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }
}
