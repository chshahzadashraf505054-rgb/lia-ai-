package com.Lia.assistant.voice

import android.content.Context
import com.Lia.assistant.action.ActionExecutor
import com.Lia.assistant.action.InstalledAppLabelCache
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.data.Personality
import com.Lia.assistant.data.PersonalityRepository
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.license.AccessKeyManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

object VoiceSessionManager {
    private const val MAX_RECONNECT_ATTEMPTS = 5
    private const val RECONNECT_DELAY_MS = 1200L
    private const val PLAYBACK_SILENCE_WATCHDOG_MS = 300L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectMutex = Mutex()
    private val reconnectMutex = Mutex()
    private val sessionEpoch = AtomicLong(0L)

    private val _state = MutableStateFlow(NovaOrbState.IDLE)
    val state: StateFlow<NovaOrbState> = _state.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val _statusText = MutableStateFlow("Tap to talk")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _currentPersonality = MutableStateFlow(Personality.NORMAL)
    val currentPersonality: StateFlow<Personality> = _currentPersonality.asStateFlow()

    private val _currentLanguage = MutableStateFlow(LanguagePreference.AUTO)
    val currentLanguage: StateFlow<LanguagePreference> = _currentLanguage.asStateFlow()

    private val _detectedLanguage = MutableStateFlow(DetectedLanguage.UNKNOWN)
    val detectedLanguage: StateFlow<DetectedLanguage> = _detectedLanguage.asStateFlow()

    private val _vadActive = MutableStateFlow(false)
    val vadActive: StateFlow<Boolean> = _vadActive.asStateFlow()

    private val memory = ConversationMemory()

    @Volatile
    private var currentClient: GeminiLiveClient? = null
    @Volatile
    private var audioIO: LiveAudioIO? = null
    @Volatile
    private var micStarted = false
    @Volatile
    private var inResponseTurn = false
    @Volatile
    private var reconnectAttempts = 0
    @Volatile
    private var activeAssistantName = AssistantBrand.NAME

    private var playbackWatchdogJob: Job? = null
    private var reconnectJob: Job? = null
    private var vadDecayJob: Job? = null

    fun start(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (_isActive.value) return

        val licenseGateError = AccessKeyManager.checkVoiceAccessError(appCtx)
        if (licenseGateError != null) {
            _lastError.value = licenseGateError
            _state.value = NovaOrbState.ERROR
            _statusText.value = licenseGateError
            return
        }

        if (!ApiKeyStore.hasKey(appCtx)) {
            val msg = "Add your Gemini API key in Settings first."
            _lastError.value = msg
            _state.value = NovaOrbState.ERROR
            _statusText.value = msg
            return
        }

        _lastError.value = null
        _state.value = NovaOrbState.CONNECTING
        _statusText.value = "Connecting..."
        _amplitude.value = 0f
        _muted.value = false
        _vadActive.value = false
        _detectedLanguage.value = DetectedLanguage.UNKNOWN
        _isActive.value = true

        memory.clear()
        VoiceLatencyTracker.reset()
        reconnectAttempts = 0
        micStarted = false
        inResponseTurn = false

        InstalledAppLabelCache.prewarm(appCtx)

        val volume = NovaPreferences.getFloat(appCtx, NovaPreferences.Keys.VOICE_VOLUME, 1.0f)
            .coerceIn(0.1f, 1.0f)

        val io = LiveAudioIO(
            onMicChunk = { bytes ->
                if (_isActive.value && !_muted.value && !EchoGuard.isMicMuted()) {
                    currentClient?.sendAudio(bytes)
                }
            },
            onMicAmplitude = { rms ->
                if (_state.value == NovaOrbState.LISTENING && !_muted.value && !EchoGuard.isMicMuted()) {
                    _amplitude.value = rms
                    if (rms > 0.03f) {
                        _vadActive.value = true
                        vadDecayJob?.cancel()
                        vadDecayJob = scope.launch {
                            delay(450L)
                            _vadActive.value = false
                        }
                        if (VoiceLatencyTracker.latestTurn.value.turnStartMs == 0L ||
                            VoiceLatencyTracker.latestTurn.value.turnCompleteMs > 0L
                        ) {
                            val now = System.currentTimeMillis()
                            VoiceLatencyTracker.markTurnStart(now)
                            VoiceLatencyTracker.markFirstAudioSent(now)
                        }
                    }
                }
            }
        ).apply {
            setVolume(volume)
        }
        audioIO = io

        scope.launch {
            connectMutex.withLock {
                if (_isActive.value) {
                    connectSessionLocked(appCtx, isResuming = false)
                }
            }
        }
    }

