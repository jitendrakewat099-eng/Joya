package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject

data class ResponseFeedbackEntry(
    val timestampMs: Long,
    val positive: Boolean,
    val snippet: String
)

/**
 * Stores thumbs-up / thumbs-down feedback locally on device (bounded ring buffer, zero cloud upload).
 */
object ResponseFeedbackStore {
    const val MAX_ENTRIES = 40

    fun record(context: Context, positive: Boolean, replyText: String): List<ResponseFeedbackEntry> {
        val entry = ResponseFeedbackEntry(
            timestampMs = System.currentTimeMillis(),
            positive = positive,
            snippet = replyText.trim().take(80)
        )
        val updated = appendBounded(load(context), entry, MAX_ENTRIES)
        save(context, updated)
        return updated
    }

    fun appendBounded(
        existing: List<ResponseFeedbackEntry>,
        entry: ResponseFeedbackEntry,
        maxEntries: Int = MAX_ENTRIES
    ): List<ResponseFeedbackEntry> =
        (listOf(entry) + existing).take(maxEntries.coerceAtLeast(1))

    fun load(context: Context): List<ResponseFeedbackEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.RESPONSE_FEEDBACK_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        ResponseFeedbackEntry(
                            timestampMs = obj.optLong("t", 0L),
                            positive = obj.optBoolean("p", true),
                            snippet = obj.optString("s", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun counts(context: Context): Pair<Int, Int> {
        val all = load(context)
        val up = all.count { it.positive }
        val down = all.size - up
        return up to down
    }

    private fun save(context: Context, entries: List<ResponseFeedbackEntry>) {
        val arr = JSONArray()
        entries.take(MAX_ENTRIES).forEach { e ->
            arr.put(
                JSONObject()
                    .put("t", e.timestampMs)
                    .put("p", e.positive)
                    .put("s", e.snippet)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.RESPONSE_FEEDBACK_JSON, arr.toString())
    }
}
