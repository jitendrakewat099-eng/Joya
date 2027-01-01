package com.Lia.assistant.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * Shared Gemini Live function declarations matching Zoya's structured JSON schema (v1.0.0).
 * Both Direct and Play flavors declare these schemas; Play executes safe intent-only/in-app paths
 * without Accessibility, NotificationListener, or telephony permissions.
 */
object ZoyaToolDeclarations {
    fun sendWhatsAppMessage(): JSONObject = JSONObject()
        .put("name", "send_whatsapp_message")
        .put(
            "description",
            "Send or stage a WhatsApp message to a contact or phone number after verifying Jitendra's session or approved friend allowlist."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "recipient",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("name", JSONObject().put("type", "STRING"))
                                        .put(
                                            "phone_e164",
                                            JSONObject()
                                                .put("type", "STRING")
                                                .put("description", "e.g. +9198XXXXXXXX")
                                        )
                                )
                                .put("required", JSONArray().put("name"))
                        )
                        .put(
                            "message_text",
                            JSONObject().put("type", "STRING").put("description", "Non-empty message text")
                        )
                        .put(
                            "language",
                            JSONObject()
                                .put("type", "STRING")
                                .put("enum", JSONArray().put("hi").put("en").put("hinglish"))
                        )
                        .put("require_confirmation", JSONObject().put("type", "BOOLEAN"))
                        .put("queue_if_offline", JSONObject().put("type", "BOOLEAN"))
                        .put(
                            "auth_context",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put(
                                            "speaker_role",
                                            JSONObject()
                                                .put("type", "STRING")
                                                .put(
                                                    "enum",
                                                    JSONArray()
                                                        .put("owner_jitendra")
                                                        .put("approved_friend")
                                                        .put("unknown")
                                                )
                                        )
                                        .put(
                                            "verification_method",
                                            JSONObject()
                                                .put("type", "STRING")
                                                .put(
                                                    "enum",
                                                    JSONArray()
                                                        .put("voice_passphrase")
                                                        .put("biometric")
                                                        .put("session_token")
                                                        .put("none")
                                                )
                                        )
                                        .put("passphrase_matched", JSONObject().put("type", "BOOLEAN"))
                                )
                                .put(
                                    "required",
                                    JSONArray().put("speaker_role").put("verification_method")
                                )
                        )
                )
                .put(
                    "required",
                    JSONArray().put("recipient").put("message_text").put("auth_context")
                )
        )

    fun announceIncomingCall(): JSONObject = JSONObject()
        .put("name", "announce_incoming_call")
        .put(
            "description",
            "Identify and announce an incoming call to Jitendra when nearby, and optionally record an authorized call-handling action."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "caller",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("display_name", JSONObject().put("type", "STRING"))
                                        .put("phone_e164", JSONObject().put("type", "STRING"))
                                        .put("is_saved_contact", JSONObject().put("type", "BOOLEAN"))
                                )
                                .put("required", JSONArray().put("display_name"))
                        )
                        .put("owner_nearby", JSONObject().put("type", "BOOLEAN"))
                        .put(
                            "announcement_template",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "Default: जितेंद्र, {caller_name} का फ़ोन आ रहा है।")
                        )
                        .put(
                            "call_action",
                            JSONObject()
                                .put("type", "STRING")
                                .put(
                                    "enum",
                                    JSONArray()
                                        .put("announce_only")
                                        .put("answer_and_greet")
                                        .put("reject")
                                        .put("silence")
                                )
                        )
                        .put("low_bandwidth_mode", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("caller").put("call_action"))
        )

    fun setAppLockPolicy(): JSONObject = JSONObject()
        .put("name", "set_app_lock_policy")
        .put(
            "description",
            "Lock or unlock device apps based on Jitendra's passphrase/session verification or an approved friend allowlist."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "action",
                            JSONObject()
                                .put("type", "STRING")
                                .put(
                                    "enum",
                                    JSONArray()
                                        .put("lock_apps")
                                        .put("unlock_for_owner")
                                        .put("grant_friend_access")
                                        .put("reset_to_default_lock")
                                )
                        )
                        .put(
                            "target_packages",
                            JSONObject()
                                .put("type", "ARRAY")
                                .put("items", JSONObject().put("type", "STRING"))
                                .put("description", "Android package names, e.g. com.whatsapp, com.android.gallery3d")
                        )
                        .put(
                            "speaker_verification",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put(
                                            "claimed_identity",
                                            JSONObject()
                                                .put("type", "STRING")
                                                .put("enum", JSONArray().put("jitendra").put("friend").put("unknown"))
                                        )
                                        .put(
                                            "phrase_used",
                                            JSONObject()
                                                .put("type", "STRING")
                                                .put("description", "Expected owner phrase: मैं जितेंद्र हूँ")
                                        )
                                        .put("confidence_score", JSONObject().put("type", "NUMBER"))
                                )
                                .put("required", JSONArray().put("claimed_identity"))
                        )
                        .put(
                            "duration_minutes",
                            JSONObject()
                                .put("type", "INTEGER")
                                .put("description", "1 to 1440 minutes, default 15")
                        )
                )
                .put(
                    "required",
                    JSONArray().put("action").put("target_packages").put("speaker_verification")
                )
        )

    fun webSearch(): JSONObject = JSONObject()
        .put("name", "web_search")
        .put(
            "description",
            "Search Google/web sources for definitions, explanations, and current facts when Jitendra asks to look something up."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "query",
                            JSONObject().put("type", "STRING").put("description", "Search query (min 2 chars)")
                        )
                        .put(
                            "language",
                            JSONObject()
                                .put("type", "STRING")
                                .put("enum", JSONArray().put("hi").put("en").put("hinglish"))
                        )
                        .put(
                            "freshness",
                            JSONObject()
                                .put("type", "STRING")
                                .put("enum", JSONArray().put("any").put("recent"))
                        )
                        .put(
                            "max_results",
                            JSONObject()
                                .put("type", "INTEGER")
                                .put("description", "1 to 8 results, default 5")
                        )
                        .put("queue_if_offline", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("query"))
        )

    fun enforceAppGuard(): JSONObject = JSONObject()
        .put("name", "enforce_app_guard")
        .put(
            "description",
            "Block app visibility and immediately close/lock unauthorized apps on sensor, touch, or camera intrusion events."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "trigger_source",
                            JSONObject()
                                .put("type", "STRING")
                                .put(
                                    "enum",
                                    JSONArray()
                                        .put("touch_wake")
                                        .put("accelerometer_motion")
                                        .put("camera_intrusion")
                                        .put("foreground_app_change")
                                )
                        )
                        .put(
                            "foreground_package",
                            JSONObject().put("type", "STRING").put("description", "e.g. com.whatsapp")
                        )
                        .put("hide_app_metadata", JSONObject().put("type", "BOOLEAN"))
                        .put(
                            "action",
                            JSONObject()
                                .put("type", "STRING")
                                .put(
                                    "enum",
                                    JSONArray()
                                        .put("force_close_and_lock")
                                        .put("return_home_and_lock")
                                        .put("allow_owner")
                                        .put("allow_friend_subset")
                                )
                        )
                        .put(
                            "capture_intruder_snapshot",
                            JSONObject()
                                .put("type", "BOOLEAN")
                                .put("description", "Requires explicit OS camera permission and active intrusion policy.")
                        )
                        .put(
                            "auth_status",
                            JSONObject()
                                .put("type", "STRING")
                                .put(
                                    "enum",
                                    JSONArray()
                                        .put("verified_jitendra")
                                        .put("approved_friend")
                                        .put("unverified")
                                )
                        )
                )
                .put(
                    "required",
                    JSONArray().put("trigger_source").put("action").put("auth_status")
                )
        )

    fun getCurrentTime(): JSONObject = JSONObject()
        .put("name", "get_current_time")
        .put(
            "description",
            "Read the real current time and date directly from the phone clock in Indian Standard Time (IST). ALWAYS call this when asked for time or date; never guess."
        )

    fun setVoiceAlarm(): JSONObject = JSONObject()
        .put("name", "set_voice_alarm")
        .put(
            "description",
            "Schedule a real Android AlarmManager wake alarm that speaks in Hindi TTS even if the app is closed. Pass the spoken time phrase or explicit hour/minute; if AM/PM is unclear, ask the user first."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("time_phrase", JSONObject().put("type", "STRING").put("description", "e.g. सुबह 6 बजे, 6:30 am, रात 9 बजे"))
                        .put("hour_24", JSONObject().put("type", "INTEGER").put("description", "Optional 0-23"))
                        .put("minute", JSONObject().put("type", "INTEGER").put("description", "Optional 0-59"))
                )
                .put("required", JSONArray().put("time_phrase"))
        )

    fun cancelVoiceAlarm(): JSONObject = JSONObject()
        .put("name", "cancel_voice_alarm")
        .put("description", "Cancel the currently scheduled voice wake alarm.")

    fun getFrequentCallers(): JSONObject = JSONObject()
        .put("name", "get_frequent_callers")
        .put("description", "Return the user's automatically tracked favorite (पसंदीदा) callers list.")

    fun openGoogleSearch(): JSONObject = JSONObject()
        .put("name", "open_google_search")
        .put(
            "description",
            "Open Google Search in the browser/app with the user's exact query so they can see results immediately."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("query", JSONObject().put("type", "STRING").put("description", "Exact search query"))
                )
                .put("required", JSONArray().put("query"))
        )

    fun getStorageStatus(): JSONObject = JSONObject()
        .put("name", "get_storage_status")
        .put("description", "Read real phone storage usage percentage and free GB directly from the device (works offline).")

    fun playYouTubeVideo(): JSONObject = JSONObject()
        .put("name", "play_youtube_video")
        .put("description", "Search YouTube Data API v3 for up to 5 videos, remember them in queue, and open the first video directly in the YouTube app (falls back to search page if no API key or no results).")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put("properties", JSONObject().put("query", JSONObject().put("type", "STRING")))
                .put("required", JSONArray().put("query"))
        )

    fun playNextSong(): JSONObject = JSONObject()
        .put("name", "play_next_song")
        .put("description", "Play the next remembered song from the last 5 YouTube search results ('अगला गाना' / 'next song').")

    fun playPreviousSong(): JSONObject = JSONObject()
        .put("name", "play_previous_song")
        .put("description", "Play the previous remembered song from the last 5 YouTube search results ('पिछला गाना' / 'previous song').")

    fun playMusic(): JSONObject = JSONObject()
        .put("name", "play_music")
        .put("description", "Play a requested song using YouTube Data API v3 (top 5 queue) if a YouTube key is saved, otherwise local offline music player or streaming app.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put("properties", JSONObject().put("query", JSONObject().put("type", "STRING")))
                .put("required", JSONArray().put("query"))
        )

    fun downloadApp(): JSONObject = JSONObject()
        .put("name", "download_app")
        .put("description", "Open Google Play Store search to download an app after confirming name, publisher, and whether it is free or paid.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("app_name", JSONObject().put("type", "STRING"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("app_name"))
        )

    fun shareLocation(): JSONObject = JSONObject()
        .put("name", "share_location")
        .put("description", "Open location sharing UI after explicit confirmation of recipient and live duration (default 60 minutes).")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("recipient", JSONObject().put("type", "STRING"))
                        .put("is_live", JSONObject().put("type", "BOOLEAN"))
                        .put("duration_minutes", JSONObject().put("type", "INTEGER"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("recipient"))
        )

    fun blockNumber(): JSONObject = JSONObject()
        .put("name", "block_number")
        .put("description", "Block a spam/repeat caller number. Always ask explicit confirmation before blocking saved contacts or favorites.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("number", JSONObject().put("type", "STRING"))
                        .put("label", JSONObject().put("type", "STRING"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("number"))
        )

    fun unblockNumber(): JSONObject = JSONObject()
        .put("name", "unblock_number")
        .put("description", "Remove a phone number from the blocked callers list.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put("properties", JSONObject().put("number", JSONObject().put("type", "STRING")))
                .put("required", JSONArray().put("number"))
        )

    fun getBlockedNumbers(): JSONObject = JSONObject()
        .put("name", "get_blocked_numbers")
        .put("description", "List all currently blocked phone numbers.")

    fun runHealthCheck(): JSONObject = JSONObject()
        .put("name", "run_health_check")
        .put("description", "Run a quiet local self-check of mic permission, network quality, API key presence, battery, and battery optimization exemption.")

    fun triggerEmergencyCall(): JSONObject = JSONObject()
        .put("name", "trigger_emergency_call")
        .put("description", "Immediately call or dial the user's configured emergency contact when they trigger an emergency.")

    fun saveCustomCommand(): JSONObject = JSONObject()
        .put("name", "save_custom_command")
        .put("description", "Save a local custom voice phrase shortcut (e.g. 'घर चलो' -> Maps destination, or app/url/call).")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("phrase", JSONObject().put("type", "STRING").put("description", "Spoken trigger phrase"))
                        .put("action_type", JSONObject().put("type", "STRING").put("description", "app, url, maps, or call"))
                        .put("target", JSONObject().put("type", "STRING").put("description", "App name, URL, destination, or phone number"))
                )
                .put("required", JSONArray().put("phrase").put("action_type").put("target"))
        )

    fun manageShoppingList(): JSONObject = JSONObject()
        .put("name", "manage_shopping_list")
        .put("description", "Manage the user's private local shopping list (add, remove, list, or clear).")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "add, remove, list, or clear"))
                        .put("item", JSONObject().put("type", "STRING").put("description", "Item name to add or remove"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun logDailyExpense(): JSONObject = JSONObject()
        .put("name", "log_daily_expense")
        .put("description", "Record a private on-device daily expense in rupees or summarize today's/total expenses.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "add, summary, or clear"))
                        .put("amount", JSONObject().put("type", "NUMBER").put("description", "Amount in INR"))
                        .put("note", JSONObject().put("type", "STRING").put("description", "Short label e.g. Chai, Auto"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun getActionLog(): JSONObject = JSONObject()
        .put("name", "get_action_log")
        .put("description", "Read recent actions Joya performed locally so the user can check what happened.")

    fun recordVoiceCorrection(): JSONObject = JSONObject()
        .put("name", "record_voice_correction")
        .put("description", "Save a speech-recognition correction or preferred spelling of a name/city so Joya gets it right next time.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("wrong_text", JSONObject().put("type", "STRING"))
                        .put("correct_text", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("wrong_text").put("correct_text"))
        )

    fun getSessionDiagnostics(): JSONObject = JSONObject()
        .put("name", "get_session_diagnostics")
        .put("description", "Return a crisp 1-line summary of listening uptime and disconnect count.")

    fun getConnectionReport(): JSONObject = JSONObject()
        .put("name", "get_connection_report")
        .put("description", "Return today's real disconnect count, network type, recovery speed, and practical fix suggestion (e.g. for 'आज कितनी बार कटा').")

    fun saveUserRule(): JSONObject = JSONObject()
        .put("name", "save_user_rule")
        .put("description", "Save an explicit personal boundary or 'ऐसा मत करो' rule locally so Joya always remembers and respects it.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("rule", JSONObject().put("type", "STRING").put("description", "The user's explicit rule to remember"))
                )
                .put("required", JSONArray().put("rule"))
        )

    fun listUserRules(): JSONObject = JSONObject()
        .put("name", "list_user_rules")
        .put("description", "List the user's saved personal 'ऐसा मत करो' boundaries.")

    fun getMessageReports(): JSONObject = JSONObject()
        .put("name", "get_message_reports")
        .put("description", "Return concise 5-line Hindi summaries of messages handled/seen across apps, sorted urgency-first.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("query", JSONObject().put("type", "STRING").put("description", "Optional sender, app, date, or 'today' / 'urgent' filter"))
                )
        )

    fun setAssistantAwayMode(): JSONObject = JSONObject()
        .put("name", "set_assistant_away_mode")
        .put("description", "Enable or disable Jitendra ji's personal away message assistant and optionally set conversation duration (5-10 min) and tone.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("enabled", JSONObject().put("type", "BOOLEAN"))
                        .put("minutes", JSONObject().put("type", "INTEGER").put("description", "5 to 10 minutes"))
                        .put("tone", JSONObject().put("type", "STRING").put("description", "FORMAL or FRIENDLY"))
                )
                .put("required", JSONArray().put("enabled"))
        )

    fun manageAssistantRule(): JSONObject = JSONObject()
        .put("name", "manage_assistant_rule")
        .put("description", "Add or remove a VIP sender, blocked sender, urgent keyword, or allowed auto-reply app for the message assistant.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("list_type", JSONObject().put("type", "STRING").put("description", "vip, blocked, app, or urgent_word"))
                        .put("value", JSONObject().put("type", "STRING"))
                        .put("action", JSONObject().put("type", "STRING").put("description", "add or remove"))
                )
                .put("required", JSONArray().put("list_type").put("value").put("action"))
        )

    fun clearMessageReports(): JSONObject = JSONObject()
        .put("name", "clear_message_reports")
        .put("description", "Erase saved local message assistant summary reports on Jitendra ji's request.")

    fun previewOuterTheme(): JSONObject = JSONObject()
        .put("name", "preview_outer_theme")
        .put("description", "Prepare a preview of an outer-screen theme/look (red, blue, green, gold, OLED, tricolor, Diwali, Holi, monsoon, senior, colorblind-safe, etc.) and ask once 'क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?'.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put("properties", JSONObject().put("theme_query", JSONObject().put("type", "STRING")))
                .put("required", JSONArray().put("theme_query"))
        )

    fun applyOuterTheme(): JSONObject = JSONObject()
        .put("name", "apply_outer_theme")
        .put("description", "Apply a chosen outer-screen theme and optional clock style after explicit user YES (confirmed=true), saving an undo snapshot so 'पहले जैसा करो' always works.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("theme_query", JSONObject().put("type", "STRING"))
                        .put("clock_style", JSONObject().put("type", "STRING").put("description", "DIGITAL, ANALOG, or STACKED"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("theme_query").put("confirmed"))
        )

    fun undoOuterTheme(): JSONObject = JSONObject()
        .put("name", "undo_outer_theme")
        .put("description", "Immediately restore the previous outer-screen look ('पहले जैसा करो').")

    fun setOuterAutoRotate(): JSONObject = JSONObject()
        .put("name", "set_outer_auto_rotate")
        .put("description", "Turn automatic outer-screen theme rotation ON or OFF (default every 5–10 seconds without asking each change).")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("enabled", JSONObject().put("type", "BOOLEAN"))
                        .put("interval_seconds", JSONObject().put("type", "INTEGER").put("description", "5 to 10 seconds default, or higher if requested"))
                )
                .put("required", JSONArray().put("enabled"))
        )

    fun previewAppTheme(): JSONObject = JSONObject()
        .put("name", "preview_app_theme")
        .put("description", "Prepare a preview of an in-app color/theme (red, blue, green, yellow, orange, purple, pink, black/AMOLED, white, slate, newspaper B&W, Diwali, Holi, Eid, Christmas, Ganesh, tricolor, monsoon, winter, spring, autumn, reading paper, high contrast) with WCAG contrast & night-brightness checks, asking once 'क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?'.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put("properties", JSONObject().put("theme_query", JSONObject().put("type", "STRING")))
                .put("required", JSONArray().put("theme_query"))
        )

    fun applyAppTheme(): JSONObject = JSONObject()
        .put("name", "apply_app_theme")
        .put("description", "Apply an in-app color/theme and optional font_scale (SMALL, NORMAL, LARGE, XLARGE) or shape_style (ROUNDED, PILL, SQUARE) after explicit user YES (confirmed=true), saving an undo snapshot so 'पहले जैसा करो' always works.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("theme_query", JSONObject().put("type", "STRING"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                        .put("font_scale", JSONObject().put("type", "STRING").put("description", "SMALL, NORMAL, LARGE, or XLARGE"))
                        .put("shape_style", JSONObject().put("type", "STRING").put("description", "ROUNDED, PILL, or SQUARE"))
                )
                .put("required", JSONArray().put("theme_query").put("confirmed"))
        )

    fun undoAppTheme(): JSONObject = JSONObject()
        .put("name", "undo_app_theme")
        .put("description", "Immediately restore the previous in-app theme ('पहले जैसा करो').")

    fun resetAppTheme(): JSONObject = JSONObject()
        .put("name", "reset_app_theme")
        .put("description", "Reset the in-app theme, font scale, bold text, reading paper mode, and shape style back to Joya's default.")

    fun inspectInstalledApps(): JSONObject = JSONObject()
        .put("name", "inspect_installed_apps")
        .put("description", "Inspect real installed launchable apps on the phone (all, largest, recent, high_permissions, system, duplicates, or search query) plus real free storage and Wi-Fi/mobile data status.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("filter", JSONObject().put("type", "STRING").put("description", "all, largest, recent, high_permissions, system, duplicates, or search"))
                        .put("query", JSONObject().put("type", "STRING"))
                )
        )

    fun manageAppAction(): JSONObject = JSONObject()
        .put("name", "manage_app_action")
        .put("description", "Open Play Store app/updates page, App Info (permissions/cache/data/force stop), or Android's Uninstall dialog (user always taps Install/Uninstall). Requires confirmed=true for uninstall.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "uninstall, open_info, update_page, open_updates, or reinstall"))
                        .put("target", JSONObject().put("type", "STRING").put("description", "App display name or package name"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun checkDownloadSafety(): JSONObject = JSONObject()
        .put("name", "check_download_safety")
        .put("description", "Check if an app or URL is safe to download (blocks pirated/cracked/spyware, warns HTTP or unknown APK sites, enforces official source for banking/UPI, checks Wi-Fi vs mobile data and estimates download time).")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("url_or_query", JSONObject().put("type", "STRING"))
                        .put("size_mb", JSONObject().put("type", "NUMBER"))
                )
                .put("required", JSONArray().put("url_or_query"))
        )

    fun openChromeOrDownloads(): JSONObject = JSONObject()
        .put("name", "open_chrome_or_downloads")
        .put("description", "Open a verified URL or search in Chrome, view downloaded files, open APK install-permission settings, or open security/Play Protect settings.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("mode", JSONObject().put("type", "STRING").put("description", "open_url, search, downloads, unknown_sources, or play_protect"))
                        .put("query_or_url", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("mode"))
        )

    fun getAppRecommendations(): JSONObject = JSONObject()
        .put("name", "get_app_recommendations")
        .put("description", "Suggest safe, trusted apps in Hindi for a category such as पढ़ाई, बिज़नेस, मनोरंजन, सेहत, बच्चों, हल्के/Lite, या ऑफ़लाइन/बिना विज्ञापन.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put("properties", JSONObject().put("category", JSONObject().put("type", "STRING")))
                .put("required", JSONArray().put("category"))
        )

    fun placeSmartCall(): JSONObject = JSONObject()
        .put("name", "place_smart_call")
        .put("description", "Place or stage a phone call with full safety checks: emergency (112) dials immediately; child-safe mode restricts to allowed contacts; international or raw unknown numbers confirm cost/digits first; target='last' redials the last dialed number; optional speaker_on.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("target", JSONObject().put("type", "STRING").put("description", "Contact name, phone number, or 'last'"))
                        .put("is_emergency", JSONObject().put("type", "BOOLEAN"))
                        .put("speaker_on", JSONObject().put("type", "BOOLEAN"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("target"))
        )

    fun setCallAssistantMode(): JSONObject = JSONObject()
        .put("name", "set_call_assistant_mode")
        .put("description", "Toggle Answer-For-Me mode ('मेरी जगह कॉल सँभालो' / 'मोड बंद करो'), max duration (10-20 min), senior call mode, driving hands-free mode, or child-safe mode.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("answer_for_me", JSONObject().put("type", "BOOLEAN"))
                        .put("max_minutes", JSONObject().put("type", "INTEGER").put("description", "10 to 20"))
                        .put("senior_mode", JSONObject().put("type", "BOOLEAN"))
                        .put("drive_mode", JSONObject().put("type", "BOOLEAN"))
                        .put("child_safe_mode", JSONObject().put("type", "BOOLEAN"))
                )
        )

    fun manageCallVipAndLists(): JSONObject = JSONObject()
        .put("name", "manage_call_vip_and_lists")
        .put("description", "Add, remove, or list VIP ('तुरंत बताओ'), office, child_allowed, or callback_later ('बाद में कॉल करूँगा') entries.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("list_type", JSONObject().put("type", "STRING").put("description", "vip, office, child_allowed, or callback_later"))
                        .put("action", JSONObject().put("type", "STRING").put("description", "add, remove, or list"))
                        .put("value", JSONObject().put("type", "STRING"))
                        .put("note", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("list_type").put("action"))
        )

    fun logOrListCallReports(): JSONObject = JSONObject()
        .put("name", "log_or_list_call_reports")
        .put("description", "Save a post-call summary report, read unread reports ('कौन-कौन से कॉल आए') with action-needed first, mark them read so they are not repeated, or erase all reports.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action", JSONObject().put("type", "STRING").put("description", "list, list_unread, save, mark_read, or clear"))
                        .put("caller_name", JSONObject().put("type", "STRING"))
                        .put("number", JSONObject().put("type", "STRING"))
                        .put("is_hidden", JSONObject().put("type", "BOOLEAN"))
                        .put("duration_seconds", JSONObject().put("type", "INTEGER"))
                        .put("summary", JSONObject().put("type", "STRING"))
                        .put("action_item", JSONObject().put("type", "STRING"))
                        .put("needs_action", JSONObject().put("type", "BOOLEAN"))
                        .put("is_urgent", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("action"))
        )

    fun checkCallScamAndAudio(): JSONObject = JSONObject()
        .put("name", "check_call_scam_and_audio")
        .put("description", "Detect OTP/bank/pressure scam cues in a call note/transcript, or adjust in-call audio (speaker_on, speaker_off, mute, unmute, volume_up, volume_down).")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("mode", JSONObject().put("type", "STRING").put("description", "scam_check or audio"))
                        .put("transcript_text", JSONObject().put("type", "STRING"))
                        .put("audio_action", JSONObject().put("type", "STRING").put("description", "speaker_on, speaker_off, mute, unmute, volume_up, or volume_down"))
                )
                .put("required", JSONArray().put("mode"))
        )

    fun openCallSystemScreen(): JSONObject = JSONObject()
        .put("name", "open_call_system_screen")
        .put("description", "Open Android call settings/forwarding, ringtone settings, call log/dialer, Wi-Fi calling, or a Calendar reminder draft for a scheduled callback.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("screen", JSONObject().put("type", "STRING").put("description", "call_settings, ringtone, call_log, wifi_calling, or calendar_reminder"))
                        .put("title", JSONObject().put("type", "STRING"))
                        .put("notes", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("screen"))
        )

    fun routeTaskToApp(): JSONObject = JSONObject()
        .put("name", "route_task_to_app")
        .put("description", "When the user states a task without naming an app (e.g. 'फ़ोटो भेजो', 'गाना चलाओ', 'ईमेल लिखो', 'कैब', 'खाना'), infer the likeliest app, ask confirmation first, and check if it is installed.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("task_phrase", JSONObject().put("type", "STRING"))
                        .put("confirmed", JSONObject().put("type", "BOOLEAN"))
                )
                .put("required", JSONArray().put("task_phrase"))
        )

    fun checkAppActionSafety(): JSONObject = JSONObject()
        .put("name", "check_app_action_safety")
        .put("description", "Check anti-spam bulk action limits (like/follow/message), sensitive screens (OTP/password/2FA/CAPTCHA/permission/bank), or unsafe incoming message text before acting.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("action_type", JSONObject().put("type", "STRING").put("description", "like, follow, message, screen_check, or unsafe_msg_check"))
                        .put("screen_or_text", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("action_type"))
        )

    fun manageAppControlSettings(): JSONObject = JSONObject()
        .put("name", "manage_app_control_settings")
        .put("description", "Toggle silent_read ('चुपचाप पढ़ो'), require_read_prompt, stay_on_app, mute/unmute notification apps, or save/list/remove saved app routines.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("setting", JSONObject().put("type", "STRING").put("description", "silent_read, require_read_prompt, stay_on_app, mute_app, unmute_app, save_routine, list_routines, or remove_routine"))
                        .put("value", JSONObject().put("type", "STRING"))
                        .put("app_name", JSONObject().put("type", "STRING"))
                        .put("steps", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("setting"))
        )

    fun openMediaOrDraftEmail(): JSONObject = JSONObject()
        .put("name", "open_media_or_draft_email")
        .put("description", "Open a pre-filled email draft (never auto-sent), open Maps destination before booking, or check whether music/media is currently playing.")
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put("mode", JSONObject().put("type", "STRING").put("description", "email_draft, maps_destination, or now_playing"))
                        .put("recipient", JSONObject().put("type", "STRING"))
                        .put("subject", JSONObject().put("type", "STRING"))
                        .put("body", JSONObject().put("type", "STRING"))
                        .put("destination", JSONObject().put("type", "STRING"))
                )
                .put("required", JSONArray().put("mode"))
        )

    fun tellUniqueStory(): JSONObject = JSONObject()
        .put("name", "tell_unique_story")
        .put(
            "description",
            "Fetch a fresh, non-repeating Hindi story across sad, love, suspense, comedy, or motivation categories. Never repeat previous stories."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject().put(
                        "category",
                        JSONObject()
                            .put("type", "STRING")
                            .put("description", "sad, love, suspense, comedy, motivation, or random")
                    )
                )
        )

    fun joyaPatternLock(): JSONObject = JSONObject()
        .put("name", "joya_pattern_lock")
        .put(
            "description",
            "Lock or voice-unlock Joya's internal 3x3 Pattern Lock, check its status, or open Android phone security settings for the OS lock screen."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "action",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "lock_now, unlock_voice, status, or open_phone_security")
                        )
                        .put(
                            "phrase",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "Spoken unlock phrase when action=unlock_voice")
                        )
                )
                .put("required", JSONArray().put("action"))
        )

    fun openApp(): JSONObject = JSONObject()
        .put("name", "open_app")
        .put(
            "description",
            "Launch any installed Android app by exact packageName (e.g., com.google.android.youtube, com.instagram.android) or app display name."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "packageName",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "Android package name or app name to launch")
                        )
                )
                .put("required", JSONArray().put("packageName"))
        )

    fun searchAndCallContact(): JSONObject = JSONObject()
        .put("name", "search_and_call_contact")
        .put(
            "description",
            "Query Android Contacts Provider by contactName (checks READ_CONTACTS and CALL_PHONE permissions first) and initiate a phone call via ACTION_CALL."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "contactName",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "Contact display name or raw phone number to call")
                        )
                )
                .put("required", JSONArray().put("contactName"))
        )

    fun sendGmail(): JSONObject = JSONObject()
        .put("name", "send_gmail")
        .put(
            "description",
            "Open Gmail (or default email client fallback) pre-filled with recipientEmail, subject, and body."
        )
        .put(
            "parameters",
            JSONObject()
                .put("type", "OBJECT")
                .put(
                    "properties",
                    JSONObject()
                        .put(
                            "recipientEmail",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "Recipient email address")
                        )
                        .put(
                            "subject",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "Email subject line")
                        )
                        .put(
                            "body",
                            JSONObject()
                                .put("type", "STRING")
                                .put("description", "Email message body")
                        )
                )
                .put("required", JSONArray().put("recipientEmail").put("subject").put("body"))
        )
}