    private suspend fun connectSessionLocked(appCtx: Context, isResuming: Boolean) {
        val epoch = sessionEpoch.incrementAndGet()
        currentClient?.disconnect()
        currentClient = null
        endResponseTurnIfNeeded()

        val personality = PersonalityRepository.getPersonality(appCtx)
        val language = PersonalityRepository.getLanguage(appCtx)
        val assistantName = PersonalityRepository.getAssistantName(appCtx)
        val uiVoice = PersonalityRepository.getVoiceName(appCtx)

        activeAssistantName = assistantName
        _currentPersonality.value = personality
        _currentLanguage.value = language

        val recap = if (isResuming) memory.recap() else null
        val systemInstruction = PersonalityPromptBuilder.build(
            personality = personality,
            language = language,
            detectedLanguage = _detectedLanguage.value,
            recap = recap,
            assistantName = assistantName
        )

        val geminiVoice = mapVoiceName(uiVoice)
        val apiKey = ApiKeyStore.getKey(appCtx)
        if (apiKey.isBlank()) {
            _lastError.value = "Missing Gemini API key"
            _state.value = NovaOrbState.ERROR
            _statusText.value = "Add your Gemini API key in Settings"
            _isActive.value = false
            return
        }

        val client = GeminiLiveClient(
            apiKey = apiKey,
            listener = object : GeminiLiveClient.Listener {
                override fun onSetupComplete() {
                    if (epoch != sessionEpoch.get()) return
                    reconnectAttempts = 0
                    _lastError.value = null
                    _state.value = NovaOrbState.LISTENING
                    _statusText.value = "$activeAssistantName is listening..."
                    if (!micStarted) {
                        val started = audioIO?.startMic() == true
                        micStarted = started
                        if (!started) {
                            _lastError.value = "Microphone permission required"
                            _state.value = NovaOrbState.ERROR
                            _statusText.value = "Microphone permission required"
                        }
                    }
                }

                override fun onAudioChunk(bytes: ByteArray) {
                    if (epoch != sessionEpoch.get()) return
                    if (!inResponseTurn) {
                        inResponseTurn = true
                        EchoGuard.notifyPlaybackStarted()
                        VoiceLatencyTracker.markFirstResponseByte(System.currentTimeMillis())
                    }
                    val rms = audioIO?.playChunk(bytes) ?: 0f
                    _state.value = NovaOrbState.SPEAKING
                    _amplitude.value = rms
                    _statusText.value = "$activeAssistantName is speaking..."

                    playbackWatchdogJob?.cancel()
                    playbackWatchdogJob = scope.launch {
                        delay(PLAYBACK_SILENCE_WATCHDOG_MS)
                        if (epoch == sessionEpoch.get() && inResponseTurn) {
                            endResponseTurnIfNeeded()
                            _state.value = NovaOrbState.LISTENING
                            _amplitude.value = 0f
                            _statusText.value = "$activeAssistantName is listening..."
                        }
                    }
                }

                override fun onInputTranscript(text: String) {
                    if (epoch != sessionEpoch.get()) return
                    memory.addUserTurn(text)
                    val detected = LanguageDetector.detect(text)
                    if (detected != DetectedLanguage.UNKNOWN) {
                        _detectedLanguage.value = detected
                    }
                }

                override fun onOutputTranscript(text: String) {
                    if (epoch != sessionEpoch.get()) return
                    memory.addAssistantTurn(text)
                }

                override fun onToolCall(id: String, name: String, args: JSONObject) {
                    if (epoch != sessionEpoch.get()) return
                    _state.value = NovaOrbState.THINKING
                    _statusText.value = "$activeAssistantName is thinking..."

                    if (name == "build_website") {
                        val prompt = args.optString("prompt").ifBlank { "Modern interactive website" }
                        ForgeController.start(appCtx, prompt, openScreen = true)
                        currentClient?.sendToolResponse(
                            id = id,
                            name = name,
                            resultJson = JSONObject().put("result", "forge_started")
                        )
                        return
                    }

                    scope.launch {
                        val gateError = AccessKeyManager.checkToolAccessError(appCtx)
                        val result = if (gateError != null) {
                            JSONObject().put("error", gateError)
                        } else {
                            ActionExecutor.execute(appCtx, name, args)
                        }
                        if (epoch == sessionEpoch.get()) {
                            currentClient?.sendToolResponse(id, name, result)
                        }
                    }
                }

                override fun onTurnComplete() {
                    if (epoch != sessionEpoch.get()) return
                    playbackWatchdogJob?.cancel()
                    endResponseTurnIfNeeded()
                    VoiceLatencyTracker.markTurnComplete(System.currentTimeMillis())
                    _state.value = NovaOrbState.LISTENING
                    _amplitude.value = 0f
                    _statusText.value = "$activeAssistantName is listening..."
                }

                override fun onInterrupted() {
                    if (epoch != sessionEpoch.get()) return
                    playbackWatchdogJob?.cancel()
                    audioIO?.flushPlayback()
                    endResponseTurnIfNeeded()
                    _state.value = NovaOrbState.LISTENING
                    _amplitude.value = 0f
                    _statusText.value = "$activeAssistantName is listening..."
                }

                override fun onError(message: String) {
                    if (epoch != sessionEpoch.get()) return
                    _lastError.value = message
                    if (_isActive.value) {
                        scheduleReconnect(appCtx)
                    }
                }

                override fun onClosed() {
                    if (epoch != sessionEpoch.get()) return
                    if (_isActive.value) {
                        scheduleReconnect(appCtx)
                    }
                }
            }
        )
        currentClient = client
        _state.value = NovaOrbState.CONNECTING
        _statusText.value = if (isResuming) "Reconnecting..." else "Connecting..."
        client.connect(systemInstruction = systemInstruction, voiceName = geminiVoice)
    }

