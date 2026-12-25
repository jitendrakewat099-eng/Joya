package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class CustomCommand(
    val phrase: String,
    val actionType: String, // "app", "url", "maps", "call"
    val target: String
)

/**
 * Local user-defined phrase shortcuts (e.g. "घर चलो" -> Maps destination, or "न्यूज़ खोलो" -> URL/app).
 * Stored privately in SharedPreferences with zero external upload.
 */
object CustomCommandStore {
    private const val MAX_COMMANDS = 25

    fun normalizePhrase(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[।,!.?\"']+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun load(context: Context): List<CustomCommand> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.CUSTOM_COMMANDS_JSON, "[]")
        return fromJson(raw)
    }

    fun save(context: Context, list: List<CustomCommand>) {
        NovaPreferences.putString(
            context,
            NovaPreferences.Keys.CUSTOM_COMMANDS_JSON,
            toJson(list.take(MAX_COMMANDS))
        )
    }

    fun upsert(context: Context, command: CustomCommand): List<CustomCommand> {
        val cleanPhrase = command.phrase.trim()
        val cleanTarget = command.target.trim()
        val cleanType = normalizeActionType(command.actionType)
        if (cleanPhrase.isEmpty() || cleanTarget.isEmpty()) return load(context)

        val norm = normalizePhrase(cleanPhrase)
        val updated = buildList {
            add(CustomCommand(cleanPhrase, cleanType, cleanTarget))
            load(context).forEach { existing ->
                if (normalizePhrase(existing.phrase) != norm) {
                    add(existing)
                }
            }
        }.take(MAX_COMMANDS)
        save(context, updated)
        return updated
    }

    fun remove(context: Context, phrase: String): List<CustomCommand> {
        val norm = normalizePhrase(phrase)
        val updated = load(context).filterNot { normalizePhrase(it.phrase) == norm }
        save(context, updated)
        return updated
    }

    fun match(rawSpoken: String, commands: List<CustomCommand>): CustomCommand? {
        val spoken = normalizePhrase(rawSpoken)
        if (spoken.isEmpty()) return null
        return commands.firstOrNull { cmd ->
            val p = normalizePhrase(cmd.phrase)
            p.isNotEmpty() && (spoken == p || spoken.contains(p))
        }
    }

    fun normalizeActionType(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
        "app", "open_app" -> "app"
        "url", "web", "link", "website" -> "url"
        "maps", "map", "navigation", "navigate" -> "maps"
        "call", "phone", "dial" -> "call"
        else -> "app"
    }

    fun toJson(list: List<CustomCommand>): String {
        val arr = JSONArray()
        list.forEach { cmd ->
            arr.put(
                JSONObject()
                    .put("phrase", cmd.phrase)
                    .put("action_type", cmd.actionType)
                    .put("target", cmd.target)
            )
        }
        return arr.toString()
    }

    fun fromJson(raw: String): List<CustomCommand> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val phrase = obj.optString("phrase").trim()
                    val target = obj.optString("target").trim()
                    val type = normalizeActionType(obj.optString("action_type", "app"))
                    if (phrase.isNotEmpty() && target.isNotEmpty()) {
                        add(CustomCommand(phrase, type, target))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
