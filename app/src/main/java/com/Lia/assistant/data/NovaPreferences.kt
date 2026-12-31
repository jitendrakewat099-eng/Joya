package com.Lia.assistant.data

import android.content.Context
import android.content.SharedPreferences

object NovaPreferences {
    const val PREFS_NAME = "nova_prefs"

    object Keys {
        const val THEME_MODE = "theme_mode"
        const val REDUCED_MOTION = "reduced_motion"
        const val ORB_STYLE = "orb_style"
        const val PERSONALITY = "personality"
        const val USER_NAME = "user_name"
        const val VOICE_INPUT_ENABLED = "voice_input_enabled"
        const val WAKE_WORD_ENABLED = "wake_word_enabled"
        const val LANGUAGE = "language"
        const val HAS_ONBOARDED = "has_onboarded"
        const val VOICE_NAME = "voice_name"
        const val RESPONSE_STYLE = "response_style"
        const val SPEECH_SPEED = "speech_speed"
        const val VOICE_VOLUME = "voice_volume"
        const val ASSISTANT_NAME = "assistant_name"
        const val CONVERSATIONS_JSON = "conversations_json"
        const val PHONE_TOUCH_GREETING = "phone_touch_greeting"
        const val ALWAYS_ON_ENABLED = "always_on_enabled"
        const val MORNING_GREETING_ENABLED = "morning_greeting_enabled"
        const val MORNING_GREETING_HOUR = "morning_greeting_hour"
        const val MORNING_GREETING_MINUTE = "morning_greeting_minute"
        const val NIGHT_GREETING_ENABLED = "night_greeting_enabled"
        const val NIGHT_GREETING_HOUR = "night_greeting_hour"
        const val NIGHT_GREETING_MINUTE = "night_greeting_minute"
        const val CUSTOM_ALARM_ENABLED = "custom_alarm_enabled"
        const val CUSTOM_ALARM_HOUR = "custom_alarm_hour"
        const val CUSTOM_ALARM_MINUTE = "custom_alarm_minute"
        const val CUSTOM_ALARM_LABEL = "custom_alarm_label"
        const val AWAY_MODE_ENABLED = "away_mode_enabled"
        const val WHATSAPP_AUTO_REPLY_ENABLED = "whatsapp_auto_reply_enabled"
        const val FREQUENT_CALLERS_JSON = "frequent_callers_json"
        const val BLOCKED_CALLERS_JSON = "blocked_callers_json"
        const val IG_SELECTORS_JSON = "ig_selectors_json"
        const val EMERGENCY_KEYWORD = "emergency_keyword"
        const val EMERGENCY_CONTACT_NAME = "emergency_contact_name"
        const val EMERGENCY_CONTACT_NUMBER = "emergency_contact_number"
        const val CUSTOM_COMMANDS_JSON = "custom_commands_json"
        const val HEALTH_HISTORY_JSON = "health_history_json"
        const val RESPONSE_FEEDBACK_JSON = "response_feedback_json"
        const val RESPONSE_LENGTH_PREF = "response_length_pref"
        const val NIGHT_QUIET_MODE_ENABLED = "night_quiet_mode_enabled"
        const val SHOPPING_LIST_JSON = "shopping_list_json"
        const val EXPENSES_JSON = "expenses_json"
        const val ACTION_LOG_JSON = "action_log_json"
        const val VOICE_CORRECTIONS_JSON = "voice_corrections_json"
        const val QA_CACHE_JSON = "qa_cache_json"
        const val DRIVE_MODE_ENABLED = "drive_mode_enabled"
        const val SAVE_CONVERSATION_OPT_IN = "save_conversation_opt_in"
        const val TEXT_ONLY_WHEN_MUTED = "text_only_when_muted"
        const val CONNECTION_LOG_JSON = "connection_log_json"
        const val USER_DO_NOT_RULES_JSON = "user_do_not_rules_json"
        const val MSG_ASSISTANT_CONFIG_JSON = "msg_assistant_config_json"
        const val MSG_ASSISTANT_REPORTS_JSON = "msg_assistant_reports_json"
        const val OUTER_SCREEN_CONFIG_JSON = "outer_screen_config_json"
        const val OUTER_SCREEN_HISTORY_JSON = "outer_screen_history_json"
        const val APP_THEME_CONFIG_JSON = "app_theme_config_json"
        const val APP_THEME_HISTORY_JSON = "app_theme_history_json"
        const val CALL_ASSISTANT_CONFIG_JSON = "call_assistant_config_json"
        const val CALL_REPORTS_JSON = "call_reports_json"
        const val CALL_LATER_JSON = "call_later_json"
        const val UNIVERSAL_APP_CONTROL_CONFIG_JSON = "universal_app_control_config_json"
        const val UNIVERSAL_ROUTINES_JSON = "universal_routines_json"
        const val NET_TOUCH_CONFIG_JSON = "net_touch_config_json"
        const val NET_SIGNAL_SPOTS_JSON = "net_signal_spots_json"
        const val NET_OFFLINE_QUEUE_JSON = "net_offline_queue_json"
        const val NET_QUALITY_HOURS_JSON = "net_quality_hours_json"
        const val NET_DATA_BASELINE_JSON = "net_data_baseline_json"
        const val NET_CACHED_ANSWERS_JSON = "net_cached_answers_json"
        const val FAST_SHORTCUTS_JSON = "fast_shortcuts_json"
        const val LIFE_PROFILE_JSON = "life_profile_json"
        const val LIFE_NOTES_JSON = "life_notes_json"
        const val LIFE_REMINDERS_JSON = "life_reminders_json"
        const val LIFE_SHOP_JSON = "life_shop_json"
        const val LIFE_HOME_TASKS_JSON = "life_home_tasks_json"
        const val LIFE_ITEM_LOCS_JSON = "life_item_locs_json"
        const val LIFE_LEDGER_JSON = "life_ledger_json"
        const val LIFE_UDHAR_JSON = "life_udhar_json"
        const val LIFE_PEOPLE_JSON = "life_people_json"
        const val LIFE_USAGE_JSON = "life_usage_json"
        const val WAKE_PHRASE = "wake_phrase"
        const val STANDBY_IDLE_SLEEP_MINUTES = "standby_idle_sleep_minutes"
        const val LOW_BANDWIDTH_MODE = "low_bandwidth_mode"
        const val AUTO_MEMORY_ENABLED = "auto_memory_enabled"
        const val JOYA_PATTERN_HASH = "joya_pattern_hash"
        const val JOYA_PATTERN_SALT = "joya_pattern_salt"
        const val JOYA_PATTERN_ENABLED = "joya_pattern_enabled"
        const val JOYA_VOICE_UNLOCK_PHRASE = "joya_voice_unlock_phrase"
        const val STORY_USED_IDS_JSON = "story_used_ids_json"
        const val AUTO_READ_ALL_NOTIFICATIONS = "auto_read_all_notifications"
        const val AUTO_ANSWER_CALLS_ENABLED = "auto_answer_calls_enabled"
        const val LIGHTING_3D_ENABLED = "lighting_3d_enabled"
        const val JOYA_OPERATIONAL_MODE = "joya_operational_mode"
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getString(context: Context, key: String, default: String = ""): String =
        prefs(context).getString(key, default) ?: default

    fun putString(context: Context, key: String, value: String) {
        prefs(context).edit().putString(key, value).apply()
    }

    fun getBoolean(context: Context, key: String, default: Boolean = false): Boolean =
        prefs(context).getBoolean(key, default)

    fun putBoolean(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean(key, value).apply()
    }

    fun getInt(context: Context, key: String, default: Int = 0): Int =
        prefs(context).getInt(key, default)

    fun putInt(context: Context, key: String, value: Int) {
        prefs(context).edit().putInt(key, value).apply()
    }

    fun getFloat(context: Context, key: String, default: Float = 0f): Float =
        prefs(context).getFloat(key, default)

    fun putFloat(context: Context, key: String, value: Float) {
        prefs(context).edit().putFloat(key, value).apply()
    }

    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
