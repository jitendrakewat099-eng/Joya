package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import java.util.Locale

/**
 * Persists explicit user "ऐसा मत करो" / preference rules locally so Joya remembers
 * boundaries across sessions and never overrides user choices.
 */
object UserDoNotRulesStore {
    const val MAX_RULES = 20

    fun addRule(existing: List<String>, rawRule: String): List<String> {
        val clean = rawRule.trim().take(120)
        if (clean.length < 3) return existing
        val norm = clean.lowercase(Locale.ROOT)
        if (existing.any { it.lowercase(Locale.ROOT) == norm }) return existing
        return (listOf(clean) + existing).take(MAX_RULES)
    }

    fun removeRule(existing: List<String>, rule: String): List<String> {
        val norm = rule.trim().lowercase(Locale.ROOT)
        return existing.filterNot { it.trim().lowercase(Locale.ROOT) == norm }
    }

    fun buildPromptBlock(rules: List<String>): String? {
        if (rules.isEmpty()) return null
        return buildString {
            append("User personal boundaries (\"ऐसा मत करो\" rules — ALWAYS respect):\n")
            rules.forEach { append("- ").append(it).append('\n') }
        }.trim()
    }

    fun save(context: Context, rule: String): List<String> {
        val updated = addRule(load(context), rule)
        saveList(context, updated)
        return updated
    }

    fun delete(context: Context, rule: String): List<String> {
        val updated = removeRule(load(context), rule)
        saveList(context, updated)
        return updated
    }

    fun load(context: Context): List<String> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.USER_DO_NOT_RULES_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i).trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveList(context: Context, list: List<String>) {
        val arr = JSONArray()
        list.take(MAX_RULES).forEach { arr.put(it) }
        NovaPreferences.putString(context, NovaPreferences.Keys.USER_DO_NOT_RULES_JSON, arr.toString())
    }
}
