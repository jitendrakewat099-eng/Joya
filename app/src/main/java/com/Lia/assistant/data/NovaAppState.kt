package com.Lia.assistant.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

import kotlinx.coroutines.withContext

class NovaAppState(context: Context) {
    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val historyLock = Any()
    private val pendingDeletedIds = mutableSetOf<String>()
    private var clearedBeforeLoad = false
    private var historyLoaded = false

    var themeMode by mutableStateOf(
        ThemeMode.fromStored(
            NovaPreferences.getString(appContext, NovaPreferences.Keys.THEME_MODE, ThemeMode.LIGHT.name)
        )
    )
        private set

    var reducedMotion by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.REDUCED_MOTION, false)
    )
        private set

    var orbStyle by mutableStateOf(
        NovaOrbStyle.fromStored(
            NovaPreferences.getString(appContext, NovaPreferences.Keys.ORB_STYLE, NovaOrbStyle.NOVA.name)
        )
    )
        private set

    var personality by mutableStateOf(
        Personality.fromStored(
            NovaPreferences.getString(appContext, NovaPreferences.Keys.PERSONALITY, Personality.GF_MODE.name)
        )
    )
        private set

    var assistantName by mutableStateOf(
        NovaPreferences.getString(appContext, NovaPreferences.Keys.ASSISTANT_NAME, AssistantBrand.NAME)
            .ifBlank { AssistantBrand.NAME }
    )
        private set

    var userName by mutableStateOf(
        NovaPreferences.getString(appContext, NovaPreferences.Keys.USER_NAME, "Jitendra")
            .ifBlank { "Jitendra" }
    )
        private set

    var language by mutableStateOf(
        LanguagePreference.fromStored(
            NovaPreferences.getString(appContext, NovaPreferences.Keys.LANGUAGE, LanguagePreference.AUTO.name)
        )
    )
        private set

    var voiceName by mutableStateOf(
        VoiceOption.toGeminiVoice(
            NovaPreferences.getString(appContext, NovaPreferences.Keys.VOICE_NAME, "Leda")
        )
    )
        private set

    var speechSpeed by mutableFloatStateOf(
        NovaPreferences.getFloat(appContext, NovaPreferences.Keys.SPEECH_SPEED, 1.1f).coerceIn(0.6f, 1.6f)
    )
        private set

    var voiceVolume by mutableFloatStateOf(
        NovaPreferences.getFloat(appContext, NovaPreferences.Keys.VOICE_VOLUME, 1.0f).coerceIn(0.1f, 1.0f)
    )
        private set

    var voiceInputEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.VOICE_INPUT_ENABLED, true)
    )
        private set

    var wakeWordEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.WAKE_WORD_ENABLED, false)
    )
        private set

    var wakePhrase by mutableStateOf(
        NovaPreferences.getString(
            appContext,
            NovaPreferences.Keys.WAKE_PHRASE,
            com.Lia.assistant.voice.WakeWordMatcher.DEFAULT_WAKE_PHRASE
        )
    )
        private set

    var standbyIdleSleepMinutes by mutableStateOf(
        NovaPreferences.getInt(appContext, NovaPreferences.Keys.STANDBY_IDLE_SLEEP_MINUTES, 2)
    )
        private set

    var lowBandwidthMode by mutableStateOf(
        NovaPreferences.getString(appContext, NovaPreferences.Keys.LOW_BANDWIDTH_MODE, "AUTO")
            .ifBlank { "AUTO" }
    )
        private set

    var autoMemoryEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.AUTO_MEMORY_ENABLED, true)
    )
        private set

    var phoneTouchGreeting by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.PHONE_TOUCH_GREETING, true)
    )
        private set

    var alwaysOnEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.ALWAYS_ON_ENABLED, false)
    )
        private set

    var morningGreetingEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.MORNING_GREETING_ENABLED, false)
    )
        private set

    var morningGreetingHour by mutableStateOf(
        NovaPreferences.getInt(appContext, NovaPreferences.Keys.MORNING_GREETING_HOUR, 7)
    )
        private set

    var morningGreetingMinute by mutableStateOf(
        NovaPreferences.getInt(appContext, NovaPreferences.Keys.MORNING_GREETING_MINUTE, 0)
    )
        private set

    var nightGreetingEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.NIGHT_GREETING_ENABLED, false)
    )
        private set

    var nightGreetingHour by mutableStateOf(
        NovaPreferences.getInt(appContext, NovaPreferences.Keys.NIGHT_GREETING_HOUR, 22)
    )
        private set

    var nightGreetingMinute by mutableStateOf(
        NovaPreferences.getInt(appContext, NovaPreferences.Keys.NIGHT_GREETING_MINUTE, 30)
    )
        private set

    var customAlarmEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
    )
        private set

    var customAlarmHour by mutableStateOf(
        NovaPreferences.getInt(appContext, NovaPreferences.Keys.CUSTOM_ALARM_HOUR, 6)
    )
        private set

    var customAlarmMinute by mutableStateOf(
        NovaPreferences.getInt(appContext, NovaPreferences.Keys.CUSTOM_ALARM_MINUTE, 0)
    )
        private set

    var customAlarmLabel by mutableStateOf(
        NovaPreferences.getString(appContext, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, "")
    )
        private set

    var awayModeEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.AWAY_MODE_ENABLED, false)
    )
        private set

    var whatsappAutoReplyEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.WHATSAPP_AUTO_REPLY_ENABLED, false)
    )
        private set

    var emergencyKeyword by mutableStateOf(
        NovaPreferences.getString(appContext, NovaPreferences.Keys.EMERGENCY_KEYWORD, "आपातकालीन")
            .ifBlank { "आपातकालीन" }
    )
        private set

    var emergencyContactName by mutableStateOf(
        NovaPreferences.getString(appContext, NovaPreferences.Keys.EMERGENCY_CONTACT_NAME, "")
    )
        private set

    var emergencyContactNumber by mutableStateOf(
        NovaPreferences.getString(appContext, NovaPreferences.Keys.EMERGENCY_CONTACT_NUMBER, "")
    )
        private set

    var responseLengthPref by mutableStateOf(
        com.Lia.assistant.core.ResponseLengthPref.fromStored(
            NovaPreferences.getString(appContext, NovaPreferences.Keys.RESPONSE_LENGTH_PREF, "NORMAL")
        )
    )
        private set

    var nightQuietModeEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.NIGHT_QUIET_MODE_ENABLED, true)
    )
        private set

    var driveModeEnabled by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.DRIVE_MODE_ENABLED, false)
    )
        private set

    var saveConversationOptIn by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.SAVE_CONVERSATION_OPT_IN, false)
    )
        private set

    var textOnlyWhenMuted by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.TEXT_ONLY_WHEN_MUTED, true)
    )
        private set

    var hasOnboarded by mutableStateOf(
        NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.HAS_ONBOARDED, false)
    )
        private set

    var appThemeConfig by mutableStateOf(
        com.Lia.assistant.core.AppThemeStudioStore.loadConfig(appContext)
    )
        private set

    var conversations by mutableStateOf<List<ConversationRecord>>(emptyList())
        private set

    init {
        ioScope.launch {
            val loaded = ConversationHistoryStore.load(appContext)
            withContext(Dispatchers.Main.immediate) {
                val merged = synchronized(historyLock) {
                    historyLoaded = true
                    if (clearedBeforeLoad) {
                        conversations
                    } else {
                        val existingIds = conversations.mapTo(mutableSetOf()) { it.id }
                        buildList {
                            addAll(conversations)
                            loaded.forEach { rec ->
                                if (rec.id !in existingIds && rec.id !in pendingDeletedIds) {
                                    add(rec)
                                }
                            }
                        }
                    }
                }
                conversations = merged
            }
        }
    }

    fun applyThemeMode(mode: ThemeMode) {
        themeMode = mode
        NovaPreferences.putString(appContext, NovaPreferences.Keys.THEME_MODE, mode.name)
    }

    fun applyReducedMotion(enabled: Boolean) {
        reducedMotion = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.REDUCED_MOTION, enabled)
    }

    fun applyOrbStyle(style: NovaOrbStyle) {
        orbStyle = style
        NovaPreferences.putString(appContext, NovaPreferences.Keys.ORB_STYLE, style.name)
    }

    fun applyPersonality(value: Personality) {
        personality = value
        NovaPreferences.putString(appContext, NovaPreferences.Keys.PERSONALITY, value.name)
        ioScope.launch { PersonalityRepository.setPersonality(appContext, value) }
    }

    fun applyAssistantName(value: String) {
        val clean = value.trim().ifBlank { AssistantBrand.NAME }.take(24)
        assistantName = clean
        NovaPreferences.putString(appContext, NovaPreferences.Keys.ASSISTANT_NAME, clean)
        ioScope.launch { PersonalityRepository.setAssistantName(appContext, clean) }
    }

    fun applyUserName(value: String) {
        val clean = value.trim().take(32)
        userName = clean
        NovaPreferences.putString(appContext, NovaPreferences.Keys.USER_NAME, clean)
    }

    fun applyLanguage(value: LanguagePreference) {
        language = value
        NovaPreferences.putString(appContext, NovaPreferences.Keys.LANGUAGE, value.name)
        ioScope.launch { PersonalityRepository.setLanguage(appContext, value) }
    }

    fun applyVoiceName(value: String) {
        val resolved = VoiceOption.toGeminiVoice(value)
        voiceName = resolved
        NovaPreferences.putString(appContext, NovaPreferences.Keys.VOICE_NAME, resolved)
        ioScope.launch { PersonalityRepository.setVoiceName(appContext, resolved) }
    }

    fun applySpeechSpeed(value: Float) {
        val clamped = value.coerceIn(0.6f, 1.6f)
        speechSpeed = clamped
        NovaPreferences.putFloat(appContext, NovaPreferences.Keys.SPEECH_SPEED, clamped)
    }

    fun applyVoiceVolume(value: Float) {
        val clamped = value.coerceIn(0.1f, 1.0f)
        voiceVolume = clamped
        NovaPreferences.putFloat(appContext, NovaPreferences.Keys.VOICE_VOLUME, clamped)
    }

    fun applyVoiceInputEnabled(enabled: Boolean) {
        voiceInputEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.VOICE_INPUT_ENABLED, enabled)
    }

    fun applyWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.WAKE_WORD_ENABLED, enabled)
    }

    fun applyWakePhrase(phrase: String) {
        val clean = phrase.trim().ifBlank { com.Lia.assistant.voice.WakeWordMatcher.DEFAULT_WAKE_PHRASE }
        wakePhrase = clean
        NovaPreferences.putString(appContext, NovaPreferences.Keys.WAKE_PHRASE, clean)
    }

    fun applyStandbyIdleSleepMinutes(minutes: Int) {
        val clamped = if (minutes <= 0) 0 else minutes.coerceIn(1, 30)
        standbyIdleSleepMinutes = clamped
        NovaPreferences.putInt(appContext, NovaPreferences.Keys.STANDBY_IDLE_SLEEP_MINUTES, clamped)
    }

    fun applyLowBandwidthMode(mode: String) {
        val normalized = when (mode.uppercase()) {
            "ON" -> "ON"
            "OFF" -> "OFF"
            else -> "AUTO"
        }
        lowBandwidthMode = normalized
        NovaPreferences.putString(appContext, NovaPreferences.Keys.LOW_BANDWIDTH_MODE, normalized)
    }

    fun applyAutoMemoryEnabled(enabled: Boolean) {
        autoMemoryEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.AUTO_MEMORY_ENABLED, enabled)
    }

    fun applyPhoneTouchGreeting(enabled: Boolean) {
        phoneTouchGreeting = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.PHONE_TOUCH_GREETING, enabled)
    }

    fun applyAlwaysOnEnabled(enabled: Boolean) {
        alwaysOnEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.ALWAYS_ON_ENABLED, enabled)
    }

    fun applyMorningGreeting(enabled: Boolean, hour: Int = morningGreetingHour, minute: Int = morningGreetingMinute) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        morningGreetingEnabled = enabled
        morningGreetingHour = h
        morningGreetingMinute = m
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.MORNING_GREETING_ENABLED, enabled)
        NovaPreferences.putInt(appContext, NovaPreferences.Keys.MORNING_GREETING_HOUR, h)
        NovaPreferences.putInt(appContext, NovaPreferences.Keys.MORNING_GREETING_MINUTE, m)
        com.Lia.assistant.core.JoyaAlarmScheduler.syncDailyGreetings(
            appContext,
            morningEnabled = enabled,
            morningHour = h,
            morningMinute = m,
            nightEnabled = nightGreetingEnabled,
            nightHour = nightGreetingHour,
            nightMinute = nightGreetingMinute
        )
    }

    fun applyNightGreeting(enabled: Boolean, hour: Int = nightGreetingHour, minute: Int = nightGreetingMinute) {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        nightGreetingEnabled = enabled
        nightGreetingHour = h
        nightGreetingMinute = m
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.NIGHT_GREETING_ENABLED, enabled)
        NovaPreferences.putInt(appContext, NovaPreferences.Keys.NIGHT_GREETING_HOUR, h)
        NovaPreferences.putInt(appContext, NovaPreferences.Keys.NIGHT_GREETING_MINUTE, m)
        com.Lia.assistant.core.JoyaAlarmScheduler.syncDailyGreetings(
            appContext,
            morningEnabled = morningGreetingEnabled,
            morningHour = morningGreetingHour,
            morningMinute = morningGreetingMinute,
            nightEnabled = enabled,
            nightHour = h,
            nightMinute = m
        )
    }

    fun refreshCustomAlarmFromPrefs() {
        customAlarmEnabled = NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
        customAlarmHour = NovaPreferences.getInt(appContext, NovaPreferences.Keys.CUSTOM_ALARM_HOUR, 6)
        customAlarmMinute = NovaPreferences.getInt(appContext, NovaPreferences.Keys.CUSTOM_ALARM_MINUTE, 0)
        customAlarmLabel = NovaPreferences.getString(appContext, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, "")
    }

    fun cancelCustomAlarm() {
        customAlarmEnabled = false
        customAlarmLabel = ""
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
        NovaPreferences.putString(appContext, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, "")
        com.Lia.assistant.core.JoyaAlarmScheduler.cancel(appContext, com.Lia.assistant.core.JoyaAlarmType.VOICE_ALARM)
    }

    fun applyAwayModeEnabled(enabled: Boolean) {
        awayModeEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.AWAY_MODE_ENABLED, enabled)
    }

    fun applyWhatsAppAutoReplyEnabled(enabled: Boolean) {
        whatsappAutoReplyEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.WHATSAPP_AUTO_REPLY_ENABLED, enabled)
    }

    fun applyEmergencySettings(keyword: String, contactName: String, contactNumber: String) {
        val cleanKw = keyword.trim().ifBlank { "आपातकालीन" }.take(32)
        val cleanName = contactName.trim().take(40)
        val cleanNumber = contactNumber.trim().take(24)
        emergencyKeyword = cleanKw
        emergencyContactName = cleanName
        emergencyContactNumber = cleanNumber
        NovaPreferences.putString(appContext, NovaPreferences.Keys.EMERGENCY_KEYWORD, cleanKw)
        NovaPreferences.putString(appContext, NovaPreferences.Keys.EMERGENCY_CONTACT_NAME, cleanName)
        NovaPreferences.putString(appContext, NovaPreferences.Keys.EMERGENCY_CONTACT_NUMBER, cleanNumber)
    }

    fun applyResponseLengthPref(pref: com.Lia.assistant.core.ResponseLengthPref) {
        responseLengthPref = pref
        NovaPreferences.putString(appContext, NovaPreferences.Keys.RESPONSE_LENGTH_PREF, pref.name)
    }

    fun applyNightQuietModeEnabled(enabled: Boolean) {
        nightQuietModeEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.NIGHT_QUIET_MODE_ENABLED, enabled)
    }

    fun applyDriveModeEnabled(enabled: Boolean) {
        driveModeEnabled = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.DRIVE_MODE_ENABLED, enabled)
    }

    fun applySaveConversationOptIn(enabled: Boolean) {
        saveConversationOptIn = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.SAVE_CONVERSATION_OPT_IN, enabled)
    }

    fun applyTextOnlyWhenMuted(enabled: Boolean) {
        textOnlyWhenMuted = enabled
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.TEXT_ONLY_WHEN_MUTED, enabled)
    }

    fun applyHasOnboarded(value: Boolean) {
        hasOnboarded = value
        NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.HAS_ONBOARDED, value)
    }

    fun applyAppThemeConfig(config: com.Lia.assistant.core.AppThemeStudioConfig, pushUndo: Boolean = true) {
        appThemeConfig = config
        com.Lia.assistant.core.AppThemeStudioStore.saveConfig(appContext, config, pushUndo = pushUndo)
    }

    fun undoAppTheme(): com.Lia.assistant.core.AppThemeStudioConfig {
        val restored = com.Lia.assistant.core.AppThemeStudioStore.undo(appContext)
            ?: com.Lia.assistant.core.AppThemeStudioStore.resetAll(appContext)
        appThemeConfig = restored
        return restored
    }

    fun resetAppTheme(): com.Lia.assistant.core.AppThemeStudioConfig {
        val def = com.Lia.assistant.core.AppThemeStudioStore.resetAll(appContext)
        appThemeConfig = def
        return def
    }

    fun refreshAppThemeFromPrefs() {
        appThemeConfig = com.Lia.assistant.core.AppThemeStudioStore.loadConfig(appContext)
    }

    fun applyUpsertConversation(record: ConversationRecord) {
        synchronized(historyLock) {
            pendingDeletedIds.remove(record.id)
        }
        val updated = buildList {
            add(record)
            conversations.forEach { if (it.id != record.id) add(it) }
        }
        conversations = updated
        ioScope.launch { ConversationHistoryStore.save(appContext, updated) }
    }

    fun applyDeleteConversation(id: String) {
        synchronized(historyLock) {
            if (!historyLoaded) pendingDeletedIds.add(id)
        }
        val updated = conversations.filterNot { it.id == id }
        conversations = updated
        ioScope.launch { ConversationHistoryStore.save(appContext, updated) }
    }

    fun applyClearHistory() {
        synchronized(historyLock) {
            if (!historyLoaded) clearedBeforeLoad = true
            pendingDeletedIds.clear()
        }
        conversations = emptyList()
        ioScope.launch { ConversationHistoryStore.save(appContext, emptyList()) }
    }
}
