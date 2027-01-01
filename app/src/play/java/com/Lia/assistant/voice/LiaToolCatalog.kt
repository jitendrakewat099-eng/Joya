package com.Lia.assistant.voice

import org.json.JSONArray

object LiaToolCatalog {
    fun declarations(): JSONArray = JSONArray().apply {
        put(
            functionDecl(
                name = "open_app",
                description = "Open an installed Android app by display name or exact package name.",
                params = mapOf(
                    "app_name" to "The name of the app to open, e.g. YouTube or Spotify",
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
                description = "Open SMS or WhatsApp composer with a pre-filled message for the user to review and press Send.",
                params = mapOf(
                    "target" to "Contact name or phone number",
                    "message" to "Message text to pre-fill",
                    "channel" to "Either 'whatsapp' or 'sms'"
                ),
                required = listOf("target", "message")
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
                description = "ONLY call when the user EXPLICITLY asks to write/generate a reusable AI prompt. NEVER call for normal chat, stories, or phone actions.",
                params = mapOf(
                    "title" to "Short descriptive title for the prompt",
                    "prompt_text" to "The complete ready-to-use prompt text in the requested language"
                ),
                required = listOf("prompt_text")
            )
        )
        put(
            functionDecl(
                name = "post_instagram_story",
                description = "Open the Instagram Story editor with a selected Photo Picker image and optional song/@mention copied for quick paste. Opens the zero-permission Photo Picker if no photo is selected yet.",
                params = mapOf(
                    "media_uri" to "Optional content:// URI of the selected photo",
                    "music_query" to "Optional song name requested by the user",
                    "mention_handle" to "Optional exact @username to mention on the Story"
                )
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
                description = "Turn supported settings on/off (flashlight, volume, ringer, brightness/auto-rotate when allowed) or open the exact Android Settings panel for Wi-Fi, Bluetooth, Location, and more.",
                params = mapOf(
                    "setting" to "wifi, bluetooth, location, brightness, airplane_mode, auto_rotate, ringer_mode, volume, media_volume, ring_volume, alarm_volume, dnd, battery_saver, flashlight, mobile_data, hotspot, display, notifications, storage, language, apps, privacy, security",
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
        put(ZoyaToolDeclarations.tellUniqueStory())
        put(ZoyaToolDeclarations.joyaPatternLock())
        put(ZoyaToolDeclarations.searchAndCallContact())
        put(ZoyaToolDeclarations.sendGmail())
    }
}
