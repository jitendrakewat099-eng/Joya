package com.Lia.assistant.core

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

data class UniversalAppControlConfig(
    val silentReadOnly: Boolean = false,           // "चुपचाप पढ़ो"
    val requireReadCommand: Boolean = true,        // Don't speak private messages until "पढ़ो"
    val stayOnCurrentApp: Boolean = true,          // Ask before jumping to another app
    val mutedNotificationApps: Set<String> = emptySet()
)

data class AppRoutineEntry(
    val id: String,
    val nameHindi: String,
    val targetApp: String,
    val stepsSummary: String,
    val requiresConfirmBeforeSend: Boolean = true
)

data class TaskAppSuggestion(
    val appLabel: String,
    val packageName: String,
    val askHindi: String
)

/**
 * Pure-Kotlin safety guard, intent router, routine store, and rate limiter for
 * Jitendra ji's Universal App Control rules (Play-safe; Accessibility remains Direct-only).
 */
object UniversalAppControlStore {
    const val MAX_LIKES_PER_HOUR = 15
    const val MAX_FOLLOWS_PER_HOUR = 10
    const val MAX_MESSAGES_PER_5MIN = 10

    private val actionTimestamps = mutableMapOf<String, MutableList<Long>>()

    private val SENSITIVE_SCREEN_MARKERS = listOf(
        "otp", "ओटीपी", "one-time password", "password", "पासवर्ड", "pin", "पिन",
        "cvv", "card number", "debit card", "credit card", "upi pin", "netbanking",
        "two-factor", "2-step", "2fa", "verification code", "sign in", "log in",
        "लॉगिन", "सत्यापन", "captcha", "i'm not a robot", "security check",
        "allow access", "allow camera", "allow microphone", "allow location", "allow this app",
        "only this time", "don't allow", "while using the app", "अनुमति", "बैंक"
    )

    private val UNSAFE_MESSAGE_MARKERS = listOf(
        "otp", "ओटीपी", "password", "पासवर्ड", "pin", "cvv", "bank block", "खाता बंद",
        "urgent transfer", "पैसे भेजो", "bit.ly", "tinyurl", "threat", "धमकी",
        "blackmail", "ब्लैकमेल", "nude", "leak", "गाली"
    )

    fun inferLikelyAppForTask(taskPhrase: String): TaskAppSuggestion {
        val q = taskPhrase.trim().lowercase(Locale.ROOT)
        return when {
            q.contains("फ़ोटो भेजो") || q.contains("फोटो भेजो") || q.contains("संदेश") || q.contains("मैसेज") || q.contains("चैट") ->
                TaskAppSuggestion("WhatsApp", "com.whatsapp", "क्या मैं WhatsApp खोलूँ?")
            q.contains("स्टोरी") || q.contains("रील") || q.contains("पोस्ट") || q.contains("लाइक") ->
                TaskAppSuggestion("Instagram", "com.instagram.android", "क्या मैं Instagram खोलूँ?")
            q.contains("वीडियो") || q.contains("यूट्यूब") || q.contains("youtube") ->
                TaskAppSuggestion("YouTube", "com.google.android.youtube", "क्या मैं YouTube खोलूँ?")
            q.contains("गाना") || q.contains("संगीत") || q.contains("song") || q.contains("music") ->
                TaskAppSuggestion("Spotify / YouTube Music", "com.spotify.music", "क्या मैं संगीत ऐप खोलूँ?")
            q.contains("ईमेल") || q.contains("मेल") || q.contains("email") ->
                TaskAppSuggestion("Gmail", "com.google.android.gm", "क्या मैं Gmail खोलूँ?")
            q.contains("नक़्शा") || q.contains("रास्ता") || q.contains("मंज़िल") || q.contains("map") ->
                TaskAppSuggestion("Google Maps", "com.google.android.apps.maps", "क्या मैं Google Maps खोलूँ?")
            q.contains("कैब") || q.contains("टैक्सी") || q.contains("cab") || q.contains("uber") || q.contains("ola") ->
                TaskAppSuggestion("Uber / Ola", "com.ubercab", "क्या मैं कैब ऐप खोलूँ? बुकिंग से पहले दाम और समय बताऊँगी।")
            q.contains("खाना") || q.contains("ऑर्डर") || q.contains("food") || q.contains("swiggy") || q.contains("zomato") ->
                TaskAppSuggestion("Swiggy / Zomato", "in.swiggy.android", "क्या मैं खाने वाला ऐप खोलूँ? भुगतान से पहले रुककर पूछूँगी।")
            q.contains("टेलीग्राम") || q.contains("telegram") ->
                TaskAppSuggestion("Telegram", "org.telegram.messenger", "क्या मैं Telegram खोलूँ?")
            q.contains("फ़ेसबुक") || q.contains("फेसबुक") || q.contains("facebook") ->
                TaskAppSuggestion("Facebook", "com.facebook.katana", "क्या मैं Facebook खोलूँ?")
            q.contains("स्नैप") || q.contains("snapchat") ->
                TaskAppSuggestion("Snapchat", "com.snapchat.android", "क्या मैं Snapchat खोलूँ?")
            else -> TaskAppSuggestion("Play Store / Chrome", "com.android.vending", "आप किस ऐप में यह काम करना चाहते हैं?")
        }
    }

