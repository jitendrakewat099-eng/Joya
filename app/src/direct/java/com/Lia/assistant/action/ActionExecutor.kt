package com.Lia.assistant.action

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.Lia.assistant.agent.social.SocialAgentController
import com.Lia.assistant.agent.whatsapp.WhatsAppAgent
import com.Lia.assistant.agent.whatsapp.WhatsAppUnreadStore
import com.Lia.assistant.voice.AppLockPolicyController
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.OfflineMessageQueue
import com.Lia.assistant.voice.SingleSendGuard
import com.Lia.assistant.voice.ZoyaCallHelper
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

object ActionExecutor {
    suspend fun execute(context: Context, name: String, args: JSONObject): JSONObject {
        return when (name) {
            "open_app" -> {
                val target = args.optString("packageName").ifBlank { args.optString("app_name") }.trim()
                ToolExecutionEngine.openApp(context, target)
            }

            "call_contact" -> {
                val target = args.optString("target").trim()
                if (target.isEmpty()) JSONObject().put("error", "missing_target")
                else when (val lookup = ContactResolver.lookup(context, target)) {
                    is ContactResolver.LookupResult.Found -> {
                        com.Lia.assistant.core.FrequentCallersStore.recordCall(context, lookup.name, lookup.number)
                        JSONObject()
                            .put("result", CommIntents.placeCallOrDial(context, lookup.number))
                            .put("name", lookup.name)
                    }
                    ContactResolver.LookupResult.NoPermission -> JSONObject().put("result", "contacts_permission_required")
                    ContactResolver.LookupResult.NotFound -> JSONObject().put("result", "contact_not_found")
                    is ContactResolver.LookupResult.Ambiguous -> JSONObject().put("result", "contact_ambiguous")
                }
            }

            "message_contact" -> handleMessageContactDirect(context, args)

            "read_screen" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                val lines = svc.readScreen()
                JSONObject().put("result", "ok").put("elements", JSONArray(lines))
            }

            "tap_text" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                val text = args.optString("text").trim()
                if (text.isEmpty()) JSONObject().put("error", "missing_text")
                else {
                    com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("screen_tap", text.take(18), holdMs = 2_500L)
                    JSONObject().put("result", if (svc.tapText(text)) "tapped" else "element_not_found")
                }
            }

