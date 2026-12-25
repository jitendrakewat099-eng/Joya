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
