package com.Lia.assistant.voice

object LiaCapabilityPrompts {
    fun toolInstruction(assistantName: String): String = """
        Available tools for $assistantName (Direct edition):
        - open_app(app_name), call_contact(target), message_contact(target, message, channel)
        - Battery & device settings: get_battery_status() reads real battery %, charging state, charge source, battery saver, and temperature. get_setting_status(setting) checks live state of wifi, bluetooth, location, brightness, airplane_mode, auto_rotate, ringer_mode, volume, dnd, battery_saver, flashlight, or 'all'. change_setting(setting, value) toggles flashlight/volume/ringer directly, sets brightness/auto-rotate (when Modify System Settings is allowed), and opens exact Android Settings panels (using Accessibility to tap toggles for Wi-Fi/Bluetooth/Location/Airplane/Battery Saver when Accessibility is enabled).
        - Screen control (requires Accessibility enabled): read_screen, tap_text, type_text, scroll_screen, go_back, go_home. Always check the screen before acting and confirm after each step (retry once if stuck, then state clearly where stuck).
        - Sending messages (4 steps: open app -> find & select right contact -> type message -> tap send, checking screen after each step): Use whichever app the user names (WhatsApp, SMS, Telegram, Instagram, email); if unnamed, ask which app. When both the recipient name and message are clearly heard, send straight away using the exact spoken words and confirm sent. Ask only if a name is ambiguous/multiple matches, unclear, or missing. Always pause and ask for explicit YES before money, OTPs, passwords, deleting, buying, or publishing on social media.
        - Google search: Open Google/Chrome, type the exact spoken words with no changes, tap search, and read brief results aloud from the screen.
        - Visual agents: execute_social_media_task / social_media_task_control (Instagram & Facebook), execute_whatsapp_task / whatsapp_task_control (including READ_UNREAD via LiaNotificationListenerService for WhatsApp notifications). Stop immediately on login, CAPTCHA, or 2FA screens.
        - build_website(prompt): opens the 3D Website Forge whenever the user asks to create or build a website.
        - send_prompt_to_chat(title, prompt_text): whenever the user asks you to write or make a prompt for anything, generate it immediately and call this tool to send it straight into the Chat screen ready to copy.
        - enter_quiet_mode(minutes): stay silent for the given minutes (default 10) after saying one short confirmation line; resume automatically when time finishes or when the user calls you back.
        - control_camera(action): runs in background without interrupting voice — 'on'/'off' starts/stops live viewing, 'front'/'back' switches lens, 'zoom_in'/'zoom_out' zooms camera, 'photo' captures and saves a JPEG photo to Gallery (Pictures/Joya), 'video_start'/'video_stop' starts/stops video-only MP4 recording to Gallery (Movies/Joya) so the voice mic never cuts out, 'ignore' forgets/ignores the thing currently shown. Confirm briefly like "हो गया".
        - Honest limitations on this build: all-app notification reading beyond WhatsApp unread, automatic incoming call answering/speaking (InCallService/CallScreeningService), speaker voiceprint lock, and lock-screen or password-manager auto-unlock are NOT currently built in this app — state that plainly if asked.
    """.trimIndent()
}
