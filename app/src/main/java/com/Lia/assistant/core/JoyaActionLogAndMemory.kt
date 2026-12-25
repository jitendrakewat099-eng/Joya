package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class ActionLogEntry(
    val timestampMs: Long,
    val action: String,
    val detail: String
)

data class VoiceCorrectionEntry(
    val wrongText: String,
    val correctText: String
)

data class CachedAnswerEntry(
    val queryKey: String,
    val answer: String,
    val timestampMs: Long
)

/**
 * Private on-device action audit log, learned speech corrections, frequent Q&A cache,
 * and 1-line session reliability summary (uptime & disconnect count).
 */
object JoyaActionLogAndMemory {
    const val MAX_LOGS = 30
    const val MAX_CORRECTIONS = 30
    const val MAX_CACHE = 20

    fun appendActionLog(
        existing: List<ActionLogEntry>,
        action: String,
        detail: String,
        timestampMs: Long = System.currentTimeMillis()
    ): List<ActionLogEntry> =
        (listOf(ActionLogEntry(timestampMs, action.take(40), detail.take(90))) + existing)
            .take(MAX_LOGS)

    fun recordAction(context: Context, action: String, detail: String) {
        val updated = appendActionLog(loadActionLogs(context), action, detail)
        val arr = JSONArray()
        updated.forEach { e ->
            arr.put(JSONObject().put("t", e.timestampMs).put("a", e.action).put("d", e.detail))
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.ACTION_LOG_JSON, arr.toString())
    }

    fun loadActionLogs(context: Context): List<ActionLogEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.ACTION_LOG_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        ActionLogEntry(
                            timestampMs = obj.optLong("t", 0L),
                            action = obj.optString("a", ""),
                            detail = obj.optString("d", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun upsertCorrection(
        existing: List<VoiceCorrectionEntry>,
        wrongText: String,
        correctText: String
    ): List<VoiceCorrectionEntry> {
        val w = wrongText.trim()
        val c = correctText.trim()
        if (w.isEmpty() || c.isEmpty()) return existing
        val normW = w.lowercase(Locale.ROOT)
        return (listOf(VoiceCorrectionEntry(w, c)) + existing.filterNot {
            it.wrongText.lowercase(Locale.ROOT) == normW
        }).take(MAX_CORRECTIONS)
    }

    fun applyCorrections(text: String, corrections: List<VoiceCorrectionEntry>): String {
        var out = text
        corrections.forEach { entry ->
            if (entry.wrongText.isNotBlank() && out.contains(entry.wrongText, ignoreCase = true)) {
                out = out.replace(Regex(Regex.escape(entry.wrongText), RegexOption.IGNORE_CASE), entry.correctText)
            }
        }
        return out
    }

    fun saveCorrection(context: Context, wrongText: String, correctText: String): List<VoiceCorrectionEntry> {
        val updated = upsertCorrection(loadCorrections(context), wrongText, correctText)
        val arr = JSONArray()
        updated.forEach { c -> arr.put(JSONObject().put("w", c.wrongText).put("c", c.correctText)) }
        NovaPreferences.putString(context, NovaPreferences.Keys.VOICE_CORRECTIONS_JSON, arr.toString())
        return updated
    }

    fun loadCorrections(context: Context): List<VoiceCorrectionEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.VOICE_CORRECTIONS_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val w = obj.optString("w").trim()
                    val c = obj.optString("c").trim()
                    if (w.isNotEmpty() && c.isNotEmpty()) add(VoiceCorrectionEntry(w, c))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun putCachedAnswer(
        existing: List<CachedAnswerEntry>,
        query: String,
        answer: String,
        timestampMs: Long = System.currentTimeMillis()
    ): List<CachedAnswerEntry> {
        val key = VoiceControlIntentParser.normalize(query)
        val cleanAns = answer.trim().take(240)
        if (key.length < 3 || cleanAns.isEmpty()) return existing
        return (listOf(CachedAnswerEntry(key, cleanAns, timestampMs)) + existing.filterNot {
            it.queryKey == key
        }).take(MAX_CACHE)
    }

    fun findCachedAnswer(existing: List<CachedAnswerEntry>, query: String): String? {
        val key = VoiceControlIntentParser.normalize(query)
        if (key.length < 3) return null
        return existing.firstOrNull { it.queryKey == key }?.answer
    }

    fun cacheAnswer(context: Context, query: String, answer: String) {
        val updated = putCachedAnswer(loadCache(context), query, answer)
        val arr = JSONArray()
        updated.forEach { e ->
            arr.put(JSONObject().put("q", e.queryKey).put("a", e.answer).put("t", e.timestampMs))
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.QA_CACHE_JSON, arr.toString())
    }

    fun lookupCachedAnswer(context: Context, query: String): String? =
        findCachedAnswer(loadCache(context), query)

    fun loadCache(context: Context): List<CachedAnswerEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.QA_CACHE_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val q = obj.optString("q")
                    val a = obj.optString("a")
                    if (q.isNotBlank() && a.isNotBlank()) add(CachedAnswerEntry(q, a, obj.optLong("t", 0L)))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun formatSessionHealthLine(durationMs: Long, disconnectCount: Int, isActive: Boolean): String {
        val totalMins = (durationMs / 60_000L).coerceAtLeast(0L)
        val stateWord = if (isActive) "चालू" else "बंद"
        return "स्टेटस: $stateWord · समय: ${totalMins} मि · कनेक्शन टूटा: ${disconnectCount} बार"
    }

    fun clearAllLocalRecords(context: Context) {
        NovaPreferences.putString(context, NovaPreferences.Keys.ACTION_LOG_JSON, "[]")
        NovaPreferences.putString(context, NovaPreferences.Keys.VOICE_CORRECTIONS_JSON, "[]")
        NovaPreferences.putString(context, NovaPreferences.Keys.QA_CACHE_JSON, "[]")
        NovaPreferences.putString(context, NovaPreferences.Keys.RESPONSE_FEEDBACK_JSON, "[]")
    }
}
