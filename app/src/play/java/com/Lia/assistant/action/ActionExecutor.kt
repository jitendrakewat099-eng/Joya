package com.Lia.assistant.action

import android.content.Context
import com.Lia.assistant.voice.AppLockPolicyController
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.OfflineMessageQueue
import com.Lia.assistant.voice.SingleSendGuard
import com.Lia.assistant.voice.ZoyaCallHelper
import org.json.JSONObject

object ActionExecutor {
    suspend fun execute(context: Context, name: String, args: JSONObject): JSONObject {
        return when (name) {
            "open_app" -> {
                val query = args.optString("app_name").trim()
                if (query.isEmpty()) {
                    JSONObject().put("error", "missing_app_name")
                } else {
                    when (val res = AppLauncher.launch(context, query)) {
                        is AppLauncher.Result.Launched -> JSONObject()
                            .put("result", "opened")
                            .put("app", res.label)
                        is AppLauncher.Result.NotFound -> JSONObject()
                            .put("result", "app_not_found")
                            .put("query", res.query)
                        is AppLauncher.Result.Failed -> JSONObject()
                            .put("error", res.reason)
                    }
                }
            }

            "call_contact" -> {
                val target = args.optString("target").trim()
                if (target.isEmpty()) {
                    JSONObject().put("error", "missing_target")
                } else {
                    when (val lookup = ContactResolver.lookup(context, target)) {
                        is ContactResolver.LookupResult.Found -> {
                            com.Lia.assistant.core.FrequentCallersStore.recordCall(context, lookup.name, lookup.number)
                            val status = CommIntents.placeCallOrDial(context, lookup.number)
                            JSONObject()
                                .put("result", status)
                                .put("name", lookup.name)
                        }
                        ContactResolver.LookupResult.NoPermission -> JSONObject()
                            .put("result", "contacts_permission_required")
                        ContactResolver.LookupResult.NotFound -> JSONObject()
                            .put("result", "contact_not_found")
                        is ContactResolver.LookupResult.Ambiguous -> JSONObject()
                            .put("result", "contact_ambiguous")
                    }
                }
            }

            "message_contact" -> {
                val target = args.optString("target").trim()
                val message = args.optString("message")
                val channel = args.optString("channel", "sms").lowercase()
                if (target.isEmpty()) {
                    JSONObject().put("error", "missing_target")
                } else {
                    when (val lookup = ContactResolver.lookup(context, target)) {
                        is ContactResolver.LookupResult.Found -> {
                            val appKey = if (channel.contains("whatsapp")) "whatsapp" else "sms"
                            if (message.isNotBlank() && !SingleSendGuard.shared.tryAcquireSend(appKey, lookup.name.ifBlank { lookup.number }, message)) {
                                return JSONObject()
                                    .put("result", "already_sent_once")
                                    .put("name", lookup.name)
                                    .put("channel", appKey)
                                    .put("note", "Duplicate send blocked so this message is opened only once.")
                            }
                            val opened = if (channel.contains("whatsapp")) {
                                CommIntents.openWhatsAppComposer(context, lookup.number, message)
                            } else {
                                CommIntents.openSmsComposer(context, lookup.number, message)
                            }
                            if (!opened) {
                                SingleSendGuard.shared.releaseSend(appKey, lookup.name.ifBlank { lookup.number }, message)
                            }
                            JSONObject()
                                .put("result", if (opened) "composer_opened" else "composer_unavailable")
                                .put("name", lookup.name)
                                .put("channel", appKey)
                                .put("note", "User must tap Send.")
                        }
                        ContactResolver.LookupResult.NoPermission -> JSONObject()
                            .put("result", "contacts_permission_required")
                        ContactResolver.LookupResult.NotFound -> JSONObject()
                            .put("result", "contact_not_found")
                        is ContactResolver.LookupResult.Ambiguous -> JSONObject()
                            .put("result", "contact_ambiguous")
                    }
                }
            }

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
            "change_setting" -> DeviceControlHelper.applyDirectOrOpenPanel(
                context,
                args.optString("setting"),
                args.optString("value", "open")
            ).also {
                if (args.optString("setting").lowercase().contains("flash") || args.optString("setting").lowercase().contains("torch")) {
                    com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("torch_or_highlight", "Flashlight", holdMs = 3_000L)
                }
            }

            "send_whatsapp_message" -> handleSendWhatsAppMessagePlay(context, args)
            "announce_incoming_call" -> handleAnnounceIncomingCallPlay(args)
            "set_app_lock_policy" -> AppLockPolicyController.applyFromTool(context, args)
                .put(
                    "play_edition_note",
                    "Policy saved locally. Google Play edition cannot block third-party apps via Accessibility/Overlay."
                ).also {
                    com.Lia.assistant.voice.ZoyaGlowController.triggerAlert("lock_screen_action", "Policy Saved", holdMs = 4_000L)
                }
            "web_search" -> com.Lia.assistant.voice.WebSearchService.search(context, args)
            "get_current_time" -> CommonToolHandlers.getCurrentTime()
            "set_voice_alarm" -> CommonToolHandlers.setVoiceAlarm(context, args)
            "cancel_voice_alarm" -> CommonToolHandlers.cancelVoiceAlarm(context)
            "get_frequent_callers" -> CommonToolHandlers.getFrequentCallers(context)
            "open_google_search" -> CommonToolHandlers.openGoogleSearch(context, args)
            "get_storage_status" -> MediaAndStoreHandlers.getStorageStatus()
            "play_youtube_video" -> MediaAndStoreHandlers.openYouTubeQuery(context, args.optString("query"))
            "play_music" -> MediaAndStoreHandlers.playMusicQuery(context, args.optString("query"))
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
            "enforce_app_guard" -> com.Lia.assistant.voice.AppGuardController.executeFromTool(
                context = context,
                args = args,
                cameraPermissionGranted = com.Lia.assistant.voice.LiveCameraController.hasPermission(context),
                onReturnHome = { false },
                onCaptureSnapshot = {}
            ).put(
                "play_edition_note",
                "Google Play edition cannot close third-party apps or run background intrusion capture."
            ).also { res ->
                val allowed = res.optBoolean("allowed", false)
                com.Lia.assistant.voice.ZoyaGlowController.recordActionPlan(
                    com.Lia.assistant.voice.ZoyaGlowPalette.buildActionPlanJson(
                        wakeWordDetected = false,
                        intent = if (allowed) "unlock_request" else "lock_screen",
                        targetApp = "System",
                        recipientOrTarget = "guard_policy",
                        glow = com.Lia.assistant.voice.ZoyaGlowPalette.byAlert(if (!allowed) "critical_alert" else "lock_screen_action"),
                        voiceLine = res.optString("message"),
                        requiresUserConfirmation = !allowed,
                        steps = listOf("evaluate_policy", "log_audit_only_play_edition")
                    )
                )
            }

            else -> JSONObject().put("error", "Unknown tool: $name")
        }
    }

