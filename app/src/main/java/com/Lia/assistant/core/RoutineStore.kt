package com.Lia.assistant.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class RoutineEntry(
    val id: String,
    val title: String,
    val scheduleLabel: String,
    val promptText: String,
    val enabled: Boolean,
    val lastRunMs: Long = 0L
)

/**
 * Local routine definitions & live Opening Briefing builder.
 * Every routine triggers a real Chat prompt or briefing when run.
 */
object RoutineStore {
    private const val PREFS_NAME = "joya_core_prefs"
    private const val KEY_ROUTINES = "routines_json"

    private val defaultRoutines = listOf(
        RoutineEntry(
            id = "rt_morning_brief",
            title = "Morning Briefing",
            scheduleLabel = "Daily · 8:00 AM",
            promptText = "Mujhe aaj ka short morning briefing do: focus priorities, time-management tip, aur ek positive line.",
            enabled = true
        ),
        RoutineEntry(
            id = "rt_tech_digest",
            title = "AI & Tech Check-in",
            scheduleLabel = "Daily · 6:00 PM",
            promptText = "Aaj seekhne ke liye ek naya AI ya Android concept simple Hinglish me samjhao.",
            enabled = true
        ),
        RoutineEntry(
            id = "rt_night_wrap",
            title = "Evening Wrap-up",
            scheduleLabel = "Daily · 10:00 PM",
            promptText = "Aaj ke kaam review karne aur kal ke top 3 goals plan karne me madad karo.",
            enabled = false
        )
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): List<RoutineEntry> {
        val raw = prefs(context).getString(KEY_ROUTINES, "").orEmpty()
        if (raw.isBlank()) {
            prefs(context).edit().putString(KEY_ROUTINES, serialize(defaultRoutines)).apply()
            return defaultRoutines
        }
        val parsed = parseList(raw)
        return parsed.ifEmpty { defaultRoutines }
    }

    fun add(
        context: Context,
        title: String,
        scheduleLabel: String,
        promptText: String
    ): List<RoutineEntry> {
        val cleanTitle = title.trim()
        val cleanPrompt = promptText.trim()
        if (cleanTitle.isEmpty() || cleanPrompt.isEmpty()) return load(context)
        val entry = RoutineEntry(
            id = UUID.randomUUID().toString().take(10),
            title = cleanTitle.take(48),
            scheduleLabel = scheduleLabel.trim().ifBlank { "On demand" }.take(32),
            promptText = cleanPrompt.take(300),
            enabled = true
        )
        val updated = listOf(entry) + load(context)
        save(context, updated)
        return updated
    }

    fun toggle(context: Context, id: String, enabled: Boolean): List<RoutineEntry> {
        val updated = load(context).map { if (it.id == id) it.copy(enabled = enabled) else it }
        save(context, updated)
        return updated
    }

    fun markRun(context: Context, id: String, nowMs: Long = System.currentTimeMillis()): List<RoutineEntry> {
        val updated = load(context).map { if (it.id == id) it.copy(lastRunMs = nowMs) else it }
        save(context, updated)
        return updated
    }

    fun delete(context: Context, id: String): List<RoutineEntry> {
        val updated = load(context).filterNot { it.id == id }
        save(context, updated)
        return updated
    }

    private fun save(context: Context, list: List<RoutineEntry>) {
        prefs(context).edit().putString(KEY_ROUTINES, serialize(list)).apply()
    }

    fun buildOpeningBriefing(
        userName: String,
        telemetry: DeviceTelemetrySnapshot,
        lastConversationTitle: String?,
        memoryCount: Int,
        activeRoutineCount: Int,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val dateStr = SimpleDateFormat("EEE, d MMM · h:mm a", Locale.getDefault()).format(Date(nowMs))
        val chargeTag = if (telemetry.isCharging) "charging" else "on battery"
        val lastChatPart = if (!lastConversationTitle.isNullOrBlank()) {
            "Last session: \"$lastConversationTitle\"."
        } else {
            "No previous chat session yet."
        }
        return "$dateStr\n" +
            "Namaste $userName — battery ${telemetry.batteryPercent}% ($chargeTag), ${telemetry.networkLabel} (${telemetry.signalBars}/4 bars), " +
            "RAM ${(telemetry.ramPercent * 100).toInt()}% used.\n" +
            "$lastChatPart $memoryCount saved memories · $activeRoutineCount active routines."
    }

    fun serialize(items: List<RoutineEntry>): String {
        val arr = JSONArray()
        items.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("title", r.title)
                    .put("schedule", r.scheduleLabel)
                    .put("prompt", r.promptText)
                    .put("enabled", r.enabled)
                    .put("last_run_ms", r.lastRunMs)
            )
        }
        return arr.toString()
    }

    fun parseList(rawJson: String): List<RoutineEntry> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    val prompt = o.optString("prompt").trim()
                    if (title.isEmpty() || prompt.isEmpty()) continue
                    add(
                        RoutineEntry(
                            id = o.optString("id").ifBlank { "rt_$i" },
                            title = title,
                            scheduleLabel = o.optString("schedule", "On demand"),
                            promptText = prompt,
                            enabled = o.optBoolean("enabled", true),
                            lastRunMs = o.optLong("last_run_ms", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
