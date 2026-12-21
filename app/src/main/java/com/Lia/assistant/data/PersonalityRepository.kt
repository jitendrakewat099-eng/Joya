package com.Lia.assistant.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.assistantSettingsDataStore by preferencesDataStore(name = "assistant_settings")

object PersonalityRepository {
    private val KEY_PERSONALITY = stringPreferencesKey("personality")
    private val KEY_LANGUAGE = stringPreferencesKey("language")
    private val KEY_ASSISTANT_NAME = stringPreferencesKey("assistant_name")
    private val KEY_VOICE_NAME = stringPreferencesKey("voice_name")

    fun personalityFlow(context: Context): Flow<Personality> {
        val appCtx = context.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolvePersonality(
                dataStoreValue = prefs[KEY_PERSONALITY],
                fallbackPrefValue = NovaPreferences.getString(
                    appCtx,
                    NovaPreferences.Keys.PERSONALITY,
                    Personality.NORMAL.name
                )
            )
        }
    }

    fun languageFlow(context: Context): Flow<LanguagePreference> {
        val appCtx = context.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolveLanguage(
                dataStoreValue = prefs[KEY_LANGUAGE],
                fallbackPrefValue = NovaPreferences.getString(
                    appCtx,
                    NovaPreferences.Keys.LANGUAGE,
                    LanguagePreference.AUTO.name
                )
            )
        }
    }

    fun assistantNameFlow(context: Context): Flow<String> {
        val appCtx = context.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolveAssistantName(
                dataStoreValue = prefs[KEY_ASSISTANT_NAME],
                fallbackPrefValue = NovaPreferences.getString(
                    appCtx,
                    NovaPreferences.Keys.ASSISTANT_NAME,
                    AssistantBrand.NAME
                )
            )
        }
    }

    fun voiceNameFlow(context: Context): Flow<String> {
        val appCtx = context.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolveVoiceName(
                dataStoreValue = prefs[KEY_VOICE_NAME],
                fallbackPrefValue = NovaPreferences.getString(
                    appCtx,
                    NovaPreferences.Keys.VOICE_NAME,
                    "Aoede"
                )
            )
        }
    }

    suspend fun getPersonality(context: Context): Personality = personalityFlow(context).first()
    suspend fun getLanguage(context: Context): LanguagePreference = languageFlow(context).first()
    suspend fun getAssistantName(context: Context): String = assistantNameFlow(context).first()
    suspend fun getVoiceName(context: Context): String = voiceNameFlow(context).first()

    suspend fun setPersonality(context: Context, personality: Personality) {
        val appCtx = context.applicationContext
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.PERSONALITY, personality.name)
        appCtx.assistantSettingsDataStore.edit { it[KEY_PERSONALITY] = personality.name }
        VoiceSessionManager.refreshInstructions(appCtx)
    }

    suspend fun setLanguage(context: Context, language: LanguagePreference) {
        val appCtx = context.applicationContext
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.LANGUAGE, language.name)
        appCtx.assistantSettingsDataStore.edit { it[KEY_LANGUAGE] = language.name }
        VoiceSessionManager.refreshInstructions(appCtx)
    }

    suspend fun setAssistantName(context: Context, name: String) {
        val appCtx = context.applicationContext
        val clean = name.trim().ifBlank { AssistantBrand.NAME }.take(24)
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.ASSISTANT_NAME, clean)
        appCtx.assistantSettingsDataStore.edit { it[KEY_ASSISTANT_NAME] = clean }
        VoiceSessionManager.refreshInstructions(appCtx)
    }

    suspend fun setVoiceName(context: Context, voiceName: String) {
        val appCtx = context.applicationContext
        val resolved = VoiceOption.toGeminiVoice(voiceName)
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.VOICE_NAME, resolved)
        appCtx.assistantSettingsDataStore.edit { it[KEY_VOICE_NAME] = resolved }
        VoiceSessionManager.refreshInstructions(appCtx)
    }

    // Pure fallback helpers for unit testing without Android Context
    internal fun resolvePersonality(dataStoreValue: String?, fallbackPrefValue: String?): Personality =
        if (!dataStoreValue.isNullOrBlank()) Personality.fromStored(dataStoreValue)
        else Personality.fromStored(fallbackPrefValue)

    internal fun resolveLanguage(dataStoreValue: String?, fallbackPrefValue: String?): LanguagePreference =
        if (!dataStoreValue.isNullOrBlank()) LanguagePreference.fromStored(dataStoreValue)
        else LanguagePreference.fromStored(fallbackPrefValue)

    internal fun resolveAssistantName(dataStoreValue: String?, fallbackPrefValue: String?): String =
        dataStoreValue?.trim()?.takeIf { it.isNotBlank() }
            ?: fallbackPrefValue?.trim()?.takeIf { it.isNotBlank() }
            ?: AssistantBrand.NAME

    internal fun resolveVoiceName(dataStoreValue: String?, fallbackPrefValue: String?): String =
        VoiceOption.toGeminiVoice(
            dataStoreValue?.trim()?.takeIf { it.isNotBlank() }
                ?: fallbackPrefValue?.trim()?.takeIf { it.isNotBlank() }
                ?: "Aoede"
        )
}
