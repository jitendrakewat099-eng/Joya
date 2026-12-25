package com.Lia.assistant.core

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlin.math.min

enum class NetworkLevel(val labelHindi: String) {
    GOOD("अच्छा"),
    OK("ठीक"),
    WEAK("कमज़ोर"),
    OFFLINE("ऑफ़लाइन")
}

data class NetworkSnapshot(
    val level: NetworkLevel,
    val typeHindi: String,
    val networkName: String,
    val latencyMs: Long,
    val packetLossPercent: Int,
    val downstreamKbps: Int,
    val upstreamKbps: Int,
    val signalDbm: Int,
    val signalDropRatePerMin: Double,
    val isDropRiskHigh: Boolean,
    val isMetered: Boolean,
    val isRoaming: Boolean,
    val isDataSaverActive: Boolean,
    val isPotentiallyUnsecuredWifi: Boolean,
    val todayDataMb: Double,
    val oneLineSummaryHindi: String,
    val warningsHindi: List<String>
)

data class NetworkControlConfig(
    val wifiOnlyForHeavyTasks: Boolean = true,
    val lightVoiceOnDataSaver: Boolean = true,
    val askBeforeRoamingData: Boolean = true,
    val failoverAfter3sEnabled: Boolean = true,
    val voiceOnlyMode: Boolean = false
)

data class SignalSpotEntry(
    val id: String,
    val placeName: String,
    val isWeakSpot: Boolean,
    val note: String = "",
    val dropCount: Int = 0
)

data class OfflineCommandEntry(
    val id: String,
    val commandText: String,
    val createdAtMs: Long
)

data class NetworkCachedAnswerEntry(
    val key: String,
    val answerText: String,
    val category: String,
    val savedAtMs: Long
)

data class FastShortcutEntry(
    val id: String,
    val nameHindi: String,
    val steps: List<String>,
    val stopBeforePayment: Boolean = true,
    val lastStoppedStepIndex: Int = 0
)

/**
 * Separate network telemetry, smart failover/retry policy, offline cache/queue,
 * data-usage tracker, fast shortcuts, and phone settings/media launcher for Joya.
 * Zero extra restricted permissions required — fully Play-safe.
 */
object NetworkMonitorStore {
    const val SAMPLE_INTERVAL_MS = 5_000L
    const val FAILOVER_TIMEOUT_MS = 3_000L
    const val MAX_RETRY_ATTEMPTS = 5
    const val PACKET_LOSS_PREPARE_SWITCH_PCT = 15
    const val SIGNAL_DROP_WARN_DBM_PER_MIN = 8.0

    private val probeResults = ArrayDeque<Boolean>() // true = ok, false = lost
    private val signalHistory = ArrayDeque<Pair<Long, Int>>() // (timestampMs, dBm)
    private val sentIdempotencyKeys = LinkedHashSet<String>()
    private val routeLatenciesMs = mutableMapOf<String, Long>()
    private val recentIssueEvents = ArrayDeque<String>()

    val OFFLINE_CAPABLE_TASKS_HINDI = listOf(
        "समय और तारीख़ देखना",
        "बैटरी और स्टोरेज की जाँच",
        "टॉर्च, आवाज़, साइलेंट और डू-नॉट-डिस्टर्ब बदलना",
        "अलार्म लगाना या बंद करना",
        "फ़ोन कॉल लगाना और 112 आपातकाल",
        "सहेजे गए खरीदारी और खर्च देखना",
        "इंस्टॉल किए ऐप और सेटिंग स्क्रीन खोलना",
        "पुराने सेव जवाब पढ़ना और ऑफ़लाइन संदेश लिखकर रखना"
    )

    // --- Pure classification & math helpers (unit-testable) ---

    fun classifyNetworkLevel(
        connected: Boolean,
        latencyMs: Long,
        packetLossPercent: Int,
        downstreamKbps: Int
    ): NetworkLevel {
        if (!connected) return NetworkLevel.OFFLINE
        return when {
            packetLossPercent >= 20 || latencyMs >= 700L || (downstreamKbps in 1..499) -> NetworkLevel.WEAK
            packetLossPercent >= 6 || latencyMs >= 250L || (downstreamKbps in 500..2999) -> NetworkLevel.OK
            else -> NetworkLevel.GOOD
        }
    }

