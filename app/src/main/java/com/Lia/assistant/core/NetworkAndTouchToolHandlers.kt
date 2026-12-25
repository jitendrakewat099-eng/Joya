package com.Lia.assistant.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Shared tool handlers for Network Monitoring, Offline Cache/Queue, Fast Shortcuts,
 * and Phone Tool Screens. Play-safe by default; Direct flavor delegates `control_screen_touch`
 * to `DirectTouchController`.
 */
object NetworkAndTouchToolHandlers {

    suspend fun getNetworkHealth(context: Context, args: JSONObject): JSONObject = withContext(Dispatchers.IO) {
        val snap = NetworkMonitorStore.sampleNow(context, measureLatency = true)
        val placeHint = args.optString("place_hint").trim()
        val spotWarn = if (placeHint.isNotEmpty()) NetworkMonitorStore.checkKnownWeakSpotWarning(context, placeHint) else null
        val allWarnings = buildList {
            addAll(snap.warningsHindi)
            spotWarn?.let { add(it) }
        }
        val dualPath = NetworkMonitorStore.shouldUseDualPath(snap.level, snap.packetLossPercent)
        JSONObject()
            .put("result", "ok")
            .put("level_hindi", snap.level.labelHindi)
            .put("network_type", snap.typeHindi)
            .put("latency_ms", snap.latencyMs)
            .put("packet_loss_pct", snap.packetLossPercent)
            .put("downstream_kbps", snap.downstreamKbps)
            .put("signal_dbm", snap.signalDbm)
            .put("signal_drop_rate_dbm_per_min", snap.signalDropRatePerMin)
            .put("prepare_switch", snap.isDropRiskHigh)
            .put("use_dual_path", dualPath)
            .put("is_metered", snap.isMetered)
            .put("is_roaming", snap.isRoaming)
            .put("data_saver_active", snap.isDataSaverActive)
            .put("unsecured_wifi_warning", snap.isPotentiallyUnsecuredWifi)
            .put("today_data_mb", snap.todayDataMb)
            .put("best_time_summary", NetworkMonitorStore.getBestNetworkTimeSummaryHindi(context))
            .put("issue_diagnosis", NetworkMonitorStore.getLastIssueDiagnosisHindi())
            .put("warnings", JSONArray(allWarnings))
            .put("message_hindi", snap.oneLineSummaryHindi)
            .put("honest_note", "दो सिम के बीच डेटा अपने आप बदलने के लिए Android अनुमति नहीं देता; SIM सेटिंग स्क्रीन खोल दूँगी।")
    }

    fun manageNetworkMemory(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val key = args.optString("key").trim()
        val value = args.optString("value").trim()
        val isWeak = args.optBoolean("is_weak", true)
        val category = args.optString("category", "सामान्य").trim()

        return when (action) {
            "save_spot" -> {
                val list = NetworkMonitorStore.saveSignalSpot(context, key, isWeak, value)
                JSONObject()
                    .put("result", "saved")
                    .put("count", list.size)
                    .put("message_hindi", "'$key' को ${if (isWeak) "कमज़ोर" else "अच्छे"} सिग्नल वाले कोने के रूप में याद रख लिया।")
            }
            "list_spots" -> {
                val list = NetworkMonitorStore.loadSignalSpots(context)
                val arr = JSONArray().apply {
                    list.forEach {
                        put(JSONObject().put("place", it.placeName).put("is_weak", it.isWeakSpot).put("note", it.note))
                    }
                }
                JSONObject().put("result", "ok").put("spots", arr)
            }
            "remove_spot" -> {
                val list = NetworkMonitorStore.removeSignalSpot(context, key)
                JSONObject().put("result", "removed").put("count", list.size)
            }
            "set_pref" -> {
                val enabled = value.equals("true", true) || value.equals("on", true) || value.equals("चालू", true)
                val cur = NetworkMonitorStore.loadConfig(context)
                val next = when (key.lowercase(Locale.ROOT)) {
                    "wifi_only_heavy" -> cur.copy(wifiOnlyForHeavyTasks = enabled)
                    "light_voice_saver" -> cur.copy(lightVoiceOnDataSaver = enabled)
                    "ask_roaming" -> cur.copy(askBeforeRoamingData = enabled)
                    "failover_3s" -> cur.copy(failoverAfter3sEnabled = enabled)
                    "voice_only_mode" -> cur.copy(voiceOnlyMode = enabled)
                    else -> return JSONObject().put("result", "unknown_pref")
                }
                NetworkMonitorStore.saveConfig(context, next)
                JSONObject().put("result", "updated").put("key", key).put("enabled", enabled)
            }
            "queue_offline" -> {
                val list = NetworkMonitorStore.enqueueOfflineCommand(context, value.ifBlank { key })
                JSONObject()
                    .put("result", "queued")
                    .put("count", list.size)
                    .put("message_hindi", "नेट नहीं है, इसलिए आपकी बात लिख ली — नेट आते ही आगे बढ़ा दूँगी।")
            }
            "list_offline_queue" -> {
                val arr = JSONArray().apply {
                    NetworkMonitorStore.loadOfflineQueue(context).forEach {
                        put(JSONObject().put("id", it.id).put("text", it.commandText).put("ts", it.createdAtMs))
                    }
                }
                JSONObject().put("result", "ok").put("queue", arr)
            }
            "clear_offline_queue" -> {
                NetworkMonitorStore.clearOfflineQueue(context)
                JSONObject().put("result", "cleared")
            }
            "offline_tasks" -> JSONObject()
                .put("result", "ok")
                .put("tasks", JSONArray(NetworkMonitorStore.OFFLINE_CAPABLE_TASKS_HINDI))
                .put("message_hindi", "बिना नेट के आप समय, बैटरी, स्टोरेज, टॉर्च, अलार्म, कॉल, खर्च और सेव किए नोट देख सकते हैं।")
            "save_cache" -> {
                NetworkMonitorStore.saveCachedAnswer(context, key, value, category)
                JSONObject().put("result", "cached")
            }
            "get_cache" -> {
                val entry = NetworkMonitorStore.getCachedAnswer(context, key)
                    ?: return JSONObject().put("result", "not_found").put("message_hindi", "इस विषय की कोई पुरानी जानकारी सेव नहीं है।")
                val ageNote = NetworkMonitorStore.formatStalenessHindi(entry.category, entry.savedAtMs)
                JSONObject()
                    .put("result", "ok")
                    .put("answer", entry.answerText)
                    .put("staleness_hindi", ageNote)
                    .put("message_hindi", "$ageNote ${entry.answerText}")
            }
            else -> JSONObject().put("result", "unknown_action")
        }
    }

