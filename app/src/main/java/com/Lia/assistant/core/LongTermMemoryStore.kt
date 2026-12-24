package com.Lia.assistant.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

enum class MemoryCategory(val displayName: String) {
    PREFERENCE("Preference"),
    PROJECT("Project"),
    FACT("Personal Fact"),
    NOTE("Note");

    companion object {
        fun fromStored(raw: String?): MemoryCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NOTE
    }
}

data class MemoryEntry(
    val id: String,
    val content: String,
    val category: MemoryCategory,
    val createdAtMs: Long
)

/**
 * Persistent searchable long-term memory bank stored locally on device.
 * Pure Kotlin helpers allow fast JVM unit testing without Android Context.
 */
object LongTermMemoryStore {
    private const val PREFS_NAME = "joya_core_prefs"
    private const val KEY_MEMORIES = "long_term_memories_json"
    private const val MAX_ENTRIES = 120

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): List<MemoryEntry> =
        parseList(prefs(context).getString(KEY_MEMORIES, "").orEmpty())

    fun add(
        context: Context,
        content: String,
        category: MemoryCategory,
        nowMs: Long = System.currentTimeMillis()
    ): List<MemoryEntry> {
        val clean = content.trim()
        if (clean.isEmpty()) return load(context)
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString().take(10),
            content = clean.take(280),
            category = category,
            createdAtMs = nowMs
        )
        val updated = (listOf(entry) + load(context)).take(MAX_ENTRIES)
        prefs(context).edit().putString(KEY_MEMORIES, serialize(updated)).apply()
        return updated
    }

    fun delete(context: Context, id: String): List<MemoryEntry> {
        val updated = load(context).filterNot { it.id == id }
        prefs(context).edit().putString(KEY_MEMORIES, serialize(updated)).apply()
        return updated
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_MEMORIES).apply()
    }

    fun search(entries: List<MemoryEntry>, query: String): List<MemoryEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return entries
        return entries.filter { entry ->
            entry.content.lowercase(Locale.ROOT).contains(q) ||
                entry.category.displayName.lowercase(Locale.ROOT).contains(q)
        }
    }

    fun buildPromptContext(entries: List<MemoryEntry>, maxChars: Int = 600): String {
        if (entries.isEmpty()) return ""
        val sb = StringBuilder("Long-term user memory (use silently when relevant):\n")
        for (entry in entries) {
            val line = "- [${entry.category.displayName}] ${entry.content}\n"
            if (sb.length + line.length > maxChars) break
            sb.append(line)
        }
        return sb.toString().trim()
    }

    fun serialize(entries: List<MemoryEntry>): String {
        val arr = JSONArray()
        entries.take(MAX_ENTRIES).forEach { entry ->
            arr.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("content", entry.content)
                    .put("category", entry.category.name)
                    .put("created_at_ms", entry.createdAtMs)
            )
        }
        return arr.toString()
    }

    fun parseList(rawJson: String): List<MemoryEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val text = o.optString("content").trim()
                    if (text.isEmpty()) continue
                    add(
                        MemoryEntry(
                            id = o.optString("id").ifBlank { "mem_$i" },
                            content = text,
                            category = MemoryCategory.fromStored(o.optString("category")),
                            createdAtMs = o.optLong("created_at_ms", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
