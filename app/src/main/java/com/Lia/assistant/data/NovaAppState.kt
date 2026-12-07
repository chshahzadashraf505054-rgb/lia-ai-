package com.Lia.assistant.data

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class ConversationTurnRecord(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long
)

data class ConversationRecord(
    val id: String,
    val title: String,
    val preview: String,
    val updatedAtMs: Long,
    val turns: List<ConversationTurnRecord>
)

@Stable
class NovaAppState(context: Context) {
    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    var themeMode by mutableStateOf(ThemeMode.DARK)
        private set

    var reducedMotion by mutableStateOf(false)
        private set

    var orbStyle by mutableStateOf(NovaOrbStyle.NOVA)
        private set

    var personality by mutableStateOf(Personality.NORMAL)
        private set

    var assistantName by mutableStateOf(AssistantBrand.NAME)
        private set

    var userName by mutableStateOf("")
        private set

    var language by mutableStateOf(LanguagePreference.AUTO)
        private set

    var voiceName by mutableStateOf("Aoede")
        private set

    var responseStyle by mutableStateOf("Balanced")
        private set

    var speechSpeed by mutableFloatStateOf(1.0f)
        private set

    var voiceVolume by mutableFloatStateOf(1.0f)
        private set

    var voiceInputEnabled by mutableStateOf(true)
        private set

    var wakeWordEnabled by mutableStateOf(false)
        private set

    var hasOnboarded by mutableStateOf(false)
        private set

    var conversations by mutableStateOf<List<ConversationRecord>>(emptyList())
        private set

    var isLoaded by mutableStateOf(false)
        private set

    init {
        loadFromPrefs()
    }