    fun controlScreenTouchPlayFallback(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        if (action == "stop" || action == "रुको") {
            return JSONObject().put("result", "stopped").put("message_hindi", "रुक गई।")
        }
        val (_, msg) = if (action == "accessibility" || action == "zoom") {
            NetworkMonitorStore.openPhoneSettingsScreen(context, "accessibility")
        } else {
            false to "Play संस्करण में दूसरे ऐप के अंदर छूने/सरकाने की अनुमति नहीं है। इसके लिए Direct संस्करण और Accessibility ज़रूरी है।"
        }
        return JSONObject()
            .put("result", "play_edition_limited")
            .put("message_hindi", msg)
    }

    fun manageFastShortcuts(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase(Locale.ROOT)
        val name = args.optString("name").trim()
        return when (action) {
            "save" -> {
                val steps = args.optString("steps").split(",", "।", "\n").map { it.trim() }.filter { it.isNotEmpty() }
                val list = NetworkMonitorStore.saveFastShortcut(context, name, steps)
                JSONObject()
                    .put("result", "saved")
                    .put("count", list.size)
                    .put("message_hindi", "'$name' रास्ता सेव हो गया। पैसे, भेजने या मिटाने वाले क़दम पर मैं हमेशा रुककर पूछूँगी।")
            }
            "list" -> {
                val arr = JSONArray().apply {
                    NetworkMonitorStore.loadFastShortcuts(context).forEach {
                        put(
                            JSONObject()
                                .put("name", it.nameHindi)
                                .put("steps", JSONArray(it.steps))
                                .put("stop_before_payment", it.stopBeforePayment)
                                .put("resume_step_index", it.lastStoppedStepIndex)
                        )
                    }
                }
                JSONObject().put("result", "ok").put("shortcuts", arr)
            }
            "remove" -> {
                val list = NetworkMonitorStore.removeFastShortcut(context, name)
                JSONObject().put("result", "removed").put("count", list.size)
                    .put("message_hindi", "'$name' रास्ता हटा दिया गया।")
            }
            "set_resume_step" -> {
                val stepIdx = args.optInt("step_index", 0)
                NetworkMonitorStore.updateShortcutResumeStep(context, name, stepIdx)
                JSONObject()
                    .put("result", "updated")
                    .put("resume_step_index", stepIdx)
                    .put("message_hindi", "'$name' क़दम ${stepIdx + 1} पर रोका गया है — आगे वहीं से चलाऊँगी, शुरू से नहीं।")
            }
            else -> JSONObject().put("result", "unknown_action")
        }
    }

    fun openPhoneToolScreen(context: Context, args: JSONObject): JSONObject {
        val screen = args.optString("screen").trim()
        val query = args.optString("query").trim()
        val (ok, msg) = NetworkMonitorStore.openPhoneSettingsScreen(context, screen, query)
        return JSONObject()
            .put("result", if (ok) "opened" else "failed")
            .put("screen", screen)
            .put("message_hindi", msg)
    }
}
