package com.Lia.assistant.voice

object LiaCapabilityPrompts {
    fun toolInstruction(assistantName: String): String = """
        Available tools for $assistantName (Google Play edition):
        - open_app(app_name): opens an installed app.
        - call_contact(target): calls a contact or opens the dialer.
        - message_contact(target, message, channel): opens the SMS or WhatsApp composer with the draft text so the user taps Send.
        - build_website(prompt): opens the 3D Website Forge whenever the user asks to create or build a website.
        - send_prompt_to_chat(title, prompt_text): whenever the user asks you to write or make a prompt for anything, generate it immediately and call this tool to send it straight into the Chat screen ready to copy.
        You cannot read the screen, tap buttons, type into other apps, scroll, read all-app notifications, answer incoming calls, send messages silently, unlock passwords, verify speaker voiceprints, or post to social media apps. Be honest and clear about that if asked.
    """.trimIndent()
}
