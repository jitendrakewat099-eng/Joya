package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject

data class DisconnectEvent(
    val timestampMs: Long,
    val dateKeyIst: String,
    val networkType: String, // "Wi-Fi", "Mobile Data", "Offline", "Other"
    val recoveryMs: Long,
    val reason: String
)

/**
 * Tracks network disconnect counts, recovery latency, and network transport locally on device
 * so "आज कितनी बार कटा" returns real numbers plus a practical fix suggestion.
 */
object ConnectionLogStore {
    const val MAX_EVENTS = 40

    fun appendEvent(
        existing: List<DisconnectEvent>,
        event: DisconnectEvent
    ): List<DisconnectEvent> =
        (listOf(event) + existing).take(MAX_EVENTS)

    fun record(
        context: Context,
        networkType: String,
        recoveryMs: Long,
        reason: String
    ) {
        val today = IstTimeHelper.currentIstJson().optString("date_iso", "")
        val event = DisconnectEvent(
            timestampMs = System.currentTimeMillis(),
            dateKeyIst = today,
            networkType = networkType.ifBlank { "Unknown" }.take(20),
            recoveryMs = recoveryMs.coerceAtLeast(0L),
            reason = reason.take(60)
        )
        val updated = appendEvent(load(context), event)
        save(context, updated)
    }

    fun countForDate(events: List<DisconnectEvent>, dateKeyIst: String): Int =
        events.count { dateKeyIst.isNotEmpty() && it.dateKeyIst == dateKeyIst }

    fun buildTodayReportHindi(events: List<DisconnectEvent>, dateKeyIst: String): String {
        val todayEvents = events.filter { dateKeyIst.isNotEmpty() && it.dateKeyIst == dateKeyIst }
        if (todayEvents.isEmpty()) return "आज एक भी बार कनेक्शन नहीं कटा।"
        val avgSec = (todayEvents.map { it.recoveryMs }.average() / 1_000.0)
        val topNetwork = todayEvents.groupingBy { it.networkType }.eachCount().maxByOrNull { it.value }?.key
        val suggestion = when (topNetwork) {
            "Wi-Fi" -> "वाई-फ़ाई बार-बार कट रहा है — राउटर के पास जाएँ या मोबाइल डेटा पर आज़माएँ।"
            "Mobile Data" -> "मोबाइल सिग्नल कमज़ोर लग रहा है — बेहतर नेटवर्क वाली जगह या वाई-फ़ाई चुनें।"
            "Offline" -> "इंटरनेट कई बार बंद रहा — एयरप्लेन मोड या डेटा सेटिंग जाँचें।"
            else -> ""
        }
        val avgText = if (avgSec > 0.1) " (औसत वापसी: ${String.format(java.util.Locale.US, "%.1f", avgSec)} सेकंड)" else ""
        return "आज कनेक्शन ${todayEvents.size} बार कटा$avgText। $suggestion".trim()
    }

    fun load(context: Context): List<DisconnectEvent> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.CONNECTION_LOG_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        DisconnectEvent(
                            timestampMs = obj.optLong("t", 0L),
                            dateKeyIst = obj.optString("d", ""),
                            networkType = obj.optString("n", "Unknown"),
                            recoveryMs = obj.optLong("r", 0L),
                            reason = obj.optString("e", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clear(context: Context) {
        NovaPreferences.putString(context, NovaPreferences.Keys.CONNECTION_LOG_JSON, "[]")
    }

    private fun save(context: Context, events: List<DisconnectEvent>) {
        val arr = JSONArray()
        events.take(MAX_EVENTS).forEach { e ->
            arr.put(
                JSONObject()
                    .put("t", e.timestampMs)
                    .put("d", e.dateKeyIst)
                    .put("n", e.networkType)
                    .put("r", e.recoveryMs)
                    .put("e", e.reason)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.CONNECTION_LOG_JSON, arr.toString())
    }
}
