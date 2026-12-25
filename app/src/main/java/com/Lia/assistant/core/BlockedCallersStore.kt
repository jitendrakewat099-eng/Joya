package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class BlockedCaller(
    val number: String,
    val label: String,
    val blockedAtMs: Long,
    val reason: String
)

/**
 * Manages blocked callers and detects repeat unknown incoming calls
 * (e.g. >= 3 calls in 10 minutes from an unsaved, non-favorite number).
 * Saved contacts and Favorites are NEVER auto-blocked without explicit user confirmation.
 */
object BlockedCallersStore {
    const val REPEAT_CALL_THRESHOLD = 3
    const val REPEAT_WINDOW_MS = 10 * 60_000L

    private val lock = Any()
    private val recentRings = HashMap<String, MutableList<Long>>()

    fun normalizeNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else digits
    }

    fun isBlocked(context: Context, number: String): Boolean {
        val norm = normalizeNumber(number)
        if (norm.isEmpty()) return false
        return getBlocked(context).any { normalizeNumber(it.number) == norm }
    }

    fun recordIncomingRingAndShouldAutoBlock(
        number: String,
        isSavedContact: Boolean,
        isFavorite: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isSavedContact || isFavorite) return false
        val norm = normalizeNumber(number)
        if (norm.isEmpty()) return false
        synchronized(lock) {
            val times = recentRings.getOrPut(norm) { mutableListOf() }
            times.removeAll { (nowMs - it) > REPEAT_WINDOW_MS }
            times.add(nowMs)
            return times.size >= REPEAT_CALL_THRESHOLD
        }
    }

    fun clearRingHistoryForTests() {
        synchronized(lock) { recentRings.clear() }
    }

    fun block(
        context: Context,
        number: String,
        label: String = "",
        reason: String = "manual",
        nowMs: Long = System.currentTimeMillis()
    ) {
        val cleanNum = number.trim()
        val norm = normalizeNumber(cleanNum)
        if (norm.isEmpty()) return
        val existing = getBlocked(context).toMutableList()
        if (existing.any { normalizeNumber(it.number) == norm }) return
        existing.add(0, BlockedCaller(cleanNum, label.trim().ifBlank { cleanNum }, nowMs, reason))
        save(context, existing)
    }

    fun unblock(context: Context, number: String) {
        val norm = normalizeNumber(number)
        val filtered = getBlocked(context).filterNot {
            normalizeNumber(it.number) == norm ||
                it.number.trim().lowercase(Locale.ROOT) == number.trim().lowercase(Locale.ROOT)
        }
        save(context, filtered)
    }

    fun getBlocked(context: Context): List<BlockedCaller> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.BLOCKED_CALLERS_JSON, "")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val num = o.optString("number").trim()
                    if (num.isNotEmpty()) {
                        add(
                            BlockedCaller(
                                number = num,
                                label = o.optString("label").ifBlank { num },
                                blockedAtMs = o.optLong("blocked_ms", 0L),
                                reason = o.optString("reason", "manual")
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun toJsonArray(items: List<BlockedCaller>): JSONArray = JSONArray().apply {
        items.forEach {
            put(
                JSONObject()
                    .put("number", it.number)
                    .put("label", it.label)
                    .put("reason", it.reason)
            )
        }
    }

    private fun save(context: Context, items: List<BlockedCaller>) {
        val arr = JSONArray().apply {
            items.forEach {
                put(
                    JSONObject()
                        .put("number", it.number)
                        .put("label", it.label)
                        .put("blocked_ms", it.blockedAtMs)
                        .put("reason", it.reason)
                )
            }
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.BLOCKED_CALLERS_JSON, arr.toString())
    }
}
