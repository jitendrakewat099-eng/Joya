package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class FrequentCaller(
    val name: String,
    val number: String,
    val callCount: Int,
    val lastCalledMs: Long
)

/**
 * Tracks frequently called contacts locally and automatically promotes anyone
 * called >= 2 times into the user's "पसंदीदा" (Favorites) list.
 */
object FrequentCallersStore {
    const val FAVORITE_THRESHOLD = 2
    private const val MAX_ENTRIES = 40

    fun recordCall(
        context: Context,
        name: String,
        number: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cleanNum = number.trim()
        val cleanName = name.trim().ifBlank { cleanNum }
        if (cleanNum.isEmpty() && cleanName.isEmpty()) return

        val existing = loadAll(context).toMutableList()
        val idx = existing.indexOfFirst { sameCaller(it, cleanName, cleanNum) }
        if (idx >= 0) {
            val prev = existing[idx]
            existing[idx] = prev.copy(
                name = cleanName.ifBlank { prev.name },
                number = cleanNum.ifBlank { prev.number },
                callCount = prev.callCount + 1,
                lastCalledMs = nowMs
            )
        } else {
            existing.add(FrequentCaller(cleanName, cleanNum, 1, nowMs))
        }
        saveAll(context, existing.sortedByDescending { it.callCount * 1000L + (it.lastCalledMs / 1000_000L) }.take(MAX_ENTRIES))
    }

    fun getFavorites(context: Context): List<FrequentCaller> =
        loadAll(context)
            .filter { it.callCount >= FAVORITE_THRESHOLD }
            .sortedByDescending { it.callCount }

    fun removeFavorite(context: Context, numberOrName: String) {
        val target = numberOrName.trim().lowercase(Locale.ROOT)
        val filtered = loadAll(context).filterNot {
            it.number.trim().lowercase(Locale.ROOT) == target ||
                it.name.trim().lowercase(Locale.ROOT) == target
        }
        saveAll(context, filtered)
    }

    fun loadAll(context: Context): List<FrequentCaller> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.FREQUENT_CALLERS_JSON, "")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    val num = o.optString("number").trim()
                    val count = o.optInt("count", 0)
                    val last = o.optLong("last_ms", 0L)
                    if ((name.isNotEmpty() || num.isNotEmpty()) && count > 0) {
                        add(FrequentCaller(name, num, count, last))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toJsonArray(items: List<FrequentCaller>): JSONArray = JSONArray().apply {
        items.forEach {
            put(
                JSONObject()
                    .put("name", it.name)
                    .put("number", it.number)
                    .put("call_count", it.callCount)
            )
        }
    }

    private fun saveAll(context: Context, items: List<FrequentCaller>) {
        val arr = JSONArray().apply {
            items.forEach {
                put(
                    JSONObject()
                        .put("name", it.name)
                        .put("number", it.number)
                        .put("count", it.callCount)
                        .put("last_ms", it.lastCalledMs)
                )
            }
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.FREQUENT_CALLERS_JSON, arr.toString())
    }

    private fun sameCaller(existing: FrequentCaller, name: String, number: String): Boolean {
        val exDigits = existing.number.filter { it.isDigit() }
        val inDigits = number.filter { it.isDigit() }
        if (exDigits.isNotEmpty() && inDigits.isNotEmpty()) {
            return exDigits.takeLast(10) == inDigits.takeLast(10)
        }
        return existing.name.equals(name, ignoreCase = true)
    }

    /** Pure-Kotlin promotion filter for unit tests. */
    internal fun filterFavorites(entries: List<FrequentCaller>): List<FrequentCaller> =
        entries.filter { it.callCount >= FAVORITE_THRESHOLD }.sortedByDescending { it.callCount }
}
