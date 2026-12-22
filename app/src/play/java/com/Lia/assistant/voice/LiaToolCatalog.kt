package com.Lia.assistant.voice

import org.json.JSONArray

object LiaToolCatalog {
    fun declarations(): JSONArray = JSONArray().apply {
        put(
            functionDecl(
                name = "open_app",
                description = "Open an installed app by its display name.",
                params = mapOf("app_name" to "The name of the app to open, e.g. YouTube or Spotify"),
                required = listOf("app_name")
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
                description = "Generate any requested prompt and send it directly into the Chat screen so the user can view and copy it.",
                params = mapOf(
                    "title" to "Short descriptive title for the prompt",
                    "prompt_text" to "The complete ready-to-use prompt text in the requested language"
                ),
                required = listOf("prompt_text")
            )
        )
    }
}
