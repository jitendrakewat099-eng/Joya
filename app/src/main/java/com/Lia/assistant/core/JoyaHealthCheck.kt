package com.Lia.assistant.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.VoiceSessionManager
import org.json.JSONArray
import org.json.JSONObject

enum class NetworkQuality(val label: String) {
    GOOD("Good"),
    WEAK("Weak"),
    OFFLINE("Offline")
}

data class HealthSnapshot(
    val timestampMs: Long,
    val micGranted: Boolean,
    val apiKeyPresent: Boolean,
    val networkQuality: NetworkQuality,
    val signalBars: Int,
    val batteryPercent: Int,
    val batteryOptExempt: Boolean,
    val listenerActive: Boolean,
    val issues: List<String>
) {
    val isHealthy: Boolean get() = issues.isEmpty()

    fun summaryHindi(): String = if (issues.isEmpty()) {
        "सब ठीक है · नेटवर्क: ${networkQuality.label} · बैटरी: ${if (batteryPercent >= 0) "$batteryPercent%" else "—"}"
    } else {
        issues.first()
    }

    fun toJson(): JSONObject = JSONObject()
        .put("timestamp_ms", timestampMs)
        .put("mic_granted", micGranted)
        .put("api_key_present", apiKeyPresent)
        .put("network_quality", networkQuality.name)
        .put("signal_bars", signalBars)
        .put("battery_percent", batteryPercent)
        .put("battery_opt_exempt", batteryOptExempt)
        .put("listener_active", listenerActive)
        .put("summary_hindi", summaryHindi())
        .put("issues", JSONArray(issues))
}

data class HealthHistoryEntry(
    val timestampMs: Long,
    val networkQuality: String,
    val batteryPercent: Int,
    val issueCount: Int
)

/**
 * Quiet local self-check diagnostics & bounded network/battery health ring buffer.
 * Zero private data leaves the device.
 */
object JoyaHealthCheck {
    const val MAX_HISTORY = 20

    fun classifyNetwork(online: Boolean, signalBars: Int): NetworkQuality = when {
        !online || signalBars <= 0 -> NetworkQuality.OFFLINE
        signalBars <= 2 -> NetworkQuality.WEAK
        else -> NetworkQuality.GOOD
    }

    fun buildIssues(
        micGranted: Boolean,
        apiKeyPresent: Boolean,
        networkQuality: NetworkQuality,
        batteryPercent: Int,
        batteryOptExempt: Boolean
    ): List<String> = buildList {
        if (!micGranted) add("माइक अनुमति बंद है — बोलने के लिए चालू करें।")
        if (!apiKeyPresent) add("Gemini API key सेट नहीं है — सेटिंग्स में डालें।")
        if (networkQuality == NetworkQuality.OFFLINE) add("इंटरनेट बंद है — ऑफ़लाइन कमांड चलेंगे।")
        else if (networkQuality == NetworkQuality.WEAK) add("नेटवर्क कमज़ोर है — छोटे जवाब दिए जा रहे हैं।")
        if (batteryPercent in 1..15) add("बैटरी कम है ($batteryPercent%) — चार्जर लगा लें।")
        if (!batteryOptExempt) add("बैटरी छूट बंद है — बैकग्राउंड के लिए चालू करें।")
    }

    fun appendHistory(
        existing: List<HealthHistoryEntry>,
        entry: HealthHistoryEntry,
        maxEntries: Int = MAX_HISTORY
    ): List<HealthHistoryEntry> =
        (listOf(entry) + existing).take(maxEntries.coerceAtLeast(1))

    fun runAndRecord(context: Context): HealthSnapshot {
        val ctx = context.applicationContext
        val micGranted = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val apiKeyPresent = ApiKeyStore.hasKey(ctx)
        val online = NetworkResilience.isOnline(ctx)
        val bars = NetworkResilience.signalBars(ctx)
        val netQuality = classifyNetwork(online, bars)

        val bm = ctx.getSystemService(BatteryManager::class.java)
        val batteryPct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            ?.takeIf { it in 0..100 } ?: -1

        val pm = ctx.getSystemService(PowerManager::class.java)
        val optExempt = pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true

        val issues = buildIssues(micGranted, apiKeyPresent, netQuality, batteryPct, optExempt)
        val now = System.currentTimeMillis()
        val snapshot = HealthSnapshot(
            timestampMs = now,
            micGranted = micGranted,
            apiKeyPresent = apiKeyPresent,
            networkQuality = netQuality,
            signalBars = bars,
            batteryPercent = batteryPct,
            batteryOptExempt = optExempt,
            listenerActive = VoiceSessionManager.isActive.value,
            issues = issues
        )

        val updated = appendHistory(
            loadHistory(ctx),
            HealthHistoryEntry(now, netQuality.name, batteryPct, issues.size)
        )
        saveHistory(ctx, updated)
        return snapshot
    }

    fun loadHistory(context: Context): List<HealthHistoryEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.HEALTH_HISTORY_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        HealthHistoryEntry(
                            timestampMs = obj.optLong("t", 0L),
                            networkQuality = obj.optString("n", "UNKNOWN"),
                            batteryPercent = obj.optInt("b", -1),
                            issueCount = obj.optInt("i", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(context: Context, entries: List<HealthHistoryEntry>) {
        val arr = JSONArray()
        entries.take(MAX_HISTORY).forEach { e ->
            arr.put(
                JSONObject()
                    .put("t", e.timestampMs)
                    .put("n", e.networkQuality)
                    .put("b", e.batteryPercent)
                    .put("i", e.issueCount)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.HEALTH_HISTORY_JSON, arr.toString())
    }
}