    private fun loadFromPrefs() {
        ioScope.launch {
            val loadedTheme = ThemeMode.entries.firstOrNull {
                it.name.equals(
                    NovaPreferences.getString(appContext, NovaPreferences.Keys.THEME_MODE, ThemeMode.DARK.name),
                    ignoreCase = true
                )
            } ?: ThemeMode.DARK

            val loadedReduced = NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.REDUCED_MOTION, false)
            val loadedOrb = NovaOrbStyle.entries.firstOrNull {
                it.name.equals(
                    NovaPreferences.getString(appContext, NovaPreferences.Keys.ORB_STYLE, NovaOrbStyle.NOVA.name),
                    ignoreCase = true
                )
            } ?: NovaOrbStyle.NOVA
            val loadedPersonality = Personality.fromStored(
                NovaPreferences.getString(appContext, NovaPreferences.Keys.PERSONALITY, Personality.NORMAL.name)
            )
            val loadedAssistantName = NovaPreferences.getString(
                appContext, NovaPreferences.Keys.ASSISTANT_NAME, AssistantBrand.NAME
            ).ifBlank { AssistantBrand.NAME }
            val loadedUserName = NovaPreferences.getString(appContext, NovaPreferences.Keys.USER_NAME, "")
            val loadedLanguage = LanguagePreference.fromStored(
                NovaPreferences.getString(appContext, NovaPreferences.Keys.LANGUAGE, LanguagePreference.AUTO.name)
            )
            val loadedVoiceName = NovaPreferences.getString(
                appContext, NovaPreferences.Keys.VOICE_NAME, "Aoede"
            ).ifBlank { "Aoede" }
            val loadedResponseStyle = NovaPreferences.getString(
                appContext, NovaPreferences.Keys.RESPONSE_STYLE, "Balanced"
            ).ifBlank { "Balanced" }
            val loadedSpeed = NovaPreferences.getFloat(appContext, NovaPreferences.Keys.SPEECH_SPEED, 1.0f)
                .coerceIn(0.6f, 1.6f)
            val loadedVolume = NovaPreferences.getFloat(appContext, NovaPreferences.Keys.VOICE_VOLUME, 1.0f)
                .coerceIn(0.1f, 1.0f)
            val loadedVoiceInput = NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.VOICE_INPUT_ENABLED, true)
            val loadedWakeWord = NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.WAKE_WORD_ENABLED, false)
            val loadedOnboarded = NovaPreferences.getBoolean(appContext, NovaPreferences.Keys.HAS_ONBOARDED, false)
            val loadedConversations = parseConversations(
                NovaPreferences.getString(appContext, NovaPreferences.Keys.CONVERSATIONS_JSON, "")
            )

            themeMode = loadedTheme
            reducedMotion = loadedReduced
            orbStyle = loadedOrb
            personality = loadedPersonality
            assistantName = loadedAssistantName
            userName = loadedUserName
            language = loadedLanguage
            voiceName = loadedVoiceName
            responseStyle = loadedResponseStyle
            speechSpeed = loadedSpeed
            voiceVolume = loadedVolume
            voiceInputEnabled = loadedVoiceInput
            wakeWordEnabled = loadedWakeWord
            hasOnboarded = loadedOnboarded
            conversations = loadedConversations
            isLoaded = true
        }
    }

    fun applyThemeMode(mode: ThemeMode) {
        themeMode = mode
        ioScope.launch {
            NovaPreferences.putString(appContext, NovaPreferences.Keys.THEME_MODE, mode.name)
        }
    }

    fun applyReducedMotion(enabled: Boolean) {
        reducedMotion = enabled
        ioScope.launch {
            NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.REDUCED_MOTION, enabled)
        }
    }

    fun applyOrbStyle(style: NovaOrbStyle) {
        orbStyle = style
        ioScope.launch {
            NovaPreferences.putString(appContext, NovaPreferences.Keys.ORB_STYLE, style.name)
        }
    }

    fun applyPersonality(value: Personality) {
        personality = value
        ioScope.launch {
            PersonalityRepository.setPersonality(appContext, value)
        }
    }

    fun applyAssistantName(name: String) {
        val clean = name.trim().ifEmpty { AssistantBrand.NAME }
        assistantName = clean
        ioScope.launch {
            PersonalityRepository.setAssistantName(appContext, clean)
        }
    }

    fun applyUserName(name: String) {
        val clean = name.trim()
        userName = clean
        ioScope.launch {
            NovaPreferences.putString(appContext, NovaPreferences.Keys.USER_NAME, clean)
        }
    }

    fun applyLanguage(value: LanguagePreference) {
        language = value
        ioScope.launch {
            PersonalityRepository.setLanguage(appContext, value)
        }
    }

    fun applyVoiceName(name: String) {
        val clean = name.trim().ifEmpty { "Aoede" }
        voiceName = clean
        ioScope.launch {
            PersonalityRepository.setVoiceName(appContext, clean)
        }
    }

    fun applyResponseStyle(style: String) {
        responseStyle = style
        ioScope.launch {
            NovaPreferences.putString(appContext, NovaPreferences.Keys.RESPONSE_STYLE, style)
        }
    }

    fun applySpeechSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.6f, 1.6f)
        speechSpeed = clamped
        ioScope.launch {
            NovaPreferences.putFloat(appContext, NovaPreferences.Keys.SPEECH_SPEED, clamped)
        }
    }

    fun applyVoiceVolume(volume: Float) {
        val clamped = volume.coerceIn(0.1f, 1.0f)
        voiceVolume = clamped
        ioScope.launch {
            NovaPreferences.putFloat(appContext, NovaPreferences.Keys.VOICE_VOLUME, clamped)
        }
    }

    fun applyVoiceInputEnabled(enabled: Boolean) {
        voiceInputEnabled = enabled
        ioScope.launch {
            NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.VOICE_INPUT_ENABLED, enabled)
        }
    }

    fun applyWakeWordEnabled(enabled: Boolean) {
        wakeWordEnabled = enabled
        ioScope.launch {
            NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.WAKE_WORD_ENABLED, enabled)
        }
    }

    fun applyHasOnboarded(onboarded: Boolean) {
        hasOnboarded = onboarded
        ioScope.launch {
            NovaPreferences.putBoolean(appContext, NovaPreferences.Keys.HAS_ONBOARDED, onboarded)
        }
    }

    fun applyConversation(record: ConversationRecord) {
        val updated = (listOf(record) + conversations.filterNot { it.id == record.id }).take(50)
        conversations = updated
        persistConversations(updated)
    }

    fun removeConversation(id: String) {
        val updated = conversations.filterNot { it.id == id }
        conversations = updated
        persistConversations(updated)
    }

    fun clearAllConversations() {
        conversations = emptyList()
        persistConversations(emptyList())
    }

    private fun persistConversations(list: List<ConversationRecord>) {
        ioScope.launch {
            val arr = JSONArray()
            list.forEach { conv ->
                val obj = JSONObject()
                obj.put("id", conv.id)
                obj.put("title", conv.title)
                obj.put("preview", conv.preview)
                obj.put("updatedAtMs", conv.updatedAtMs)
                val turnsArr = JSONArray()
                conv.turns.takeLast(60).forEach { turn ->
                    turnsArr.put(
                        JSONObject()
                            .put("id", turn.id)
                            .put("isUser", turn.isUser)
                            .put("text", turn.text)
                            .put("timestampMs", turn.timestampMs)
                    )
                }
                obj.put("turns", turnsArr)
                arr.put(obj)
            }
            NovaPreferences.putString(appContext, NovaPreferences.Keys.CONVERSATIONS_JSON, arr.toString())
        }
    }

    private fun parseConversations(raw: String): List<ConversationRecord> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val turnsArr = obj.optJSONArray("turns") ?: JSONArray()
                    val turns = buildList {
                        for (j in 0 until turnsArr.length()) {
                            val t = turnsArr.optJSONObject(j) ?: continue
                            add(
                                ConversationTurnRecord(
                                    id = t.optString("id"),
                                    isUser = t.optBoolean("isUser"),
                                    text = t.optString("text"),
                                    timestampMs = t.optLong("timestampMs")
                                )
                            )
                        }
                    }
                    add(
                        ConversationRecord(
                            id = obj.optString("id"),
                            title = obj.optString("title"),
                            preview = obj.optString("preview"),
                            updatedAtMs = obj.optLong("updatedAtMs"),
                            turns = turns
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
