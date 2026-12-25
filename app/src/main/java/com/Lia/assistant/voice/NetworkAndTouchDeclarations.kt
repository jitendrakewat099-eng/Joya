package com.Lia.assistant.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * Separate Gemini function declarations for Network Monitoring, Smart Failover,
 * Touch/Screen Control, Fast Shortcuts, and Phone Tool Screens.
 */
object NetworkAndTouchDeclarations {
    fun getNetworkHealth(): JSONObject = JSONObject()
        .put("name", "get_network_health")
        .put(
            "description",
            "Sample live network speed level (अच्छा/ठीक/कमज़ोर/ऑफ़लाइन), type (वाई-फ़ाई/4G/5G), latency ms, packet loss %, signal drop rate, roaming, data saver, unsecured Wi-Fi warning, today's data usage MB, best time-of-day network, and recurring issue diagnosis."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("place_hint", JSONObject().put("type", "STRING").put("description", "Optional current place name like 'घर' or 'दफ़्तर' to check known weak-signal spots"))
                )
        )

    fun manageNetworkMemory(): JSONObject = JSONObject()
        .put("name", "manage_network_memory")
        .put(
            "description",
            "Save/list/remove known good or weak signal corners, toggle Wi-Fi-only-heavy / light-voice-data-saver / ask-roaming / 3s-failover / voice-only mode, enqueue or list offline commands, list offline-capable tasks, or read cached answers with age."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "save_spot, list_spots, remove_spot, set_pref, queue_offline, list_offline_queue, clear_offline_queue, offline_tasks, save_cache, or get_cache"))
                        .put("key", JSONObject().put("type", "STRING"))
                        .put("value", JSONObject().put("type", "STRING"))
                        .put("is_weak", JSONObject().put("type", "BOOLEAN"))
                        .put("category", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun controlScreenTouch(): JSONObject = JSONObject()
        .put("name", "control_screen_touch")
        .put(
            "description",
            "Operate the active screen by voice (Direct edition Accessibility): tap_text, tap_number, label_numbers, list_buttons, describe_screen, scroll_up, scroll_down, swipe_left, swipe_right, zoom_in, zoom_out, long_press, double_tap, back, home, recents, notifications, quick_settings, screenshot, type_text, delete_last_word, clear_text, select_copy, paste, search_submit, toggle_switch, close_popup, or stop."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING"))
                        .put("target", JSONObject().put("type", "STRING").put("description", "Button label, visible word, or text to type"))
                        .put("index", JSONObject().put("type", "INTEGER").put("description", "1-based item number e.g. 3 for 'तीसरा वाला'"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN").put("description", "true ONLY after explicit user YES for pay/buy/send/delete/close"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun manageFastShortcuts(): JSONObject = JSONObject()
        .put("name", "manage_fast_shortcuts")
        .put(
            "description",
            "Create, list, remove, or inspect resume step for saved multi-step fast shortcuts ('तेज़ रास्ते' like 'सुबह'). Every shortcut stops for confirmation before payment/send/delete."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "save, list, remove, set_resume_step"))
                        .put("name", JSONObject().put("type", "STRING"))
                        .put("steps", JSONObject().put("type", "STRING").put("description", "Comma-separated Hindi steps"))
                        .put("step_index", JSONObject().put("type", "INTEGER"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun openPhoneToolScreen(): JSONObject = JSONObject()
        .put("name", "open_phone_tool_screen")
        .put(
            "description",
            "Open Android settings/tool screens: wifi, bluetooth, location, display, brightness, sound, ringtone, battery, storage, language, font, timeout, sim, data, roaming, accessibility, zoom, apps, uninstall, permissions, dnd, camera_photo, camera_video, gallery, files, file_search, or share."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("screen", JSONObject().put("type", "STRING"))
                        .put("query", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("screen"))
        )
}
