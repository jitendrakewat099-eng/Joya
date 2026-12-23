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
}
