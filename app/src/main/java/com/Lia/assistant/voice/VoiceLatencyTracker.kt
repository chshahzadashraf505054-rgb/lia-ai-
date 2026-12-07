package com.Lia.assistant.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceTurnLatency(
    val turnStartMs: Long = 0L,
    val firstAudioSentMs: Long = 0L,
    val firstResponseByteMs: Long = 0L,
    val turnCompleteMs: Long = 0L
) {
    val speechToFirstByteMs: Long?
        get() = if (turnStartMs > 0L && firstResponseByteMs >= turnStartMs) {
            firstResponseByteMs - turnStartMs
        } else null

    val speechToTurnCompleteMs: Long?
        get() = if (turnStartMs > 0L && turnCompleteMs >= turnStartMs) {
            turnCompleteMs - turnStartMs
        } else null

    val responseSpanMs: Long?
        get() = if (firstResponseByteMs > 0L && turnCompleteMs >= firstResponseByteMs) {
            turnCompleteMs - firstResponseByteMs
        } else null
}

open class VoiceLatencyTrackerStore {
    private val lock = Any()

    private val _latestTurn = MutableStateFlow(VoiceTurnLatency())
    val latestTurn: StateFlow<VoiceTurnLatency> = _latestTurn.asStateFlow()

    private val _reconnectCount = MutableStateFlow(0)
    val reconnectCount: StateFlow<Int> = _reconnectCount.asStateFlow()

    private var currentTurnStart = 0L
    private var currentFirstAudio = 0L
    private var currentFirstResponse = 0L
    private var currentTurnComplete = 0L

    fun markTurnStart(timestampMs: Long) {
        if (timestampMs <= 0L) return
        synchronized(lock) {
            currentTurnStart = timestampMs
            currentFirstAudio = 0L
            currentFirstResponse = 0L
            currentTurnComplete = 0L
            emitLocked()
        }
    }

    fun markFirstAudioSent(timestampMs: Long) {
        synchronized(lock) {
            if (currentTurnStart <= 0L || timestampMs < currentTurnStart || currentFirstAudio > 0L) return
            currentFirstAudio = timestampMs
            emitLocked()
        }
    }

    fun markFirstResponseByte(timestampMs: Long) {
        synchronized(lock) {
            if (currentTurnStart <= 0L || timestampMs < currentTurnStart || currentFirstResponse > 0L) return
            currentFirstResponse = timestampMs
            emitLocked()
        }
    }

    fun markTurnComplete(timestampMs: Long) {
        synchronized(lock) {
            val anchor = maxOf(currentTurnStart, currentFirstResponse)
            if (currentTurnStart <= 0L || timestampMs < anchor || currentTurnComplete > 0L) return
            currentTurnComplete = timestampMs
            emitLocked()
        }
    }

    fun incrementReconnect() {
        _reconnectCount.value = _reconnectCount.value + 1
    }

    fun resetReconnectCount() {
        _reconnectCount.value = 0
    }

    fun reset() {
        synchronized(lock) {
            currentTurnStart = 0L
            currentFirstAudio = 0L
            currentFirstResponse = 0L
            currentTurnComplete = 0L
            _latestTurn.value = VoiceTurnLatency()
            _reconnectCount.value = 0
        }
    }

    private fun emitLocked() {
        _latestTurn.value = VoiceTurnLatency(
            turnStartMs = currentTurnStart,
            firstAudioSentMs = currentFirstAudio,
            firstResponseByteMs = currentFirstResponse,
            turnCompleteMs = currentTurnComplete
        )
    }
}

object VoiceLatencyTracker : VoiceLatencyTrackerStore()