            "type_text" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                val text = args.optString("text")
                JSONObject().put("result", if (svc.typeText(text)) "typed" else "no_focused_field")
            }

            "scroll_screen" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                val dir = args.optString("direction", "down")
                com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("swipe_automation", "Scroll $dir", holdMs = 2_500L)
                JSONObject().put("result", if (svc.scrollScreen(dir)) "scrolled" else "nothing_scrollable")
            }

            "go_back" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                JSONObject().put("result", if (svc.goBack()) "done" else "failed")
            }

            "go_home" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                JSONObject().put("result", if (svc.goHome()) "done" else "failed")
            }

            "lock_screen" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject()
                        .put("result", "accessibility_not_enabled")
                        .put("note", "Enable Accessibility Service once so Joya can lock the screen.")
                val locked = svc.lockScreenNow()
                if (locked) {
                    com.Lia.assistant.voice.ZoyaGlowController.triggerAlert(
                        "lock_screen_action",
                        "Screen Locked",
                        holdMs = 3_500L
                    )
                }
                JSONObject()
                    .put("result", if (locked) "screen_locked" else "lock_not_supported")
                    .put(
                        "honesty_note",
                        "Unlocking Android always requires your device's Face Unlock, Fingerprint, or PIN (not a custom voiceprint or static photo)."
                    )
            }

            "execute_social_media_task" -> SocialAgentController.startTask(context, args)
            "social_media_task_control" -> SocialAgentController.controlTask(context, args)
            "post_instagram_story" -> handlePostInstagramStory(context, args)
            "execute_whatsapp_task" -> WhatsAppAgent.execute(context, args)
            "whatsapp_task_control" -> WhatsAppAgent.control(args)

            "get_battery_status" -> DeviceControlHelper.getBatteryStatus(context).also { res ->
                val pct = res.optInt("percent", -1)
                val charging = res.optBoolean("is_charging", false)
                when {
                    pct in 1..20 && !charging ->
                        com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("low_battery", "Battery $pct%", holdMs = 5_000L, playChime = true)
                    charging ->
                        com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("charging_status", "Charging $pct%", holdMs = 4_000L)
                }
            }
            "get_setting_status" -> DeviceControlHelper.getSettingStatus(context, args.optString("setting", "all"))
            "change_setting" -> handleChangeSettingDirect(context, args).also {
                if (args.optString("setting").lowercase().contains("flash") || args.optString("setting").lowercase().contains("torch")) {
                    com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("torch_or_highlight", "Flashlight", holdMs = 3_000L)
                }
            }

            "send_verified_message" -> handleSendVerifiedMessageDirect(args)
            "get_unread_messages" -> handleGetUnreadMessages(args)
            "reply_to_notification" -> handleReplyToNotification(context, args)

            "send_whatsapp_message" -> handleSendWhatsAppMessage(context, args)
            "announce_incoming_call" -> handleAnnounceIncomingCall(context, args)
            "set_app_lock_policy" -> AppLockPolicyController.applyFromTool(context, args).also {
                com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("lock_screen_action", "App Lock", holdMs = 4_000L)
            }
            "web_search" -> com.Lia.assistant.voice.WebSearchService.search(context, args)
            "get_current_time" -> CommonToolHandlers.getCurrentTime()
            "tell_unique_story" -> CommonToolHandlers.tellUniqueStory(context, args)
            "joya_pattern_lock" -> CommonToolHandlers.joyaPatternLock(context, args)
            "set_voice_alarm" -> CommonToolHandlers.setVoiceAlarm(context, args)
            "cancel_voice_alarm" -> CommonToolHandlers.cancelVoiceAlarm(context)
            "get_frequent_callers" -> CommonToolHandlers.getFrequentCallers(context)
            "open_google_search" -> CommonToolHandlers.openGoogleSearch(context, args)
            "get_storage_status" -> MediaAndStoreHandlers.getStorageStatus()
            "play_youtube_video" -> {
                val query = args.optString("query")
                var res = MediaAndStoreHandlers.playYouTubeSong(context, query)
                var attempts = 1
                while (
                    attempts < 3 &&
                    !MediaAndStoreHandlers.isAudioActive(context) &&
                    res.optString("result") in setOf("youtube_opened", "youtube_video_opened")
                ) {
                    delay(1_200L)
                    attempts++
                }
                res.put("audio_active_verified", MediaAndStoreHandlers.isAudioActive(context))
                    .put("attempts", attempts)
            }
            "play_next_song" -> MediaAndStoreHandlers.playQueueStep(context, direction = +1)
            "play_previous_song" -> MediaAndStoreHandlers.playQueueStep(context, direction = -1)
            "play_music" -> {
                val query = args.optString("query")
                var res = if (com.Lia.assistant.data.YouTubeApiKeyStore.hasKey(context)) {
                    MediaAndStoreHandlers.playYouTubeSong(context, query)
                } else {
                    MediaAndStoreHandlers.playMusicQuery(context, query)
                }
                var attempts = 1
                while (
                    attempts < 3 &&
                    !MediaAndStoreHandlers.isAudioActive(context) &&
                    res.optString("result") in setOf("music_player_opened", "youtube_opened", "youtube_video_opened")
                ) {
                    delay(1_200L)
                    attempts++
                }
                res.put("audio_active_verified", MediaAndStoreHandlers.isAudioActive(context))
                    .put("attempts", attempts)
            }
            "download_app" -> MediaAndStoreHandlers.downloadAppFromPlayStore(
                context,
                args.optString("app_name"),
                args.optBoolean("confirmed", false)
            )
            "share_location" -> MediaAndStoreHandlers.shareLocation(
                context,
                args.optString("recipient"),
                args.optBoolean("is_live", false),
                args.optInt("duration_minutes", 60),
                args.optBoolean("confirmed", false)
            )
            "block_number" -> MediaAndStoreHandlers.blockNumber(
                context,
                args.optString("number"),
                args.optString("label"),
                args.optBoolean("confirmed", false)
            )
            "unblock_number" -> MediaAndStoreHandlers.unblockNumber(context, args.optString("number"))
            "get_blocked_numbers" -> MediaAndStoreHandlers.getBlockedNumbers(context)
            "run_health_check" -> CommonToolHandlers.runHealthCheck(context)
            "trigger_emergency_call" -> CommonToolHandlers.triggerEmergencyCall(context)
            "save_custom_command" -> CommonToolHandlers.saveCustomCommand(context, args)
            "manage_shopping_list" -> CommonToolHandlers.manageShoppingList(context, args)
            "log_daily_expense" -> CommonToolHandlers.logDailyExpense(context, args)
            "get_action_log" -> CommonToolHandlers.getActionLog(context)
            "record_voice_correction" -> CommonToolHandlers.recordVoiceCorrection(context, args)
            "get_session_diagnostics" -> CommonToolHandlers.getSessionDiagnostics()
            "get_connection_report" -> CommonToolHandlers.getConnectionReport(context)
            "save_user_rule" -> CommonToolHandlers.saveUserRule(context, args)
            "list_user_rules" -> CommonToolHandlers.listUserRules(context)
            "get_message_reports" -> CommonToolHandlers.getMessageReports(context, args)
            "set_assistant_away_mode" -> CommonToolHandlers.setAssistantAwayMode(context, args)
            "manage_assistant_rule" -> CommonToolHandlers.manageAssistantRule(context, args)
            "clear_message_reports" -> CommonToolHandlers.clearMessageReports(context)
            "preview_outer_theme" -> CommonToolHandlers.previewOuterTheme(args)
            "apply_outer_theme" -> CommonToolHandlers.applyOuterTheme(context, args)
            "undo_outer_theme" -> CommonToolHandlers.undoOuterTheme(context)
            "set_outer_auto_rotate" -> CommonToolHandlers.setOuterAutoRotate(context, args)
            "preview_app_theme" -> CommonToolHandlers.previewAppTheme(args)
            "apply_app_theme" -> CommonToolHandlers.applyAppTheme(context, args)
            "undo_app_theme" -> CommonToolHandlers.undoAppTheme(context)
            "reset_app_theme" -> CommonToolHandlers.resetAppTheme(context)
            "inspect_installed_apps" -> CommonToolHandlers.inspectInstalledApps(context, args)
            "manage_app_action" -> CommonToolHandlers.manageAppAction(context, args)
            "check_download_safety" -> CommonToolHandlers.checkDownloadSafety(context, args)
            "open_chrome_or_downloads" -> CommonToolHandlers.openChromeOrDownloads(context, args)
            "get_app_recommendations" -> CommonToolHandlers.getAppRecommendations(args)
            "place_smart_call" -> CommonToolHandlers.placeSmartCall(context, args)
            "set_call_assistant_mode" -> CommonToolHandlers.setCallAssistantMode(context, args)
            "manage_call_vip_and_lists" -> CommonToolHandlers.manageCallVipAndLists(context, args)
            "log_or_list_call_reports" -> CommonToolHandlers.logOrListCallReports(context, args)
            "check_call_scam_and_audio" -> CommonToolHandlers.checkCallScamAndAudio(context, args)
            "open_call_system_screen" -> CommonToolHandlers.openCallSystemScreen(context, args)
            "route_task_to_app" -> CommonToolHandlers.routeTaskToApp(context, args)
            "check_app_action_safety" -> CommonToolHandlers.checkAppActionSafety(args)
            "manage_app_control_settings" -> CommonToolHandlers.manageAppControlSettings(context, args)
            "open_media_or_draft_email" -> CommonToolHandlers.openMediaOrDraftEmail(context, args)
            "search_and_call_contact" -> ToolExecutionEngine.searchAndCallContact(context, args.optString("contactName"))
            "send_gmail" -> ToolExecutionEngine.sendGmail(
                context = context,
                recipientEmail = args.optString("recipientEmail"),
                subject = args.optString("subject"),
                body = args.optString("body")
            )
            "get_network_health" -> com.Lia.assistant.core.NetworkAndTouchToolHandlers.getNetworkHealth(context, args)
            "manage_network_memory" -> com.Lia.assistant.core.NetworkAndTouchToolHandlers.manageNetworkMemory(context, args)
            "control_screen_touch" -> DirectTouchController.execute(context, args)
            "manage_fast_shortcuts" -> com.Lia.assistant.core.NetworkAndTouchToolHandlers.manageFastShortcuts(context, args)
            "open_phone_tool_screen" -> com.Lia.assistant.core.NetworkAndTouchToolHandlers.openPhoneToolScreen(context, args)
            "manage_notes_and_reminders" -> com.Lia.assistant.core.LifeHubToolHandlers.manageNotesAndReminders(context, args)
            "manage_home_and_shopping" -> com.Lia.assistant.core.LifeHubToolHandlers.manageHomeAndShopping(context, args)
            "manage_money_and_udhar" -> com.Lia.assistant.core.LifeHubToolHandlers.manageMoneyAndUdhar(context, args)
            "manage_cooking_travel_health" -> com.Lia.assistant.core.LifeHubToolHandlers.manageCookingTravelHealth(context, args)
            "manage_modes_people_work" -> com.Lia.assistant.core.LifeHubToolHandlers.manageModesPeopleWork(context, args)
            "instagram_action" -> handleInstagramAction(context, args)
            "enforce_app_guard" -> com.Lia.assistant.voice.AppGuardController.executeFromTool(
                context = context,
                args = args,
                cameraPermissionGranted = com.Lia.assistant.voice.LiveCameraController.hasPermission(context),
                onReturnHome = { NovaAccessibilityService.instance?.goHome() == true },
                onCaptureSnapshot = {
                    com.Lia.assistant.voice.LiveCameraController.capturePhoto(
                        context = context,
                        onFrame = {},
                        onComplete = {}
                    )
                }
            ).also { res ->
                val allowed = res.optBoolean("allowed", false)
                val alertKey = if (!allowed) "critical_alert" else "lock_screen_action"
                com.Lia.assistant.voice.ZoyaGlowController.recordActionPlan(
                    com.Lia.assistant.voice.ZoyaGlowPalette.buildActionPlanJson(
                        wakeWordDetected = false,
                        intent = if (allowed) "unlock_request" else "lock_screen",
                        targetApp = "System",
                        recipientOrTarget = args.optString("foreground_package").ifBlank { "protected_app" }.take(24),
                        glow = com.Lia.assistant.voice.ZoyaGlowPalette.byAlert(alertKey),
                        voiceLine = res.optString("message"),
                        requiresUserConfirmation = !allowed,
                        steps = listOf("evaluate_policy", if (!allowed) "return_home_and_lock" else "allow_access")
                    )
                )
            }

            else -> JSONObject().put("error", "Unknown tool: $name")
        }
    }

    private suspend fun handleSendWhatsAppMessage(context: Context, args: JSONObject): JSONObject {
        val recipient = args.optJSONObject("recipient") ?: JSONObject()
        val name = recipient.optString("name").trim()
        val phone = recipient.optString("phone_e164").trim()
        val messageText = args.optString("message_text").trim()
        val language = args.optString("language", "hinglish")
        val requireConfirmation = args.optBoolean("require_confirmation", true)
        val queueIfOffline = args.optBoolean("queue_if_offline", true)
        val auth = args.optJSONObject("auth_context") ?: JSONObject()
        val speakerRole = auth.optString("speaker_role", "unknown").lowercase()
        val passphraseMatched = auth.optBoolean("passphrase_matched", false)
        val verificationMethod = auth.optString("verification_method", "none").lowercase()

        val targetLabel = name.ifBlank { phone }.ifBlank { "unknown" }
        val actionBlock = ZoyaCallHelper.buildActionBlock(
            app = "WhatsApp",
            intent = "send_whatsapp_message",
            target = targetLabel,
            authRequired = speakerRole == "unknown" || (speakerRole == "owner_jitendra" && verificationMethod == "none"),
            fallbackIfOffline = if (queueIfOffline) "queued_locally_for_retry" else "fail_when_offline"
        )

        if (messageText.isEmpty() || (name.isEmpty() && phone.isEmpty())) {
            return JSONObject()
                .put("result", "missing_recipient_or_message")
                .put("action_block", actionBlock)
        }

        val authorized = when (speakerRole) {
            "owner_jitendra" -> verificationMethod != "none" || passphraseMatched ||
                AppLockPolicyController.isOwnerSessionUnlocked(context)
            "approved_friend" -> verificationMethod != "none" || passphraseMatched
            else -> false
        }
        if (!authorized) {
            return JSONObject()
                .put("result", "auth_required")
                .put("message", "मैसेज भेजने से पहले जितेंद्र का वेरिफ़िकेशन चाहिए।")
                .put("action_block", actionBlock.put("auth_required", true))
        }

        if (requireConfirmation) {
            com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("confirmation_pending", "Confirm $targetLabel".take(22), holdMs = 5_000L)
            return JSONObject()
                .put("result", "confirmation_required")
                .put("recipient", targetLabel)
                .put("message_text", messageText)
                .put("language", language)
                .put("note", "Read recipient and exact message aloud, wait for explicit YES, then call again with require_confirmation=false.")
                .put("action_block", actionBlock)
        }

        if (!NetworkResilience.isOnline(context) && queueIfOffline) {
            val queued = OfflineMessageQueue.enqueue(context, name, phone, messageText, language)
            return JSONObject()
                .put("result", "queued_offline")
                .put("queue_id", queued.id)
                .put("pending_count", OfflineMessageQueue.pendingCount(context))
                .put("note", "नेटवर्क अभी बंद है, मैसेज क़तार में सेव कर दिया गया है।")
                .put("action_block", actionBlock)
        }

        val number = phone.ifBlank {
            when (val lookup = ContactResolver.lookup(context, name)) {
                is ContactResolver.LookupResult.Found -> lookup.number
                ContactResolver.LookupResult.NoPermission -> return JSONObject()
                    .put("result", "contacts_permission_required")
                    .put("note", "Allow Contacts permission to resolve recipient number.")
                    .put("action_block", actionBlock)
                ContactResolver.LookupResult.NotFound -> return JSONObject()
                    .put("result", "contact_not_found")
                    .put("action_block", actionBlock)
                is ContactResolver.LookupResult.Ambiguous -> return JSONObject()
                    .put("result", "contact_ambiguous")
                    .put("action_block", actionBlock)
            }
        }

        val sendGuardKey = phone.ifBlank { name }
        if (!SingleSendGuard.shared.tryAcquireSend("whatsapp", sendGuardKey, messageText)) {
            return JSONObject()
                .put("result", "already_sent_once")
                .put("recipient", targetLabel)
                .put("message_text", messageText)
                .put("note", "This exact message was already dispatched once moments ago; duplicate send blocked.")
                .put("action_block", actionBlock)
        }

        val opened = CommIntents.openWhatsAppComposer(context, number, messageText)
        if (!opened) {
            SingleSendGuard.shared.releaseSend("whatsapp", sendGuardKey, messageText)
            return JSONObject()
                .put("result", "whatsapp_unavailable")
                .put("action_block", actionBlock)
        }

        val svc = NovaAccessibilityService.instance
            ?: run {
                SingleSendGuard.shared.releaseSend("whatsapp", sendGuardKey, messageText)
                return JSONObject()
                    .put("result", "composer_opened")
                    .put("note", "Enable Accessibility Service once for automatic Send tap and 4-point verification.")
                    .put("action_block", actionBlock)
            }

        repeat(8) {
            delay(400L)
            svc.findNodeByText("Continue to chat")?.let { svc.clickNodeOrParent(it) }
            if (svc.findSendButtonNode() != null) {
                return svc.tapSendAndVerify(messageText)
                    .put("recipient", targetLabel)
                    .put("action_block", actionBlock)
                    .also { sendRes ->
                        val verified = sendRes.optBoolean("verified_sent", false)
                        if (!verified) {
                            SingleSendGuard.shared.releaseSend("whatsapp", sendGuardKey, messageText)
                        }
                        val alertKey = if (verified) "auto_reply_sent" else "whatsapp_reply"
                        com.Lia.assistant.voice.ZoyaGlowController.triggerAlert(alertKey, targetLabel.take(20), holdMs = 4_000L)
                    }
            }
        }
        SingleSendGuard.shared.releaseSend("whatsapp", sendGuardKey, messageText)
        return JSONObject()
            .put("result", "composer_opened_send_not_found")
            .put("verified_sent", false)
            .put("action_block", actionBlock)
    }

    @Suppress("DEPRECATION")
    private fun handleAnnounceIncomingCall(context: Context, args: JSONObject): JSONObject {
        val caller = args.optJSONObject("caller") ?: JSONObject()
        val displayName = caller.optString("display_name")
        val phone = caller.optString("phone_e164")
        val ownerNearby = args.optBoolean("owner_nearby", true)
        val template = args.optString("announcement_template", ZoyaCallHelper.DEFAULT_TEMPLATE)
        val callAction = args.optString("call_action", "announce_only").lowercase()
        val lowBandwidth = args.optBoolean("low_bandwidth_mode", true)

        val announcement = ZoyaCallHelper.formatAnnouncement(template, displayName, phone)
        val actionBlock = ZoyaCallHelper.buildActionBlock(
            app = "Phone",
            intent = "announce_incoming_call:$callAction",
            target = displayName.ifBlank { phone }.ifBlank { "अनजान नंबर" },
            authRequired = callAction == "reject",
            fallbackIfOffline = "local_announcement_only"
        )

        val tm = context.getSystemService(TelecomManager::class.java)
        return when (callAction) {
            "announce_only" -> JSONObject()
                .put("result", "announced")
                .put("announcement", announcement)
                .put("owner_nearby", ownerNearby)
                .put("low_bandwidth_mode", lowBandwidth)
                .put("action_block", actionBlock)

            "silence" -> {
                val audioMgr = context.getSystemService(android.media.AudioManager::class.java)
                val silenced = runCatching {
                    audioMgr?.adjustStreamVolume(
                        android.media.AudioManager.STREAM_RING,
                        android.media.AudioManager.ADJUST_MUTE,
                        0
                    )
                    true
                }.getOrDefault(false)
                JSONObject()
                    .put("result", if (silenced) "ring_stream_muted" else "dnd_permission_required")
                    .put("announcement", announcement)
                    .put("note", "If ringer is still ringing on Android 12+, allow Do Not Disturb access or use side volume button.")
                    .put("action_block", actionBlock)
            }

            "reject" -> {
                val hasAnswerPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ANSWER_PHONE_CALLS
                ) == PackageManager.PERMISSION_GRANTED
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasAnswerPerm) {
                    val ended = runCatching { tm?.endCall() == true }.getOrDefault(false)
                    JSONObject()
                        .put("result", if (ended) "call_rejected" else "no_active_ringing_call")
                        .put("announcement", announcement)
                        .put("action_block", actionBlock)
                } else {
                    JSONObject()
                        .put("result", "answer_phone_calls_permission_required")
                        .put("announcement", announcement)
                        .put("note", "Call reject needs ANSWER_PHONE_CALLS permission on Android 9+.")
                        .put("action_block", actionBlock)
                }
            }

            "answer_and_greet" -> {
                val hasAnswerPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ANSWER_PHONE_CALLS
                ) == PackageManager.PERMISSION_GRANTED
                val accepted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasAnswerPerm) {
                    runCatching {
                        tm?.acceptRingingCall()
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
                if (accepted) {
                    runCatching {
                        val audioMgr = context.getSystemService(android.media.AudioManager::class.java)
                        audioMgr?.isSpeakerphoneOn = true
                    }
                }
                JSONObject()
                    .put("result", if (accepted) "call_answered_speaker_attempted_no_uplink_audio" else "in_call_audio_restricted_by_android")
                    .put("call_answered", accepted)
                    .put("has_answer_permission", hasAnswerPerm)
                    .put("announcement", announcement)
                    .put("greeting_script", "नमस्ते, मैं जितेंद्र की असिस्टेंट हूँ। वे अभी बात नहीं कर सकते — बताइए, क्या काम था?")
                    .put("honesty_note_hindi", if (accepted) "जान, मैंने कॉल उठा ली है और स्पीकर चालू करने की कोशिश की है। Android सामान्य ऐप को कॉल की आवाज़ के अंदर बोलने की अनुमति नहीं देता (सिर्फ़ Default Dialer InCallService में ही संभव है)।" else "जान, कॉल उठाने के लिए Settings में Call Permissions (Answer Phone Calls) चालू कर दो।")
                    .put("note", "Android does not allow normal apps to inject AI voice audio directly inside a live cellular phone call without default-dialer InCallService.")
                    .put("action_block", actionBlock)
            }

            else -> JSONObject()
                .put("result", "unknown_call_action")
                .put("action_block", actionBlock)
        }
    }

    private suspend fun handleSendVerifiedMessageDirect(args: JSONObject): JSONObject {
        val svc = NovaAccessibilityService.instance
            ?: return JSONObject().put("result", "accessibility_not_enabled").put("verified_sent", false)
        val message = args.optString("message")
        val pkg = svc.activePackageName()
        if (message.isNotBlank() && !SingleSendGuard.shared.tryAcquireSend(pkg.ifBlank { "active_chat" }, pkg.ifBlank { "current" }, message)) {
            return JSONObject()
                .put("result", "already_sent_once")
                .put("verified_sent", false)
                .put("active_package", pkg)
                .put("note", "This exact message was already sent once moments ago.")
        }
        val typeFirst = args.optBoolean("type_first", message.isNotBlank())
        if (typeFirst && message.isNotBlank()) {
            val typed = svc.typeText(message)
            if (!typed) {
                SingleSendGuard.shared.releaseSend(pkg.ifBlank { "active_chat" }, pkg.ifBlank { "current" }, message)
                return JSONObject()
                    .put("result", "input_field_not_found")
                    .put("verified_sent", false)
            }
            delay(250L)
        }
        val res = svc.tapSendAndVerify(message)
        if (!res.optBoolean("verified_sent", false) && message.isNotBlank()) {
            SingleSendGuard.shared.releaseSend(pkg.ifBlank { "active_chat" }, pkg.ifBlank { "current" }, message)
        }
        return res.put("active_package", pkg)
    }

    private fun handleGetUnreadMessages(args: JSONObject): JSONObject {
        val appFilter = args.optString("app", "all")
        val items = WhatsAppUnreadStore.listForApp(appFilter)
        return JSONObject()
            .put("result", "ok")
            .put("count", items.size)
            .put("messages", WhatsAppUnreadStore.toJsonArray(items))
    }

    private fun handleReplyToNotification(context: Context, args: JSONObject): JSONObject {
        val sender = args.optString("sender").trim()
        val appFilter = args.optString("app", "all")
        val replyText = args.optString("reply_text")
        val confirmedSensitive = args.optBoolean("confirmed_sensitive", false)
        if (sender.isEmpty() || replyText.isBlank()) {
            return JSONObject().put("error", "missing_sender_or_reply")
        }
        val entry = WhatsAppUnreadStore.findForReply(sender, appFilter)
            ?: return JSONObject().put("result", "no_quick_reply_notification")
        if (entry.sensitive && !confirmedSensitive) {
            return JSONObject()
                .put("result", "confirmation_required_sensitive")
                .put("sender", entry.sender)
                .put("app", entry.appLabel)
                .put("note", "This message involves money, OTP, password, bank, or private info. Ask the user for explicit YES before sending.")
        }
        if (!SingleSendGuard.shared.tryAcquireSend(entry.appLabel, entry.sender, replyText)) {
            return JSONObject()
                .put("result", "already_sent_once")
                .put("sender", entry.sender)
                .put("app", entry.appLabel)
                .put("note", "Duplicate notification reply blocked so it is only sent once.")
        }
        val sent = WhatsAppUnreadStore.sendNotificationReply(context, entry, replyText)
        if (!sent) {
            SingleSendGuard.shared.releaseSend(entry.appLabel, entry.sender, replyText)
        }
        return JSONObject()
            .put("result", if (sent) "reply_sent" else "reply_failed")
            .put("sender", entry.sender)
            .put("app", entry.appLabel)
    }

    private suspend fun handleChangeSettingDirect(context: Context, args: JSONObject): JSONObject {
        val rawSetting = args.optString("setting")
        val rawValue = args.optString("value", "open")
        val key = DeviceControlHelper.normalizeSettingKey(rawSetting)
        val base = DeviceControlHelper.applyDirectOrOpenPanel(context, key, rawValue)
        val desiredOn = DeviceControlHelper.parseBooleanValue(rawValue)
        if (!DeviceControlHelper.isOsRestrictedToggle(key) || desiredOn == null) {
            return base
        }

        val svc = NovaAccessibilityService.instance
            ?: return base.put("note", "Settings panel opened. Enable Accessibility for automatic toggle taps.")

        val currentBefore = DeviceControlHelper.getSettingStatus(context, key)
        val alreadyMatches = when {
            currentBefore.has("enabled") && currentBefore.opt("enabled") is Boolean ->
                currentBefore.optBoolean("enabled") == desiredOn
            currentBefore.optString("enabled") == "on" -> desiredOn
            currentBefore.optString("enabled") == "off" -> !desiredOn
            else -> false
        }
        if (alreadyMatches) {
            return JSONObject()
                .put("result", "already_set")
                .put("setting", key)
                .put("enabled", desiredOn)
        }

        val labels = when (key) {
            "wifi" -> listOf("Wi-Fi", "Use Wi-Fi", "Wi‑Fi", "WLAN")
            "bluetooth" -> listOf("Use Bluetooth", "Bluetooth")
            "location" -> listOf("Use location", "Location")
            "airplane_mode" -> listOf("Airplane mode", "Flight mode")
            "battery_saver" -> listOf("Use Battery Saver", "Battery Saver", "Turn on now")
            else -> listOf(key.replace('_', ' '))
        }
        repeat(4) {
            delay(350L)
            for (label in labels) {
                if (svc.tapText(label)) {
                    delay(250L)
                    return DeviceControlHelper.getSettingStatus(context, key)
                        .put("result", "toggled_via_accessibility")
                        .put("requested_enabled", desiredOn)
                }
            }
        }
        return base.put("result", "panel_opened_toggle_not_found")
    }

    private suspend fun handleMessageContactDirect(context: Context, args: JSONObject): JSONObject {
        val target = args.optString("target").trim()
        val message = args.optString("message")
        val channel = args.optString("channel", "sms").lowercase()
        if (target.isEmpty()) return JSONObject().put("error", "missing_target")

        val lookup = ContactResolver.lookup(context, target)
        if (lookup !is ContactResolver.LookupResult.Found) {
            return when (lookup) {
                ContactResolver.LookupResult.NoPermission -> JSONObject().put("result", "contacts_permission_required")
                ContactResolver.LookupResult.NotFound -> JSONObject().put("result", "contact_not_found")
                is ContactResolver.LookupResult.Ambiguous -> JSONObject().put("result", "contact_ambiguous")
            }
        }

        val isWhatsApp = channel.contains("whatsapp")
        val appKey = if (isWhatsApp) "whatsapp" else "sms"
        if (message.isNotBlank() && !SingleSendGuard.shared.tryAcquireSend(appKey, lookup.name.ifBlank { lookup.number }, message)) {
            return JSONObject()
                .put("result", "already_sent_once")
                .put("name", lookup.name)
                .put("channel", appKey)
                .put("note", "Duplicate send blocked so this message is sent only once.")
        }

        val opened = if (isWhatsApp) {
            CommIntents.openWhatsAppComposer(context, lookup.number, message)
        } else {
            CommIntents.openSmsComposer(context, lookup.number, message)
        }
        if (!opened) {
            SingleSendGuard.shared.releaseSend(appKey, lookup.name.ifBlank { lookup.number }, message)
            return JSONObject().put("result", "composer_unavailable")
        }

        val svc = NovaAccessibilityService.instance
            ?: run {
                SingleSendGuard.shared.releaseSend(appKey, lookup.name.ifBlank { lookup.number }, message)
                return JSONObject().put("result", "composer_opened").put("name", lookup.name)
            }

        repeat(8) {
            delay(400L)
            if (isWhatsApp) {
                svc.findNodeByText("Continue to chat")?.let { svc.clickNodeOrParent(it) }
            }
            if (svc.findSendButtonNode() != null) {
                val verify = svc.tapSendAndVerify(message)
                if (!verify.optBoolean("verified_sent", false)) {
                    SingleSendGuard.shared.releaseSend(appKey, lookup.name.ifBlank { lookup.number }, message)
                }
                return verify
                    .put("name", lookup.name)
                    .put("channel", appKey)
            }
        }
        SingleSendGuard.shared.releaseSend(appKey, lookup.name.ifBlank { lookup.number }, message)
        return JSONObject()
            .put("result", "composer_opened_send_not_found")
            .put("verified_sent", false)
            .put("name", lookup.name)
    }

    /**
     * Executes Instagram / Install actions strictly via configured resource IDs and labels
     * (`InstagramSelectors`), verifying post-tap state and scrolling once before failing honestly.
     */
    private suspend fun handleInstagramAction(context: Context, args: JSONObject): JSONObject {
        val action = args.optString("action").trim().lowercase()
        val confirmed = args.optBoolean("confirmed", false)
        val svc = NovaAccessibilityService.instance
        if (svc == null) {
            if (action == "share_to_story") {
                return handlePostInstagramStory(context, args)
            }
            return JSONObject()
                .put("result", "accessibility_not_enabled")
                .put("action", action)
                .put("note", "Enable Accessibility Service once so Joya can read and tap buttons safely.")
        }

        return when (action) {
            "next_reel", "prev_reel" -> {
                val ok = svc.performSwipe(action)
                com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("swipe_automation", action, holdMs = 2_000L)
                JSONObject()
                    .put("result", if (ok) "swiped" else "swipe_failed")
                    .put("action", action)
                    .put("task_format", "कार्य: स्वाइप | ऐप: Instagram | टेक्स्ट: $action")
            }

            "like_reel" -> {
                val likeSpec = com.Lia.assistant.core.InstagramSelectors.loadLike(context)
                if (svc.isAnyLabelVisible(com.Lia.assistant.core.InstagramSelectors.DEFAULT_LIKED_INDICATORS)) {
                    return JSONObject()
                        .put("result", "already_liked")
                        .put("verified", true)
                        .put("task_format", "कार्य: लाइक | ऐप: Instagram | टेक्स्ट: पहले से लाइक है")
                }
                var node = svc.findNodeBySelector(likeSpec)
                if (node == null) {
                    svc.scrollScreen("down")
                    delay(450L)
                    node = svc.findNodeBySelector(likeSpec)
                }
                if (node == null) {
                    return JSONObject()
                        .put("result", "like_button_not_found")
                        .put("verified", false)
                        .put("note", "Like button not found on screen — scrolled once and stopped without guessing coordinates.")
                }
                val tapped = svc.clickNodeOrParent(node)
                delay(450L)
                val verified = svc.isAnyLabelVisible(com.Lia.assistant.core.InstagramSelectors.DEFAULT_LIKED_INDICATORS)
                com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("instagram_dm", "Reel Liked", holdMs = 2_500L)
                JSONObject()
                    .put("result", if (verified) "liked_verified" else if (tapped) "tapped_unverified" else "tap_failed")
                    .put("verified", verified)
                    .put("task_format", "कार्य: लाइक | ऐप: Instagram | टेक्स्ट: ${if (verified) "लाइक हो गया" else "जाँच लें"}")
            }

            "share_to_story" -> {
                val musicQuery = args.optString("music_query").ifBlank { args.optString("song") }.trim()
                val mentionHandle = args.optString("mention_handle").ifBlank { args.optString("mention") }.trim()
                val mediaUri = args.optString("media_uri").trim()
                val autoPost = args.optBoolean("auto_post", true)

                if (mediaUri.isNotEmpty() || com.Lia.assistant.core.SelectedStoryMediaStore.selectedUri.value != null) {
                    return handlePostInstagramStory(
                        context,
                        JSONObject()
                            .put("media_uri", mediaUri)
                            .put("music_query", musicQuery)
                            .put("mention_handle", mentionHandle)
                            .put("auto_post", autoPost)
                    )
                }

                // Fallback: user is already on a Reel/Post in Instagram and wants it shared to Story right away
                val shareSpec = com.Lia.assistant.core.InstagramSelectors.loadShare(context)
                val shareNode = svc.findNodeBySelector(shareSpec)
                    ?: return handlePostInstagramStory(
                        context,
                        JSONObject()
                            .put("music_query", musicQuery)
                            .put("mention_handle", mentionHandle)
                            .put("auto_post", autoPost)
                    )
                svc.clickNodeOrParent(shareNode)
                delay(650L)
                val storySpec = com.Lia.assistant.core.InstagramSelectors.loadAddToStory(context)
                val storyNode = svc.findNodeBySelector(storySpec)
                    ?: return JSONObject().put("result", "add_to_story_button_not_found").put("verified", false)
                val tapped = svc.clickNodeOrParent(storyNode)
                if (!tapped) {
                    return JSONObject().put("result", "tap_failed").put("verified", false)
                }
                val autoRes = com.Lia.assistant.agent.social.InstagramStoryAutomator.applyStickersAndMaybePost(
                    context = context,
                    svc = svc,
                    musicQuery = musicQuery,
                    mentionHandle = mentionHandle,
                    autoPost = autoPost
                )
                val posted = autoRes.optBoolean("story_posted", false)
                autoRes
                    .put("result", if (posted) "story_posted" else "story_editor_opened")
                    .put("task_format", "कार्य: स्टोरी में जोड़ें | ऐप: Instagram | टेक्स्ट: ${if (posted) "पोस्ट हो गई" else "तैयार है"}")
            }

            "install_app" -> {
                if (!confirmed) {
                    com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("confirmation_pending", "Confirm Install", holdMs = 4_000L)
                    return JSONObject()
                        .put("result", "confirmation_required")
                        .put("action", "install_app")
                        .put("note", "Ask Jitendra for explicit YES before installing, then call again with confirmed=true.")
                }
                val installSpec = com.Lia.assistant.core.InstagramSelectors.loadInstall(context)
                var node = svc.findNodeBySelector(installSpec)
                if (node == null) {
                    svc.scrollScreen("down")
                    delay(450L)
                    node = svc.findNodeBySelector(installSpec)
                }
                if (node == null) {
                    return JSONObject().put("result", "install_button_not_found").put("verified", false)
                }
                val tapped = svc.clickNodeOrParent(node)
                JSONObject()
                    .put("result", if (tapped) "install_tapped" else "tap_failed")
                    .put("task_format", "कार्य: इंस्टॉल | ऐप: Play Store/Instagram | टेक्स्ट: बटन दबाया गया")
            }

            else -> JSONObject().put("result", "unknown_instagram_action").put("action", action)
        }
    }

    private suspend fun handlePostInstagramStory(context: Context, args: JSONObject): JSONObject {
        val storyArgs = JSONObject()
            .put("platform", "INSTAGRAM")
            .put("action", "CREATE_STORY")
            .put("mode", "PUBLISH")
            .put("media_uri", args.optString("media_uri").trim())
            .put("music_query", args.optString("music_query").ifBlank { args.optString("song") }.trim())
            .put("mention_handle", args.optString("mention_handle").ifBlank { args.optString("mention") }.trim())
            .put("auto_post", args.optBoolean("auto_post", true))
        return SocialAgentController.startTask(context, storyArgs)
    }
}