    fun computePacketLossPercent(results: List<Boolean>): Int {
        if (results.isEmpty()) return 0
        val lost = results.count { !it }
        return ((lost * 100.0) / results.size).toInt().coerceIn(0, 100)
    }

    fun computeSignalDropRatePerMin(samples: List<Pair<Long, Int>>): Double {
        if (samples.size < 2) return 0.0
        val first = samples.first()
        val last = samples.last()
        val dtMin = (last.first - first.first) / 60_000.0
        if (dtMin <= 0.0) return 0.0
        val drop = (first.second - last.second).toDouble() // positive means signal dropped (e.g. -65 to -85 => +20 dBm drop)
        return if (drop > 0) drop / dtMin else 0.0
    }

    fun shouldPrepareSwitch(packetLossPercent: Int, dropRatePerMin: Double): Boolean =
        packetLossPercent >= PACKET_LOSS_PREPARE_SWITCH_PCT || dropRatePerMin >= SIGNAL_DROP_WARN_DBM_PER_MIN

    fun shouldUseDualPath(level: NetworkLevel, packetLossPercent: Int): Boolean =
        level == NetworkLevel.WEAK || packetLossPercent >= 12

    fun computeBackoffMs(attempt: Int, baseMs: Long = 1_000L, maxMs: Long = 30_000L): Long {
        if (attempt <= 0) return baseMs
        val shift = min(attempt, 5)
        return min(baseMs * (1L shl shift), maxMs)
    }

    fun shouldGiveUpRetry(attempt: Int): Boolean = attempt >= MAX_RETRY_ATTEMPTS

    @Synchronized
    fun tryRegisterIdempotencyKey(key: String): Boolean {
        val clean = key.trim()
        if (clean.isEmpty()) return true
        if (sentIdempotencyKeys.contains(clean)) return false
        sentIdempotencyKeys.add(clean)
        if (sentIdempotencyKeys.size > 100) {
            val first = sentIdempotencyKeys.iterator().next()
            sentIdempotencyKeys.remove(first)
        }
        return true
    }

    @Synchronized
    fun recordRouteLatency(routeName: String, latencyMs: Long) {
        if (routeName.isBlank()) return
        val prev = routeLatenciesMs[routeName]
        routeLatenciesMs[routeName] = if (prev == null) latencyMs else ((prev * 2 + latencyMs) / 3)
    }

    @Synchronized
    fun preferredRouteOrder(candidates: List<String>): List<String> =
        candidates.sortedBy { routeLatenciesMs[it] ?: Long.MAX_VALUE }

