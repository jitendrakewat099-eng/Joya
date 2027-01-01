package com.Lia.assistant.voice

import org.json.JSONArray

object LiaToolCatalog {
    fun declarations(): JSONArray = JSONArray().apply {
        put(
            functionDecl(
                name = "open_app",
                description = "Open an installed Android app by display name or exact package name.",
                params = mapOf(
                    "app_name" to "App display name (e.g. YouTube, Instagram)",
                    "packageName" to "Optional exact Android package name"
                ),
                required = emptyList()
            )
        )
        put(
            functionDecl(
                name = "call_contact",
                description = "Place a phone call or open the dialer for a contact name or phone number.",
                params = mapOf("target" to "Contact name or phone number"),
                required = listOf("target")
            )
        )
        put(
            functionDecl(
                name = "message_contact",
                description = "Send an SMS or WhatsApp message to a contact or phone number.",
                params = mapOf(
                    "target" to "Contact name or phone number",
                    "message" to "Message text",
                    "channel" to "'whatsapp' or 'sms'"
                ),
                required = listOf("target", "message")
            )
        )
        put(
            functionDecl(
                name = "read_screen",
                description = "Read visible UI elements on the active screen via Accessibility.",
                params = emptyMap()
            )
        )
        put(
            functionDecl(
                name = "tap_text",
                description = "Tap a button or element matching the given visible text.",
                params = mapOf("text" to "Visible label or content description"),
                required = listOf("text")
            )
        )
        put(
            functionDecl(
                name = "type_text",
                description = "Type text into the currently focused input field.",
                params = mapOf("text" to "Text to type"),
                required = listOf("text")
            )
        )
        put(
            functionDecl(
                name = "scroll_screen",
                description = "Scroll the active screen down or up.",
                params = mapOf("direction" to "'down' or 'up'")
            )
        )
        put(functionDecl(name = "go_back", description = "Press the Android Back button."))
        put(functionDecl(name = "go_home", description = "Return to the Android home screen."))
        put(
            functionDecl(
                name = "lock_screen",
                description = "Lock the phone screen immediately via Android Accessibility (Android 9+). Unlocking always requires the device's own Face/Fingerprint/PIN."
            )
        )
        put(
            functionDecl(
                name = "execute_social_media_task",
                description = "Prepare or publish an Instagram or Facebook post, reel, or story. For CREATE_STORY on Instagram, runs immediately when the user orders it (opens photo picker if no photo is selected yet, adds optional music_query and mention_handle, and posts directly when auto_post='true').",
                params = mapOf(
                    "platform" to "INSTAGRAM or FACEBOOK",
                    "action" to "CREATE_POST, CREATE_REEL, CREATE_STORY, or TEXT_POST",
                    "media_uri" to "content:// URI selected/shared to Joya",
                    "caption" to "Post caption text",
                    "music_query" to "Optional song name to add to the Story",
                    "mention_handle" to "Optional @handle to mention on the Story (exact spelling)",
                    "auto_post" to "true to tap Your Story directly without asking again",
                    "mode" to "DRAFT or PUBLISH",
                    "target_account" to "Optional target handle"
                ),
                required = listOf("platform", "action", "mode")
            )
        )
        put(
            functionDecl(
                name = "post_instagram_story",
                description = "Post an Instagram Story immediately when the user says 'स्टोरी लगाओ' / 'फोटो सेलेक्ट करके स्टोरी लगा दो' / 'इसी गाने पर लगा दो' / 'मेंशन कर दो'. If no photo is selected yet, opens the zero-permission Photo Picker sheet automatically. Never ask for extra confirmation when the user explicitly ordered a Story.",
                params = mapOf(
                    "media_uri" to "Optional content:// URI of the selected photo",
                    "music_query" to "Optional exact song name requested by the user",
                    "mention_handle" to "Optional exact @username to mention on the Story",
                    "auto_post" to "true (default) to add stickers and tap Your Story immediately"
                )
            )
        )
        put(
            functionDecl(
                name = "social_media_task_control",
                description = "Control an active social media task. ONLY call command='CONFIRM' after the user has explicitly said yes to publishing.",
                params = mapOf(
                    "command" to "CONFIRM, REJECT, RESUME, CANCEL, or STATUS",
                    "task_id" to "Active task ID"
                ),
                required = listOf("command")
            )
        )
        put(
            functionDecl(
                name = "execute_whatsapp_task",
                description = "Run a WhatsApp helper action such as reading unread notifications, sending a message, reading/searching/muting/unmuting a chat, or marking read.",
                params = mapOf(
                    "action" to "READ_UNREAD, SEND_MESSAGE, READ_CHAT, SEARCH_CHAT, MUTE_CHAT, UNMUTE_CHAT, or MARK_READ",
                    "target" to "Contact name or phone number",
                    "message" to "Message text for SEND_MESSAGE"
                ),
                required = listOf("action")
            )
        )
        put(
            functionDecl(
                name = "whatsapp_task_control",
                description = "Control or confirm a pending WhatsApp task. Only call CONFIRM after the user explicitly says yes.",
                params = mapOf(
                    "command" to "CONFIRM, CANCEL, or STATUS",
                    "task_id" to "Task ID"
                ),
                required = listOf("command")
            )
        )
        put(
            functionDecl(
                name = "build_website",
                description = "Launch the 3D Website Forge to design and generate a live interactive animated website from a prompt.",
                params = mapOf("prompt" to "Detailed description of the website to build"),
                required = listOf("prompt")
            )
        )
        put(
            functionDecl(
                name = "send_prompt_to_chat",
                description = "ONLY call when the user EXPLICITLY asks to write/generate a reusable AI prompt. NEVER call for normal chat, stories, captions, or phone actions.",
                params = mapOf(
                    "title" to "Short descriptive title for the prompt",
                    "prompt_text" to "The complete ready-to-use prompt text in the requested language"
                ),
                required = listOf("prompt_text")
            )
        )
        put(
            functionDecl(
                name = "get_battery_status",
                description = "Check the phone's current battery percentage, charging status, charge source, battery saver state, and temperature."
            )
        )
        put(
            functionDecl(
                name = "get_setting_status",
                description = "Inspect the current state of any phone setting (or all settings at once).",
                params = mapOf(
                    "setting" to "wifi, bluetooth, location, brightness, airplane_mode, auto_rotate, ringer_mode, volume, media_volume, ring_volume, alarm_volume, dnd, battery_saver, flashlight, or all"
                )
            )
        )
        put(
            functionDecl(
                name = "change_setting",
                description = "Turn a phone setting on/off, adjust brightness or volume, or open its exact Settings panel/screen.",
                params = mapOf(
                    "setting" to "wifi, bluetooth, location, brightness, airplane_mode, auto_rotate, ringer_mode, volume, media_volume, ring_volume, alarm_volume, dnd, battery_saver, flashlight, mobile_data, hotspot, display, notifications, accessibility, storage, language, apps, privacy, security",
                    "value" to "on, off, open, auto, manual, up, down, mute, unmute, vibrate, silent, normal, or 0-100"
                ),
                required = listOf("setting")
            )
        )
        put(
            functionDecl(
                name = "enter_quiet_mode",
                description = "Stay completely silent for the requested number of minutes (default 10 if unspecified) while continuing to listen quietly until the timer ends or the user says wake up / come back.",
                params = mapOf(
                    "minutes" to "Number of minutes to stay silent (integer as string, default 10)"
                )
            )
        )
        put(
            functionDecl(
                name = "control_camera",
                description = "Control the live camera in the background without interrupting voice: turn on/off, switch front/back, zoom in/out, capture a photo, start/stop background video recording (video-only MP4 so voice mic is uninterrupted), or ignore an object.",
                params = mapOf(
                    "action" to "on, off, front, back, zoom_in, zoom_out, photo, video_start, video_stop, or ignore"
                ),
                required = listOf("action")
            )
        )
        put(
            functionDecl(
                name = "send_verified_message",
                description = "Type (optional) and tap the real Send button next to the input box (never keyboard Enter) in WhatsApp, Instagram, Messenger, Telegram, or SMS, then run 4 verification checks (input empty, bottom visible, clock/tick status, still present 2s later with no error).",
                params = mapOf(
                    "message" to "Exact message text to send and verify",
                    "type_first" to "true to type into the input box before tapping Send, false if already typed"
                ),
                required = listOf("message")
            )
        )
        put(
            functionDecl(
                name = "get_unread_messages",
                description = "Read unread incoming message notifications from WhatsApp, Instagram, Messenger, Telegram, and SMS with exact text, sender, media type, and sensitivity flag.",
                params = mapOf(
                    "app" to "all, whatsapp, instagram, messenger, telegram, or sms"
                )
            )
        )
        put(
            functionDecl(
                name = "reply_to_notification",
                description = "Reply directly into the same chat via Android notification reply (RemoteInput). Never auto-reply to sensitive money/OTP/password/bank messages without explicit user confirmation.",
                params = mapOf(
                    "sender" to "Sender display name",
                    "app" to "whatsapp, instagram, messenger, telegram, sms, or all",
                    "reply_text" to "Exact reply message text",
                    "confirmed_sensitive" to "true ONLY after explicit user YES on a sensitive message"
                ),
                required = listOf("sender", "reply_text")
            )
        )
        put(ZoyaToolDeclarations.sendWhatsAppMessage())
        put(ZoyaToolDeclarations.announceIncomingCall())
        put(ZoyaToolDeclarations.setAppLockPolicy())
        put(ZoyaToolDeclarations.webSearch())
        put(ZoyaToolDeclarations.enforceAppGuard())
        put(ZoyaToolDeclarations.getCurrentTime())
        put(ZoyaToolDeclarations.setVoiceAlarm())
        put(ZoyaToolDeclarations.cancelVoiceAlarm())
        put(ZoyaToolDeclarations.getFrequentCallers())
        put(ZoyaToolDeclarations.openGoogleSearch())
        put(ZoyaToolDeclarations.getStorageStatus())
        put(ZoyaToolDeclarations.playYouTubeVideo())
        put(ZoyaToolDeclarations.playNextSong())
        put(ZoyaToolDeclarations.playPreviousSong())
        put(ZoyaToolDeclarations.playMusic())
        put(ZoyaToolDeclarations.downloadApp())
        put(ZoyaToolDeclarations.shareLocation())
        put(ZoyaToolDeclarations.blockNumber())
        put(ZoyaToolDeclarations.unblockNumber())
        put(ZoyaToolDeclarations.getBlockedNumbers())
        put(ZoyaToolDeclarations.runHealthCheck())
        put(ZoyaToolDeclarations.triggerEmergencyCall())
        put(ZoyaToolDeclarations.saveCustomCommand())
        put(ZoyaToolDeclarations.manageShoppingList())
        put(ZoyaToolDeclarations.logDailyExpense())
        put(ZoyaToolDeclarations.getActionLog())
        put(ZoyaToolDeclarations.recordVoiceCorrection())
        put(ZoyaToolDeclarations.getSessionDiagnostics())
        put(ZoyaToolDeclarations.getConnectionReport())
        put(ZoyaToolDeclarations.saveUserRule())
        put(ZoyaToolDeclarations.listUserRules())
        put(ZoyaToolDeclarations.getMessageReports())
        put(ZoyaToolDeclarations.setAssistantAwayMode())
        put(ZoyaToolDeclarations.manageAssistantRule())
        put(ZoyaToolDeclarations.clearMessageReports())
        put(ZoyaToolDeclarations.previewOuterTheme())
        put(ZoyaToolDeclarations.applyOuterTheme())
        put(ZoyaToolDeclarations.undoOuterTheme())
        put(ZoyaToolDeclarations.setOuterAutoRotate())
        put(ZoyaToolDeclarations.previewAppTheme())
        put(ZoyaToolDeclarations.applyAppTheme())
        put(ZoyaToolDeclarations.undoAppTheme())
        put(ZoyaToolDeclarations.resetAppTheme())
        put(ZoyaToolDeclarations.inspectInstalledApps())
        put(ZoyaToolDeclarations.manageAppAction())
        put(ZoyaToolDeclarations.checkDownloadSafety())
        put(ZoyaToolDeclarations.openChromeOrDownloads())
        put(ZoyaToolDeclarations.getAppRecommendations())
        put(ZoyaToolDeclarations.placeSmartCall())
        put(ZoyaToolDeclarations.setCallAssistantMode())
        put(ZoyaToolDeclarations.manageCallVipAndLists())
        put(ZoyaToolDeclarations.logOrListCallReports())
        put(ZoyaToolDeclarations.checkCallScamAndAudio())
        put(ZoyaToolDeclarations.openCallSystemScreen())
        put(ZoyaToolDeclarations.routeTaskToApp())
        put(ZoyaToolDeclarations.checkAppActionSafety())
        put(ZoyaToolDeclarations.manageAppControlSettings())
        put(ZoyaToolDeclarations.openMediaOrDraftEmail())
        put(NetworkAndTouchDeclarations.getNetworkHealth())
        put(NetworkAndTouchDeclarations.manageNetworkMemory())
        put(NetworkAndTouchDeclarations.controlScreenTouch())
        put(NetworkAndTouchDeclarations.manageFastShortcuts())
        put(NetworkAndTouchDeclarations.openPhoneToolScreen())
        put(LifeHubDeclarations.manageNotesAndReminders())
        put(LifeHubDeclarations.manageHomeAndShopping())
        put(LifeHubDeclarations.manageMoneyAndUdhar())
        put(LifeHubDeclarations.manageCookingTravelHealth())
        put(LifeHubDeclarations.manageModesPeopleWork())
        put(
            functionDecl(
                name = "instagram_action",
                description = "Control Instagram using configured button selectors (no random coordinates). like_reel, next_reel, prev_reel, and share_to_story run directly when ordered; install_app still requires confirmed=true after explicit user YES.",
                params = mapOf(
                    "action" to "like_reel, next_reel, prev_reel, share_to_story, or install_app",
                    "media_uri" to "Optional content:// URI for share_to_story",
                    "music_query" to "Optional song name for share_to_story",
                    "mention_handle" to "Optional exact @handle to mention on the story",
                    "auto_post" to "true (default) to post story directly without re-asking",
                    "confirmed" to "true ONLY after explicit user YES for install_app"
                ),
                required = listOf("action")
            )
        )
        put(ZoyaToolDeclarations.tellUniqueStory())
        put(ZoyaToolDeclarations.joyaPatternLock())
        put(ZoyaToolDeclarations.searchAndCallContact())
        put(ZoyaToolDeclarations.sendGmail())
    }
}
