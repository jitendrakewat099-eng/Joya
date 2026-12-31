package com.Lia.assistant.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/**
 * L2 DMAE Worldbook entry with keyword matching, priority ordering, and lifecycle updates.
 * Pure Kotlin helpers allow fast JVM unit testing without Android Context.
 */
data class WorldbookEntry(
    val id: String,
    val keyword: String,
    val fact: String,
    val category: String = "Fact",
    val priority: Int = 5,
    val updatedAtMs: Long = 0L
)

/**
 * Layered memory system complementing [LongTermMemoryStore]:
 * - L0: immediate in-memory session history (handled by ChatScreen / ConversationMemory).
 * - L1: rolling short-term context summary persisted on device.
 * - L2: long-term DMAE Worldbook entries with keyword triggers & priority lifecycle rules.
 */
object LayeredMemoryStore {
    private const val PREFS_NAME = "joya_layered_memory"
    private const val KEY_L1_SUMMARY = "l1_short_term_summary"
    private const val KEY_WORLDBOOK = "l2_worldbook_json"
    private const val MAX_ENTRIES = 100
    const val MAX_L1_CHARS = 600

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadL1(context: Context): String =
        prefs(context).getString(KEY_L1_SUMMARY, "").orEmpty()

    fun saveL1(context: Context, summary: String) {
        prefs(context).edit()
            .putString(KEY_L1_SUMMARY, trimL1Summary(summary, MAX_L1_CHARS))
            .apply()
    }

    fun appendL1Turn(context: Context, userText: String, assistantText: String) {
        val current = loadL1(context)
        val snippet = buildString {
            val u = userText.replace(Regex("\\s+"), " ").trim().take(80)
            val a = assistantText.replace(Regex("\\s+"), " ").trim().take(100)
            if (u.isNotEmpty()) append("U: ").append(u)
            if (a.isNotEmpty()) {
                if (isNotEmpty()) append(" | ")
                append("A: ").append(a)
            }
        }
        if (snippet.isEmpty()) return
        val combined = if (current.isBlank()) snippet else "$current\n$snippet"
        saveL1(context, combined)
    }

    fun loadEntries(context: Context): List<WorldbookEntry> =
        parseEntries(prefs(context).getString(KEY_WORLDBOOK, "").orEmpty())

    fun upsertEntry(
        context: Context,
        keyword: String,
        fact: String,
        category: String = "Fact",
        priority: Int = 5,
        nowMs: Long = System.currentTimeMillis()
    ): List<WorldbookEntry> {
        val updated = upsertEntry(loadEntries(context), keyword, fact, category, priority, nowMs)
        saveEntries(context, updated)
        return updated
    }

    fun removeEntry(context: Context, id: String): List<WorldbookEntry> {
        val updated = removeEntry(loadEntries(context), id)
        saveEntries(context, updated)
        return updated
    }