    private fun handleSendWhatsAppMessagePlay(context: Context, args: JSONObject): JSONObject {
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
            return JSONObject().put("result", "missing_recipient_or_message").put("action_block", actionBlock)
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
                .put("action_block", actionBlock)
        }
        if (!NetworkResilience.isOnline(context) && queueIfOffline) {
            val queued = OfflineMessageQueue.enqueue(context, name, phone, messageText, language)
            return JSONObject()
                .put("result", "queued_offline")
                .put("queue_id", queued.id)
                .put("pending_count", OfflineMessageQueue.pendingCount(context))
                .put("action_block", actionBlock)
        }
        val number = phone.ifBlank {
            when (val lookup = ContactResolver.lookup(context, name)) {
                is ContactResolver.LookupResult.Found -> lookup.number
                ContactResolver.LookupResult.NoPermission -> return JSONObject()
                    .put("result", "contacts_permission_required")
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
                .put("note", "Duplicate WhatsApp request blocked so it is only opened once.")
                .put("action_block", actionBlock)
        }
        val opened = CommIntents.openWhatsAppComposer(context, number, messageText)
        if (!opened) {
            SingleSendGuard.shared.releaseSend("whatsapp", sendGuardKey, messageText)
        }
        return JSONObject()
            .put("result", if (opened) "composer_opened" else "whatsapp_unavailable")
            .put("note", "Google Play edition opens WhatsApp pre-filled so the user taps Send.")
            .put("action_block", actionBlock)
    }

    private fun handleAnnounceIncomingCallPlay(args: JSONObject): JSONObject {
        val caller = args.optJSONObject("caller") ?: JSONObject()
        val displayName = caller.optString("display_name")
        val phone = caller.optString("phone_e164")
        val template = args.optString("announcement_template", ZoyaCallHelper.DEFAULT_TEMPLATE)
        val callAction = args.optString("call_action", "announce_only").lowercase()
        val announcement = ZoyaCallHelper.formatAnnouncement(template, displayName, phone)
        val actionBlock = ZoyaCallHelper.buildActionBlock(
            app = "Phone",
            intent = "announce_incoming_call:$callAction",
            target = displayName.ifBlank { phone }.ifBlank { "अनजान नंबर" },
            authRequired = callAction == "reject",
            fallbackIfOffline = "local_announcement_only"
        )
        return JSONObject()
            .put("result", if (callAction == "announce_only") "announced" else "restricted_in_play_edition")
            .put("announcement", announcement)
            .put("note", "Google Play edition cannot monitor, silence, reject, or inject voice into cellular phone calls.")
            .put("action_block", actionBlock)
    }
}