    fun isSensitiveScreenText(screenText: String): Boolean {
        val lower = screenText.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return false
        return SENSITIVE_SCREEN_MARKERS.any { lower.contains(it) }
    }

    fun detectUnsafeMessageHindi(messageText: String): String? {
        val lower = messageText.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        if (UNSAFE_MESSAGE_MARKERS.any { lower.contains(it) }) {
            return "चेतावनी: यह संदेश धोखे, लिंक, OTP/पैसे या परेशानी वाला लग रहा है — इसका जवाब न दें और पहले जाँचें।"
        }
        return null
    }

    @Synchronized
    fun canPerformBulkAction(actionKey: String, nowMs: Long = System.currentTimeMillis()): Pair<Boolean, String> {
        val (windowMs, maxCount, labelHindi) = when (actionKey.lowercase(Locale.ROOT)) {
            "like" -> Triple(3_600_000L, MAX_LIKES_PER_HOUR, "लाइक")
            "follow" -> Triple(3_600_000L, MAX_FOLLOWS_PER_HOUR, "फ़ॉलो")
            "message" -> Triple(300_000L, MAX_MESSAGES_PER_5MIN, "संदेश")
            else -> Triple(300_000L, 12, "काम")
        }
        val list = actionTimestamps.getOrPut(actionKey.lowercase(Locale.ROOT)) { mutableListOf() }
        list.removeAll { nowMs - it > windowMs }
        if (list.size >= maxCount) {
            return false to "सुरक्षा के लिए अभी और ज़्यादा $labelHindi एक साथ नहीं करूँगी — नहीं तो ऐप खाता रोक सकता है।"
        }
        list.add(nowMs)
        return true to ""
    }

    fun resetRateLimitsForTest() {
        synchronized(this) { actionTimestamps.clear() }
    }

    fun loadConfig(context: Context): UniversalAppControlConfig {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.UNIVERSAL_APP_CONTROL_CONFIG_JSON, "{}")
        return runCatching {
            val o = JSONObject(raw)
            UniversalAppControlConfig(
                silentReadOnly = o.optBoolean("silent_read", false),
                requireReadCommand = o.optBoolean("require_read_cmd", true),
                stayOnCurrentApp = o.optBoolean("stay_on_app", true),
                mutedNotificationApps = jsonToSet(o.optJSONArray("muted_apps"))
            )
        }.getOrDefault(UniversalAppControlConfig())
    }

    fun saveConfig(context: Context, cfg: UniversalAppControlConfig) {
        val o = JSONObject()
            .put("silent_read", cfg.silentReadOnly)
            .put("require_read_cmd", cfg.requireReadCommand)
            .put("stay_on_app", cfg.stayOnCurrentApp)
            .put("muted_apps", JSONArray(cfg.mutedNotificationApps.toList()))
        NovaPreferences.putString(context, NovaPreferences.Keys.UNIVERSAL_APP_CONTROL_CONFIG_JSON, o.toString())
    }

    fun loadRoutines(context: Context): List<AppRoutineEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.UNIVERSAL_ROUTINES_JSON, "[]")
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AppRoutineEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            nameHindi = o.optString("name", ""),
                            targetApp = o.optString("app", ""),
                            stepsSummary = o.optString("steps", ""),
                            requiresConfirmBeforeSend = o.optBoolean("confirm", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        return if (parsed.isNotEmpty()) parsed else listOf(
            AppRoutineEntry("default_morning_stories", "सुबह की स्टोरियाँ देखो", "Instagram", "स्टोरी खोलकर एक-एक आगे बढ़ाओ; लाइक/जवाब पर पूछो", true)
        )
    }

    fun saveRoutine(context: Context, nameHindi: String, targetApp: String, stepsSummary: String): List<AppRoutineEntry> {
        val next = (listOf(
            AppRoutineEntry(UUID.randomUUID().toString(), nameHindi.trim(), targetApp.trim(), stepsSummary.trim(), true)
        ) + loadRoutines(context)).take(20)
        persistRoutines(context, next)
        return next
    }

    fun removeRoutine(context: Context, idOrName: String): List<AppRoutineEntry> {
        val next = loadRoutines(context).filterNot { it.id == idOrName || it.nameHindi.equals(idOrName.trim(), true) }
        persistRoutines(context, next)
        return next
    }

    private fun persistRoutines(context: Context, list: List<AppRoutineEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.nameHindi)
                    .put("app", it.targetApp)
                    .put("steps", it.stepsSummary)
                    .put("confirm", it.requiresConfirmBeforeSend)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.UNIVERSAL_ROUTINES_JSON, arr.toString())
    }

    fun isMusicPlayingNow(context: Context): Boolean = runCatching {
        context.getSystemService(AudioManager::class.java)?.isMusicActive == true
    }.getOrDefault(false)

    fun openEmailDraft(context: Context, recipient: String, subject: String, body: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:${Uri.encode(recipient.trim())}")
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openMapsDestination(context: Context, destination: String): Boolean {
        val uri = Uri.parse("geo:0,0?q=${URLEncoder.encode(destination.trim(), Charsets.UTF_8.name())}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun jsonToSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        return buildSet {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }
}