    fun saveEntries(context: Context, entries: List<WorldbookEntry>) {
        prefs(context).edit()
            .putString(KEY_WORLDBOOK, serializeEntries(entries))
            .apply()
    }

    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }

    // --- Pure Kotlin helpers (JVM testable) ---

    /**
     * Updates an existing Worldbook entry when the normalized keyword matches
     * so outdated facts are refreshed instead of duplicated.
     */
    fun upsertEntry(
        entries: List<WorldbookEntry>,
        keyword: String,
        fact: String,
        category: String = "Fact",
        priority: Int = 5,
        nowMs: Long = System.currentTimeMillis()
    ): List<WorldbookEntry> {
        val cleanKeyword = keyword.trim().take(48)
        val cleanFact = fact.trim().take(260)
        if (cleanKeyword.isEmpty() || cleanFact.isEmpty()) return entries
        val cleanCategory = category.trim().ifBlank { "Fact" }.take(24)
        val clampedPriority = priority.coerceIn(1, 10)

        val existing = entries.firstOrNull {
            it.keyword.equals(cleanKeyword, ignoreCase = true)
        }
        val nextList = if (existing != null) {
            val refreshed = existing.copy(
                keyword = cleanKeyword,
                fact = cleanFact,
                category = cleanCategory,
                priority = clampedPriority,
                updatedAtMs = nowMs
            )
            listOf(refreshed) + entries.filterNot { it.id == existing.id }
        } else {
            val created = WorldbookEntry(
                id = UUID.randomUUID().toString().take(10),
                keyword = cleanKeyword,
                fact = cleanFact,
                category = cleanCategory,
                priority = clampedPriority,
                updatedAtMs = nowMs
            )
            listOf(created) + entries
        }
        return nextList.take(MAX_ENTRIES)
    }

    fun removeEntry(entries: List<WorldbookEntry>, id: String): List<WorldbookEntry> =
        entries.filterNot { it.id == id }

    /**
     * Ranks Worldbook entries by keyword hit in [query], then priority, then recency.
     * Falls back to highest-priority core entries when no keyword matches directly.
     */
    fun matchRelevantEntries(
        entries: List<WorldbookEntry>,
        query: String,
        maxItems: Int = 6
    ): List<WorldbookEntry> {
        if (entries.isEmpty() || maxItems <= 0) return emptyList()
        val q = query.trim().lowercase(Locale.ROOT)
        return entries
            .sortedWith(
                compareByDescending<WorldbookEntry> { entry ->
                    val kw = entry.keyword.lowercase(Locale.ROOT)
                    if (q.isNotEmpty() && kw.isNotEmpty() && q.contains(kw)) 1 else 0
                }
                    .thenByDescending { it.priority }
                    .thenByDescending { it.updatedAtMs }
            )
            .take(maxItems)
    }

    fun trimL1Summary(raw: String, maxChars: Int = MAX_L1_CHARS): String {
        val clean = raw.trim()
        if (clean.length <= maxChars) return clean
        val tail = clean.takeLast(maxChars)
        val firstNewline = tail.indexOf('\n')
        return if (firstNewline in 1 until (tail.length - 20)) {
            tail.substring(firstNewline + 1).trim()
        } else {
            tail.trim()
        }
    }

    fun buildPromptContext(
        l1Summary: String,
        entries: List<WorldbookEntry>,
        query: String = "",
        maxWorldbookItems: Int = 6
    ): String {
        val sections = mutableListOf<String>()
        val cleanL1 = trimL1Summary(l1Summary, MAX_L1_CHARS)
        if (cleanL1.isNotEmpty()) {
            sections += "L1 short-term rolling context:\n$cleanL1"
        }
        val relevant = matchRelevantEntries(entries, query, maxWorldbookItems)
        if (relevant.isNotEmpty()) {
            val sb = StringBuilder("L2 DMAE Worldbook (weave naturally without sounding robotic; prefer newer updated facts):\n")
            relevant.forEach { entry ->
                sb.append("- [").append(entry.category).append(" | ").append(entry.keyword)
                    .append(" | p").append(entry.priority).append("] ")
                    .append(entry.fact).append('\n')
            }
            sections += sb.toString().trim()
        }
        return sections.joinToString("\n\n")
    }

    fun serializeEntries(entries: List<WorldbookEntry>): String {
        val arr = JSONArray()
        entries.take(MAX_ENTRIES).forEach { entry ->
            arr.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("keyword", entry.keyword)
                    .put("fact", entry.fact)
                    .put("category", entry.category)
                    .put("priority", entry.priority)
                    .put("updated_at_ms", entry.updatedAtMs)
            )
        }
        return arr.toString()
    }

    fun parseEntries(rawJson: String): List<WorldbookEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val keyword = o.optString("keyword").trim()
                    val fact = o.optString("fact").trim()
                    if (keyword.isEmpty() || fact.isEmpty()) continue
                    add(
                        WorldbookEntry(
                            id = o.optString("id").ifBlank { "wb_$i" },
                            keyword = keyword,
                            fact = fact,
                            category = o.optString("category").ifBlank { "Fact" },
                            priority = o.optInt("priority", 5).coerceIn(1, 10),
                            updatedAtMs = o.optLong("updated_at_ms", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
