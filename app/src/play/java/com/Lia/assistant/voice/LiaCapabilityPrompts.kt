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
        - send_whatsapp_message(recipient, message_text, language, require_confirmation, queue_if_offline, auth_context): queues locally when offline or opens WhatsApp pre-filled so the user taps Send.
        - announce_incoming_call(caller, owner_nearby, announcement_template, call_action, low_bandwidth_mode): formats the announcement text only (Play edition cannot monitor, silence, reject, or inject voice into cellular calls).
        - set_app_lock_policy(action, target_packages, speaker_verification, duration_minutes): stores the policy locally in-app (Play edition cannot block third-party apps via Accessibility/Overlay).
        - enforce_app_guard(trigger_source, foreground_package, hide_app_metadata, action, capture_intruder_snapshot, auth_status): evaluates guard policy, redacts metadata, and logs an in-app audit entry only (Play edition cannot close third-party apps or run background intrusion capture).
        - web_search(query, language, freshness, max_results, queue_if_offline): performs cached real DuckDuckGo/Wikipedia lookups and queues searches locally when offline.
        - build_website(prompt): opens the 3D Website Forge whenever the user asks to create or build a website.
        - send_prompt_to_chat(title, prompt_text): whenever the user asks you to write or make a prompt for anything, generate it immediately and call this tool to send it straight into the Chat screen ready to copy.
        - enter_quiet_mode(minutes): stay silent for the given minutes (default 10) after saying one short confirmation line; resume automatically when time finishes or when the user calls you back.
        - control_camera(action): runs in background without interrupting voice — 'on'/'off' starts/stops live viewing, 'front'/'back' switches lens, 'zoom_in'/'zoom_out' zooms camera, 'photo' captures and saves a JPEG photo to Gallery (Pictures/Joya), 'video_start'/'video_stop' starts/stops video-only MP4 recording to Gallery (Movies/Joya) so the voice mic never cuts out, 'ignore' forgets/ignores the thing currently shown. Confirm briefly like "हो गया".
        You cannot read the screen, tap buttons, type into other apps, scroll, read all-app notifications, answer incoming calls, toggle OS-restricted switches silently without user tap, send messages silently, unlock passwords, verify speaker voiceprints, or post to social media apps. Be honest and clear about that if asked.
    """.trimIndent()
}