    fun chunkPayload(text: String, maxChunkChars: Int = 180): List<String> {
        if (text.isEmpty() || maxChunkChars <= 0) return emptyList()
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            out.add(text.substring(i, min(i + maxChunkChars, text.length)))
            i += maxChunkChars
        }
        return out
    }

    fun missingChunkIndices(totalChunks: Int, ackedIndices: Set<Int>): List<Int> =
        (0 until totalChunks).filterNot { it in ackedIndices }

    fun formatStalenessHindi(category: String, savedAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val ageMin = ((nowMs - savedAtMs).coerceAtLeast(0L) / 60_000L)
        val label = when {
            ageMin < 2 -> "अभी की ताज़ा जानकारी"
            ageMin < 60 -> "$ageMin मिनट पुरानी जानकारी"
            ageMin < 1440 -> "${ageMin / 60} घंटे पुरानी जानकारी"
            else -> "${ageMin / 1440} दिन पुरानी जानकारी"
        }
        return if (category.contains("मौसम") || category.contains("weather", true) ||
            category.contains("ख़बर") || category.contains("news", true)
        ) {
            "ध्यान दें: यह $label है।"
        } else {
            label
        }
    }

    fun diagnoseRecurringIssueHindi(events: List<String>): String {
        if (events.isEmpty()) return "अभी कोई बार-बार आने वाली नेटवर्क समस्या नहीं दिखी।"
        val lower = events.joinToString(" ").lowercase(Locale.ROOT)
        return when {
            lower.contains("packet") || lower.contains("loss") ->
                "कारण: पैकेट बीच में खो रहे हैं (भीड़ या कमज़ोर टावर)। सुझाव: खुली जगह पर जाएँ या Wi-Fi से डेटा पर बदलकर देखें।"
            lower.contains("roam") ->
                "कारण: रोमिंग नेटवर्क धीमा है। सुझाव: उपलब्ध हो तो भरोसेमंद Wi-Fi इस्तेमाल करें।"
            lower.contains("drop") || lower.contains("weak") ->
                "कारण: सिग्नल लगातार गिर रहा है। सुझाव: घर/दफ़्तर के बेहतर कोने में जाएँ या Airplane Mode 5 सेकंड के लिए चालू-बंद करें।"
            else ->
                "कारण: सर्वर से जवाब आने में देरी हो रही है। सुझाव: थोड़ी देर इंतज़ार करें या नेटवर्क बदलकर कोशिश करें।"
        }
    }

    @Synchronized
    fun resetRuntimeMetricsForTest() {
        probeResults.clear()
        signalHistory.clear()
        sentIdempotencyKeys.clear()
        routeLatenciesMs.clear()
        recentIssueEvents.clear()
    }

    // --- Live Android Network Sampling ---

    fun sampleNow(context: Context, measureLatency: Boolean = true): NetworkSnapshot {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val connected = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        val typeHindi = when {
            !connected -> "ऑफ़लाइन"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "वाई-फ़ाई"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ईथरनेट"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> detectCellularGenerationLabel(caps)
            else -> "नेटवर्क"
        }
        val downstream = caps?.linkDownstreamBandwidthKbps ?: 0
        val upstream = caps?.linkUpstreamBandwidthKbps ?: 0
        val isMetered = caps?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) } ?: false
        val isRoaming = caps?.let { !it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING) } ?: false
        val isDataSaver = cm?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        val isUnsecuredWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true &&
            (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
        val signalDbm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps != null) {
            caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED } ?: 0
        } else 0

        val latencyMs = if (connected && measureLatency) measureTcpLatencyMs() else -1L
        val probeOk = connected && (!measureLatency || latencyMs in 1..2_999L)
        val (lossPct, dropRate) = synchronized(this) {
            if (connected || !measureLatency) {
                probeResults.addLast(probeOk)
                while (probeResults.size > 20) probeResults.removeFirst()
            }
            if (signalDbm != 0) {
                signalHistory.addLast(SystemClock.elapsedRealtime() to signalDbm)
                while (signalHistory.size > 12) signalHistory.removeFirst()
            }
            computePacketLossPercent(probeResults.toList()) to computeSignalDropRatePerMin(signalHistory.toList())
        }

        val level = classifyNetworkLevel(connected, if (latencyMs < 0) 0L else latencyMs, lossPct, downstream)
        val dropRisk = shouldPrepareSwitch(lossPct, dropRate)
        val warnings = mutableListOf<String>()
        if (isUnsecuredWifi) warnings.add("यह वाई-फ़ाई खुला या असुरक्षित/कैप्टिव पोर्टल लग रहा है — निजी काम से पहले जाँच लें।")
        if (isRoaming) warnings.add("आप रोमिंग में हैं — डेटा खर्च होने से पहले पुष्टि करें।")
        if (dropRisk) warnings.add("सिग्नल गिरने या पैकेट खोने की दर बढ़ी है — दूसरा कनेक्शन तैयार रख रही हूँ।")
        if (level == NetworkLevel.WEAK) {
            synchronized(this) {
                recentIssueEvents.addLast("weak packet loss=$lossPct drop=$dropRate")
                while (recentIssueEvents.size > 20) recentIssueEvents.removeFirst()
            }
        }
        val todayMb = getTodayDataUsageMb(context)
        val networkName = if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
            "वाई-फ़ाई (नाम पढ़ने के लिए Location अनुमति चाहिए)"
        } else typeHindi

        val summary = buildOneLineSummaryHindi(level, typeHindi, latencyMs, lossPct, isRoaming, isUnsecuredWifi)

        if (connected) {
            recordHourlyQuality(context, typeHindi, level)
        }

        return NetworkSnapshot(
            level = level,
            typeHindi = typeHindi,
            networkName = networkName,
            latencyMs = latencyMs,
            packetLossPercent = lossPct,
            downstreamKbps = downstream,
            upstreamKbps = upstream,
            signalDbm = signalDbm,
            signalDropRatePerMin = dropRate,
            isDropRiskHigh = dropRisk,
            isMetered = isMetered,
            isRoaming = isRoaming,
            isDataSaverActive = isDataSaver,
            isPotentiallyUnsecuredWifi = isUnsecuredWifi,
            todayDataMb = todayMb,
            oneLineSummaryHindi = summary,
            warningsHindi = warnings
        )
    }

    private fun detectCellularGenerationLabel(caps: NetworkCapabilities): String = when {
        caps.linkDownstreamBandwidthKbps >= 50_000 -> "5G"
        caps.linkDownstreamBandwidthKbps >= 2_500 -> "4G"
        caps.linkDownstreamBandwidthKbps > 0 -> "3G / धीमा डेटा"
        else -> "मोबाइल डेटा"
    }

    private fun measureTcpLatencyMs(host: String = "8.8.8.8", port: Int = 53, timeoutMs: Int = 1_500): Long {
        val start = SystemClock.elapsedRealtime()
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
        }.getOrDefault(-1L)
    }

    private fun buildOneLineSummaryHindi(
        level: NetworkLevel,
        typeHindi: String,
        latencyMs: Long,
        lossPct: Int,
        roaming: Boolean,
        unsecured: Boolean
    ): String {
        if (level == NetworkLevel.OFFLINE) return "अभी कोई नेटवर्क नहीं है — ऑफ़लाइन काम चालू हैं।"
        val latPart = if (latencyMs > 0) ", देरी ${latencyMs}ms" else ""
        val lossPart = if (lossPct > 0) ", खोए पैकेट $lossPct%" else ""
        val extra = when {
            unsecured -> " (असुरक्षित वाई-फ़ाई चेतावनी)"
            roaming -> " (रोमिंग)"
            else -> ""
        }
        return "$typeHindi ${level.labelHindi} है$latPart$lossPart$extra।"
    }

    fun getTodayDataUsageMb(context: Context): Double {
        val totalBytes = runCatching {
            val rx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
            val tx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
            rx + tx
        }.getOrDefault(0L)
        val todayKey = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).let {
            "${it.get(Calendar.YEAR)}-${it.get(Calendar.DAY_OF_YEAR)}"
        }
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_DATA_BASELINE_JSON, "{}")
        val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val storedDay = obj.optString("day")
        var base = obj.optLong("baseline_bytes", totalBytes)
        if (storedDay != todayKey || totalBytes < base) {
            base = totalBytes
            NovaPreferences.putString(
                context,
                NovaPreferences.Keys.NET_DATA_BASELINE_JSON,
                JSONObject().put("day", todayKey).put("baseline_bytes", base).toString()
            )
        }
        val usedBytes = (totalBytes - base).coerceAtLeast(0L)
        return ((usedBytes / (1024.0 * 1024.0)) * 10.0).toInt() / 10.0
    }

    private fun recordHourlyQuality(context: Context, typeHindi: String, level: NetworkLevel) {
        val hour = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).get(Calendar.HOUR_OF_DAY)
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_QUALITY_HOURS_JSON, "{}")
        val root = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val key = "${hour}_$typeHindi"
        val prev = root.optJSONObject(key) ?: JSONObject()
        val score = when (level) {
            NetworkLevel.GOOD -> 3
            NetworkLevel.OK -> 2
            NetworkLevel.WEAK -> 1
            NetworkLevel.OFFLINE -> 0
        }
        val count = prev.optInt("count", 0) + 1
        val sum = prev.optInt("sum", 0) + score
        prev.put("count", count).put("sum", sum).put("hour", hour).put("type", typeHindi)
        root.put(key, prev)
        NovaPreferences.putString(context, NovaPreferences.Keys.NET_QUALITY_HOURS_JSON, root.toString())
    }

    fun getBestNetworkTimeSummaryHindi(context: Context): String {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_QUALITY_HOURS_JSON, "{}")
        val root = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        var bestLabel = ""
        var bestAvg = 0.0
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val o = root.optJSONObject(k) ?: continue
            val count = o.optInt("count", 0)
            if (count <= 0) continue
            val avg = o.optInt("sum", 0).toDouble() / count
            if (avg > bestAvg) {
                bestAvg = avg
                bestLabel = "${o.optString("type")} (${o.optInt("hour")}:00 बजे)"
            }
        }
        return if (bestLabel.isBlank()) {
            "अभी दिन के अलग-अलग समय का नेटवर्क हिसाब जमा हो रहा है।"
        } else {
            "अब तक सबसे बेहतर चला: $bestLabel।"
        }
    }

    fun getLastIssueDiagnosisHindi(): String = synchronized(this) {
        diagnoseRecurringIssueHindi(recentIssueEvents.toList())
    }

    // --- Config Persistence ---

    fun loadConfig(context: Context): NetworkControlConfig {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_TOUCH_CONFIG_JSON, "{}")
        return runCatching {
            val o = JSONObject(raw)
            NetworkControlConfig(
                wifiOnlyForHeavyTasks = o.optBoolean("wifi_only_heavy", true),
                lightVoiceOnDataSaver = o.optBoolean("light_voice_saver", true),
                askBeforeRoamingData = o.optBoolean("ask_roaming", true),
                failoverAfter3sEnabled = o.optBoolean("failover_3s", true),
                voiceOnlyMode = o.optBoolean("voice_only_mode", false)
            )
        }.getOrDefault(NetworkControlConfig())
    }

    fun saveConfig(context: Context, cfg: NetworkControlConfig) {
        val o = JSONObject()
            .put("wifi_only_heavy", cfg.wifiOnlyForHeavyTasks)
            .put("light_voice_saver", cfg.lightVoiceOnDataSaver)
            .put("ask_roaming", cfg.askBeforeRoamingData)
            .put("failover_3s", cfg.failoverAfter3sEnabled)
            .put("voice_only_mode", cfg.voiceOnlyMode)
        NovaPreferences.putString(context, NovaPreferences.Keys.NET_TOUCH_CONFIG_JSON, o.toString())
    }

    // --- Saved Signal Corner Spots ---

    fun loadSignalSpots(context: Context): List<SignalSpotEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_SIGNAL_SPOTS_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        SignalSpotEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            placeName = o.optString("place", ""),
                            isWeakSpot = o.optBoolean("weak", true),
                            note = o.optString("note", ""),
                            dropCount = o.optInt("drops", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSignalSpot(context: Context, place: String, isWeak: Boolean, note: String = ""): List<SignalSpotEntry> {
        val clean = place.trim()
        if (clean.isEmpty()) return loadSignalSpots(context)
        val existing = loadSignalSpots(context).filterNot { it.placeName.equals(clean, true) }
        val next = (listOf(SignalSpotEntry(UUID.randomUUID().toString(), clean, isWeak, note.trim(), if (isWeak) 1 else 0)) + existing).take(20)
        persistSignalSpots(context, next)
        return next
    }

    fun removeSignalSpot(context: Context, idOrPlace: String): List<SignalSpotEntry> {
        val next = loadSignalSpots(context).filterNot { it.id == idOrPlace || it.placeName.equals(idOrPlace.trim(), true) }
        persistSignalSpots(context, next)
        return next
    }

    fun checkKnownWeakSpotWarning(context: Context, placeQuery: String): String? {
        val q = placeQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return null
        val match = loadSignalSpots(context).firstOrNull { it.placeName.lowercase(Locale.ROOT).contains(q) && it.isWeakSpot }
        return match?.let { "चेतावनी: '${it.placeName}' में अक्सर सिग्नल कमज़ोर होता या टूटता है — पहले तैयारी रखें।" }
    }

    private fun persistSignalSpots(context: Context, list: List<SignalSpotEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("place", it.placeName)
                    .put("weak", it.isWeakSpot)
                    .put("note", it.note)
                    .put("drops", it.dropCount)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.NET_SIGNAL_SPOTS_JSON, arr.toString())
    }

    // --- Offline Command Queue ---

    fun loadOfflineQueue(context: Context): List<OfflineCommandEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_OFFLINE_QUEUE_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        OfflineCommandEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            commandText = o.optString("text", ""),
                            createdAtMs = o.optLong("ts", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun enqueueOfflineCommand(context: Context, text: String): List<OfflineCommandEntry> {
        val clean = text.trim()
        if (clean.isEmpty()) return loadOfflineQueue(context)
        val next = (loadOfflineQueue(context) + OfflineCommandEntry(UUID.randomUUID().toString(), clean, System.currentTimeMillis())).takeLast(30)
        persistOfflineQueue(context, next)
        return next
    }

    fun clearOfflineQueue(context: Context) {
        NovaPreferences.putString(context, NovaPreferences.Keys.NET_OFFLINE_QUEUE_JSON, "[]")
    }

    private fun persistOfflineQueue(context: Context, list: List<OfflineCommandEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("text", it.commandText).put("ts", it.createdAtMs))
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.NET_OFFLINE_QUEUE_JSON, arr.toString())
    }

    // --- Offline Cached Answers (with age label) ---

    fun saveCachedAnswer(context: Context, key: String, answer: String, category: String = "सामान्य") {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_CACHED_ANSWERS_JSON, "{}")
        val root = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        root.put(
            key.trim().lowercase(Locale.ROOT),
            JSONObject()
                .put("answer", answer)
                .put("category", category)
                .put("ts", System.currentTimeMillis())
        )
        NovaPreferences.putString(context, NovaPreferences.Keys.NET_CACHED_ANSWERS_JSON, root.toString())
    }

    fun getCachedAnswer(context: Context, key: String): NetworkCachedAnswerEntry? {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.NET_CACHED_ANSWERS_JSON, "{}")
        val root = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        val o = root.optJSONObject(key.trim().lowercase(Locale.ROOT)) ?: return null
        return NetworkCachedAnswerEntry(key, o.optString("answer"), o.optString("category", "सामान्य"), o.optLong("ts", 0L))
    }

    // --- Fast Multi-Step Shortcuts ("तेज़ रास्ते", e.g. "सुबह") ---

    fun loadFastShortcuts(context: Context): List<FastShortcutEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.FAST_SHORTCUTS_JSON, "[]")
        val parsed = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val stepsArr = o.optJSONArray("steps") ?: JSONArray()
                    val steps = buildList {
                        for (j in 0 until stepsArr.length()) {
                            val s = stepsArr.optString(j).trim()
                            if (s.isNotEmpty()) add(s)
                        }
                    }
                    add(
                        FastShortcutEntry(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            nameHindi = o.optString("name", ""),
                            steps = steps,
                            stopBeforePayment = o.optBoolean("stop_pay", true),
                            lastStoppedStepIndex = o.optInt("resume_idx", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        return if (parsed.isNotEmpty()) parsed else listOf(
            FastShortcutEntry(
                id = "default_morning",
                nameHindi = "सुबह",
                steps = listOf("नेटवर्क और मौसम देखो", "ज़रूरी नोटिफ़िकेशन पढ़ो", "पैसे/भेजने पर रुककर पूछो"),
                stopBeforePayment = true,
                lastStoppedStepIndex = 0
            )
        )
    }

    fun saveFastShortcut(context: Context, nameHindi: String, steps: List<String>): List<FastShortcutEntry> {
        val cleanName = nameHindi.trim()
        if (cleanName.isEmpty()) return loadFastShortcuts(context)
        val cleanSteps = steps.map { it.trim() }.filter { it.isNotEmpty() }
        val next = (listOf(
            FastShortcutEntry(UUID.randomUUID().toString(), cleanName, cleanSteps, true, 0)
        ) + loadFastShortcuts(context).filterNot { it.nameHindi.equals(cleanName, true) }).take(25)
        persistFastShortcuts(context, next)
        return next
    }

    fun updateShortcutResumeStep(context: Context, idOrName: String, stepIndex: Int): List<FastShortcutEntry> {
        val next = loadFastShortcuts(context).map {
            if (it.id == idOrName || it.nameHindi.equals(idOrName.trim(), true)) {
                it.copy(lastStoppedStepIndex = stepIndex.coerceAtLeast(0))
            } else it
        }
        persistFastShortcuts(context, next)
        return next
    }

    fun removeFastShortcut(context: Context, idOrName: String): List<FastShortcutEntry> {
        val next = loadFastShortcuts(context).filterNot { it.id == idOrName || it.nameHindi.equals(idOrName.trim(), true) }
        persistFastShortcuts(context, next)
        return next
    }

    private fun persistFastShortcuts(context: Context, list: List<FastShortcutEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.nameHindi)
                    .put("steps", JSONArray(it.steps))
                    .put("stop_pay", it.stopBeforePayment)
                    .put("resume_idx", it.lastStoppedStepIndex)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.FAST_SHORTCUTS_JSON, arr.toString())
    }

    // --- Phone Settings, DND, Camera, Gallery & File Search Intents (Play-safe) ---

    fun openPhoneSettingsScreen(context: Context, screen: String, query: String = ""): Pair<Boolean, String> {
        val key = screen.trim().lowercase(Locale.ROOT)
        val intent: Intent = when (key) {
            "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "display", "brightness" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "sound", "volume", "ringtone" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "battery" -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            "storage" -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            "language", "font" -> Intent(Settings.ACTION_LOCALE_SETTINGS)
            "timeout" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "sim", "data", "roaming" -> Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
            "accessibility", "zoom" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "apps", "uninstall", "permissions" -> Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)
            "dnd" -> return toggleDndOrOpenSettings(context)
            "camera_photo" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "camera_video" -> Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA)
            "gallery" -> Intent(Intent.ACTION_VIEW).apply { type = "image/*" }
            "files", "file_search" -> Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "*/*"
                addCategory(Intent.CATEGORY_OPENABLE)
                if (query.isNotBlank()) putExtra(Intent.EXTRA_TITLE, query)
            }
            "share" -> Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, query)
            }
            else -> Intent(Settings.ACTION_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        val chooser = if (key == "share") Intent.createChooser(intent, "किसे भेजें?").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else intent
        val opened = runCatching {
            context.applicationContext.startActivity(chooser)
            true
        }.getOrDefault(false)
        return if (opened) {
            val extra = if (key == "sim" || key == "data") " (Android सुरक्षा के कारण दूसरा SIM डेटा आपको यहाँ चुनना होगा।)" else ""
            true to "स्क्रीन खुल गई$extra।"
        } else {
            false to "यह स्क्रीन इस फ़ोन पर उपलब्ध नहीं है।"
        }
    }

    private fun toggleDndOrOpenSettings(context: Context): Pair<Boolean, String> {
        val nm = context.getSystemService(NotificationManager::class.java)
        return if (nm != null && nm.isNotificationPolicyAccessGranted) {
            val currentlyDnd = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
            nm.setInterruptionFilter(
                if (currentlyDnd) NotificationManager.INTERRUPTION_FILTER_ALL
                else NotificationManager.INTERRUPTION_FILTER_PRIORITY
            )
            true to if (currentlyDnd) "डू-नॉट-डिस्टर्ब बंद हो गया।" else "डू-नॉट-डिस्टर्ब चालू हो गया।"
        } else {
            val opened = runCatching {
                context.applicationContext.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
            opened to "डू-नॉट-डिस्टर्ब बदलने के लिए एक बार अनुमति सेटिंग खोल दी है।"
        }
    }

    fun isPaymentOrDeleteText(label: String): Boolean {
        val lower = label.trim().lowercase(Locale.ROOT)
        val dangerWords = listOf(
            "pay", "buy", "checkout", "order", "purchase", "send", "delete", "remove", "erase",
            "भुगतान", "ख़रीद", "खरीद", "भेजें", "भेजो", "मिटा", "हटा"
        )
        return dangerWords.any { lower.contains(it) }
    }
}
