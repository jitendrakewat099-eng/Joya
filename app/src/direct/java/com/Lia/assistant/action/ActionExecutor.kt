package com.Lia.assistant.action

import android.content.Context
import com.Lia.assistant.agent.social.SocialAgentController
import com.Lia.assistant.agent.whatsapp.WhatsAppAgent
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

object ActionExecutor {
    suspend fun execute(context: Context, name: String, args: JSONObject): JSONObject {
        return when (name) {
            "open_app" -> {
                val query = args.optString("app_name").trim()
                if (query.isEmpty()) JSONObject().put("error", "missing_app_name")
                else when (val res = AppLauncher.launch(context, query)) {
                    is AppLauncher.Result.Launched -> JSONObject().put("result", "opened").put("app", res.label)
                    is AppLauncher.Result.NotFound -> JSONObject().put("result", "app_not_found").put("query", res.query)
                    is AppLauncher.Result.Failed -> JSONObject().put("error", res.reason)
                }
            }

            "call_contact" -> {
                val target = args.optString("target").trim()
                if (target.isEmpty()) JSONObject().put("error", "missing_target")
                else when (val lookup = ContactResolver.lookup(context, target)) {
                    is ContactResolver.LookupResult.Found -> JSONObject()
                        .put("result", CommIntents.placeCallOrDial(context, lookup.number))
                        .put("name", lookup.name)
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
                else JSONObject().put("result", if (svc.tapText(text)) "tapped" else "element_not_found")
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

            "execute_social_media_task" -> SocialAgentController.startTask(context, args)
            "social_media_task_control" -> SocialAgentController.controlTask(args)
            "execute_whatsapp_task" -> WhatsAppAgent.execute(context, args)
            "whatsapp_task_control" -> WhatsAppAgent.control(args)

            "get_battery_status" -> DeviceControlHelper.getBatteryStatus(context)
            "get_setting_status" -> DeviceControlHelper.getSettingStatus(context, args.optString("setting", "all"))
            "change_setting" -> handleChangeSettingDirect(context, args)

            else -> JSONObject().put("error", "Unknown tool: $name")
        }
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
        val opened = if (isWhatsApp) {
            CommIntents.openWhatsAppComposer(context, lookup.number, message)
        } else {
            CommIntents.openSmsComposer(context, lookup.number, message)
        }
        if (!opened) return JSONObject().put("result", "composer_unavailable")

        val svc = NovaAccessibilityService.instance
            ?: return JSONObject().put("result", "composer_opened").put("name", lookup.name)

        repeat(12) {
            delay(400L)
            if (isWhatsApp) {
                svc.findNodeByText("Continue to chat")?.let { svc.clickNodeOrParent(it) }
            }
            if (svc.tapText("Send")) {
                return JSONObject().put("result", "sent").put("name", lookup.name)
            }
        }
        return JSONObject().put("result", "composer_opened_send_not_found").put("name", lookup.name)
    }
}
