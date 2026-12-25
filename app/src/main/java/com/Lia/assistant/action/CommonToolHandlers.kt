package com.Lia.assistant.action

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.Lia.assistant.core.FrequentCallersStore
import com.Lia.assistant.core.HindiTimeParser
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.JoyaAlarmScheduler
import com.Lia.assistant.core.JoyaAlarmType
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.voice.ZoyaGlowController
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Shared handlers usable in both Direct and Play flavors for IST clock, AlarmManager voice alarms,
 * automatic frequent-callers Favorites, and launching Google Search.
 */
object CommonToolHandlers {
    fun getCurrentTime(): JSONObject = IstTimeHelper.currentIstJson()

    fun setVoiceAlarm(context: Context, args: JSONObject): JSONObject {
        val phrase = args.optString("time_phrase").trim()
        val hasExplicitHour = args.has("hour_24") && !args.isNull("hour_24")
        val parsed = if (hasExplicitHour) {
            val h = args.optInt("hour_24", -1)
            val m = args.optInt("minute", 0)
            if (h in 0..23 && m in 0..59) {
                com.Lia.assistant.core.ParsedVoiceTime(
                    hour24 = h,
                    minute = m,
                    displayHindi = IstTimeHelper.formatHindiLabel(h, m),
                    isAmbiguous = false
                )
            } else {
                HindiTimeParser.parseVoiceTime(phrase)
            }
        } else {
            HindiTimeParser.parseVoiceTime(phrase)
        }

        if (!parsed.isValid) {
            return JSONObject()
                .put("result", "clarification_required")
                .put("question_hindi", parsed.clarificationQuestionHindi)
        }

        val triggerMs = JoyaAlarmScheduler.schedule(
            context = context,
            type = JoyaAlarmType.VOICE_ALARM,
            hour24 = parsed.hour24,
            minute = parsed.minute,
            spokenLabel = parsed.displayHindi
        )
        NovaPreferences.putBoolean(context, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, true)
        NovaPreferences.putInt(context, NovaPreferences.Keys.CUSTOM_ALARM_HOUR, parsed.hour24)
        NovaPreferences.putInt(context, NovaPreferences.Keys.CUSTOM_ALARM_MINUTE, parsed.minute)
        NovaPreferences.putString(context, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, parsed.displayHindi)
        ZoyaGlowController.triggerAlert("alarm_reminder", parsed.displayHindi.take(20), holdMs = 3_500L)

        return JSONObject()
            .put("result", "alarm_scheduled")
            .put("hour_24", parsed.hour24)
            .put("minute", parsed.minute)
            .put("display_hindi", parsed.displayHindi)
            .put("trigger_epoch_ms", triggerMs)
            .put("confirmation_hindi", "ठीक है, ${parsed.displayHindi} उठा दूँगा।")
    }

    fun cancelVoiceAlarm(context: Context): JSONObject {
        JoyaAlarmScheduler.cancel(context, JoyaAlarmType.VOICE_ALARM)
        NovaPreferences.putBoolean(context, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
        NovaPreferences.putString(context, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, "")
        return JSONObject()
            .put("result", "alarm_cancelled")
            .put("confirmation_hindi", "ठीक है, अलार्म हटा दिया गया है।")
    }

    fun getFrequentCallers(context: Context): JSONObject {
        val favorites = FrequentCallersStore.getFavorites(context)
        return JSONObject()
            .put("result", "ok")
            .put("count", favorites.size)
            .put("favorites", FrequentCallersStore.toJsonArray(favorites))
    }

    fun openGoogleSearch(context: Context, args: JSONObject): JSONObject {
        val query = args.optString("query").trim()
        if (query.isEmpty()) {
            return JSONObject().put("error", "missing_query")
        }
        val encoded = URLEncoder.encode(query, Charsets.UTF_8.name())
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.applicationContext.startActivity(intent)
            true
        }.getOrDefault(false)
        return JSONObject()
            .put("result", if (opened) "google_search_opened" else "browser_unavailable")
            .put("query", query)
            .put("url", "https://www.google.com/search?q=$encoded")
    }
}