    private fun scheduleReconnect(appCtx: Context) {
        scope.launch {
            reconnectMutex.withLock {
                if (!_isActive.value) return@withLock
                if (reconnectJob?.isActive == true) return@withLock

                reconnectJob = scope.launch {
                    reconnectAttempts++
                    if (reconnectAttempts > MAX_RECONNECT_ATTEMPTS) {
                        val msg = "Connection lost - tap Stop and reopen Voice Mode"
                        _lastError.value = msg
                        _state.value = NovaOrbState.ERROR
                        _statusText.value = msg
                        _isActive.value = false
                        currentClient?.disconnect()
                        currentClient = null
                        audioIO?.release()
                        audioIO = null
                        EchoGuard.reset()
                        return@launch
                    }

                    VoiceLatencyTracker.incrementReconnect()
                    _state.value = NovaOrbState.CONNECTING
                    _statusText.value = "Reconnecting ($reconnectAttempts/$MAX_RECONNECT_ATTEMPTS)..."
                    delay(RECONNECT_DELAY_MS)
                    if (_isActive.value) {
                        connectMutex.withLock {
                            if (_isActive.value) {
                                connectSessionLocked(appCtx, isResuming = true)
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshInstructions(ctx: Context) {
        val appCtx = ctx.applicationContext
        if (!_isActive.value) return
        scope.launch {
            connectMutex.withLock {
                if (_isActive.value) {
                    connectSessionLocked(appCtx, isResuming = true)
                }
            }
        }
    }

    fun toggleMute() {
        val next = !_muted.value
        _muted.value = next
        if (next) {
            _amplitude.value = 0f
            _vadActive.value = false
        }
    }

    fun setVolume(volume: Float) {
        audioIO?.setVolume(volume)
    }

    fun stop() {
        sessionEpoch.incrementAndGet()
        reconnectJob?.cancel()
        reconnectJob = null
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = null
        vadDecayJob?.cancel()
        vadDecayJob = null

        _isActive.value = false
        inResponseTurn = false
        micStarted = false

        currentClient?.disconnect()
        currentClient = null

        audioIO?.release()
        audioIO = null

        EchoGuard.reset()
        memory.clear()

        _state.value = NovaOrbState.IDLE
        _amplitude.value = 0f
        _muted.value = false
        _vadActive.value = false
        _statusText.value = "Tap to talk"
    }

    private fun endResponseTurnIfNeeded() {
        if (inResponseTurn) {
            inResponseTurn = false
            EchoGuard.notifyPlaybackStopped()
        }
    }

    private fun mapVoiceName(uiVoice: String): String {
        return when (uiVoice.trim().lowercase()) {
            "aoede", "lia", "warm", "pearl" -> "Aoede"
            "kore", "bright", "clear" -> "Kore"
            "charon", "deep", "calm" -> "Charon"
            "fenrir", "bold" -> "Fenrir"
            "puck", "playful" -> "Puck"
            else -> "Aoede"
        }
    }
}
