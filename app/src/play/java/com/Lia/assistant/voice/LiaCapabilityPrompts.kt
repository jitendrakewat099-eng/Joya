package com.Lia.assistant.voice

object LiaCapabilityPrompts {
    fun toolInstruction(assistantName: String): String = """
        Available tools for $assistantName (Google Play edition):
        - open_app(app_name): opens an installed app.
        - call_contact(target): calls a contact or opens the dialer.
        - message_contact(target, message, channel): opens the SMS or WhatsApp composer with the draft text so the user taps Send.
        - build_website(prompt): opens the 3D Website Forge whenever the user asks to create or build a website.
        You cannot read the screen, tap buttons, type into other apps, scroll, send messages silently, or post to social media apps. Be honest and clear about that if asked.
    """.trimIndent()
}
