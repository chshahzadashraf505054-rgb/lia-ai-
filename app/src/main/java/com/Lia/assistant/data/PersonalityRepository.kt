package com.Lia.assistant.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.assistantSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "assistant_settings"
)

object PersonalityRepository {
    private val KEY_PERSONALITY = stringPreferencesKey(NovaPreferences.Keys.PERSONALITY)
    private val KEY_LANGUAGE = stringPreferencesKey(NovaPreferences.Keys.LANGUAGE)
    private val KEY_ASSISTANT_NAME = stringPreferencesKey(NovaPreferences.Keys.ASSISTANT_NAME)
    private val KEY_VOICE_NAME = stringPreferencesKey(NovaPreferences.Keys.VOICE_NAME)

    internal fun resolvePersonalityFallback(dataStoreRaw: String?, prefsRaw: String?): Personality {
        val raw = dataStoreRaw?.takeIf { it.isNotBlank() } ?: prefsRaw
        return Personality.fromStored(raw)
    }

    internal fun resolveLanguageFallback(dataStoreRaw: String?, prefsRaw: String?): LanguagePreference {
        val raw = dataStoreRaw?.takeIf { it.isNotBlank() } ?: prefsRaw
        return LanguagePreference.fromStored(raw)
    }

    internal fun resolveAssistantNameFallback(dataStoreRaw: String?, prefsRaw: String?): String {
        return dataStoreRaw?.trim()?.takeIf { it.isNotEmpty() }
            ?: prefsRaw?.trim()?.takeIf { it.isNotEmpty() }
            ?: AssistantBrand.NAME
    }

    internal fun resolveVoiceNameFallback(dataStoreRaw: String?, prefsRaw: String?): String {
        return dataStoreRaw?.trim()?.takeIf { it.isNotEmpty() }
            ?: prefsRaw?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Aoede"
    }

    fun personalityFlow(ctx: Context): Flow<Personality> {
        val appCtx = ctx.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolvePersonalityFallback(
                prefs[KEY_PERSONALITY],
                NovaPreferences.getString(appCtx, NovaPreferences.Keys.PERSONALITY, Personality.NORMAL.name)
            )
        }
    }

    fun languageFlow(ctx: Context): Flow<LanguagePreference> {
        val appCtx = ctx.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolveLanguageFallback(
                prefs[KEY_LANGUAGE],
                NovaPreferences.getString(appCtx, NovaPreferences.Keys.LANGUAGE, LanguagePreference.AUTO.name)
            )
        }
    }

    fun assistantNameFlow(ctx: Context): Flow<String> {
        val appCtx = ctx.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolveAssistantNameFallback(
                prefs[KEY_ASSISTANT_NAME],
                NovaPreferences.getString(appCtx, NovaPreferences.Keys.ASSISTANT_NAME, AssistantBrand.NAME)
            )
        }
    }

    fun voiceNameFlow(ctx: Context): Flow<String> {
        val appCtx = ctx.applicationContext
        return appCtx.assistantSettingsDataStore.data.map { prefs ->
            resolveVoiceNameFallback(
                prefs[KEY_VOICE_NAME],
                NovaPreferences.getString(appCtx, NovaPreferences.Keys.VOICE_NAME, "Aoede")
            )
        }
    }

    suspend fun getPersonality(ctx: Context): Personality = personalityFlow(ctx).first()

    suspend fun getLanguage(ctx: Context): LanguagePreference = languageFlow(ctx).first()

    suspend fun getAssistantName(ctx: Context): String = assistantNameFlow(ctx).first()

    suspend fun getVoiceName(ctx: Context): String = voiceNameFlow(ctx).first()

    suspend fun setPersonality(ctx: Context, personality: Personality) {
        val appCtx = ctx.applicationContext
        appCtx.assistantSettingsDataStore.edit { it[KEY_PERSONALITY] = personality.name }
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.PERSONALITY, personality.name)
        VoiceSessionManager.refreshInstructions(appCtx)
    }

    suspend fun setLanguage(ctx: Context, language: LanguagePreference) {
        val appCtx = ctx.applicationContext
        appCtx.assistantSettingsDataStore.edit { it[KEY_LANGUAGE] = language.name }
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.LANGUAGE, language.name)
        VoiceSessionManager.refreshInstructions(appCtx)
    }

    suspend fun setAssistantName(ctx: Context, name: String) {
        val appCtx = ctx.applicationContext
        val clean = name.trim().ifEmpty { AssistantBrand.NAME }
        appCtx.assistantSettingsDataStore.edit { it[KEY_ASSISTANT_NAME] = clean }
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.ASSISTANT_NAME, clean)
        VoiceSessionManager.refreshInstructions(appCtx)
    }

    suspend fun setVoiceName(ctx: Context, voiceName: String) {
        val appCtx = ctx.applicationContext
        val clean = voiceName.trim().ifEmpty { "Aoede" }
        appCtx.assistantSettingsDataStore.edit { it[KEY_VOICE_NAME] = clean }
        NovaPreferences.putString(appCtx, NovaPreferences.Keys.VOICE_NAME, clean)
        VoiceSessionManager.refreshInstructions(appCtx)
    }
}
