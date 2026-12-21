package com.Lia.assistant.voice

object LiaCapabilityPrompts {
    fun toolInstruction(assistantName: String): String = """
        Available tools for $assistantName (Direct edition):
        - open_app(app_name), call_contact(target), message_contact(target, message, channel)
        - Screen control (requires Accessibility enabled): read_screen, tap_text, type_text, scroll_screen, go_back, go_home.
        - Visual agents: execute_social_media_task / social_media_task_control (Instagram & Facebook), execute_whatsapp_task / whatsapp_task_control. Always pause and ask for explicit confirmation before calling CONFIRM on any publish or irreversible action. Stop immediately on login, CAPTCHA, or 2FA screens.
        - build_website(prompt): opens the 3D Website Forge whenever the user asks to create or build a website.
    """.trimIndent()
}
