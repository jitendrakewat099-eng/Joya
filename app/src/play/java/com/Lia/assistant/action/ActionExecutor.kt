package com.Lia.assistant.action

import android.content.Context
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
                            val opened = if (channel.contains("whatsapp")) {
                                CommIntents.openWhatsAppComposer(context, lookup.number, message)
                            } else {
                                CommIntents.openSmsComposer(context, lookup.number, message)
                            }
                            JSONObject()
                                .put("result", if (opened) "composer_opened" else "composer_unavailable")
                                .put("name", lookup.name)
                                .put("channel", if (channel.contains("whatsapp")) "whatsapp" else "sms")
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

            "get_battery_status" -> DeviceControlHelper.getBatteryStatus(context)
            "get_setting_status" -> DeviceControlHelper.getSettingStatus(context, args.optString("setting", "all"))
            "change_setting" -> DeviceControlHelper.applyDirectOrOpenPanel(
                context,
                args.optString("setting"),
                args.optString("value", "open")
            )

            else -> JSONObject().put("error", "Unknown tool: $name")
        }
    }
}
