package com.Lia.assistant.voice

object LiaCapabilityPrompts {
    fun toolInstruction(assistantName: String): String = """
        Available tools for $assistantName (Google Play edition):
        - open_app(app_name): opens an installed app.
        - call_contact(target): calls a contact or opens the dialer.
        - message_contact(target, message, channel): opens the SMS or WhatsApp composer with the draft text so the user taps Send.
        - get_battery_status(): reads real battery %, charging state, charge source, battery saver, and temperature.
        - get_setting_status(setting): checks live status of wifi, bluetooth, location, brightness, airplane_mode, auto_rotate, ringer_mode, volume, dnd, battery_saver, flashlight, or 'all'.
        - change_setting(setting, value): toggles flashlight/volume/ringer directly, sets brightness/auto-rotate (when Modify System Settings is allowed), and opens the exact Android Settings panel for Wi-Fi, Bluetooth, Location, and more so the user can toggle in one tap.
        - build_website(prompt): opens the 3D Website Forge whenever the user asks to create or build a website.
        - send_prompt_to_chat(title, prompt_text): whenever the user asks you to write or make a prompt for anything, generate it immediately and call this tool to send it straight into the Chat screen ready to copy.
        - enter_quiet_mode(minutes): stay silent for the given minutes (default 10) after saying one short confirmation line; resume automatically when time finishes or when the user calls you back.
        - control_camera(action): 'on'/'off' starts or immediately stops live camera viewing, 'front'/'back' switches camera lens, 'ignore' forgets/ignores the thing currently shown.
        You cannot read the screen, tap buttons, type into other apps, scroll, read all-app notifications, answer incoming calls, toggle OS-restricted switches silently without user tap, send messages silently, unlock passwords, verify speaker voiceprints, or post to social media apps. Be honest and clear about that if asked.
    """.trimIndent()
}
