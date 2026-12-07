package com.Lia.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

open class EchoGuardController(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val echoTailMs: Long = ECHO_TAIL_MS,
    private val watchdogMs: Long = WATCHDOG_MS
) {
    companion object {
        const val ECHO_TAIL_MS = 450L
        const val WATCHDOG_MS = 60_000L
    }

    private val lock = Any()
    private var activePlaybackCount = 0
    @Volatile
    private var micMuted = false
    private var tailJob: Job? = null
    private var watchdogJob: Job? = null

    fun notifyPlaybackStarted() {
        synchronized(lock) {
            activePlaybackCount++
            micMuted = true
            tailJob?.cancel()
            tailJob = null
            watchdogJob?.cancel()
            watchdogJob = scope.launch {
                delay(watchdogMs)
                synchronized(lock) {
                    activePlaybackCount = 0
                    micMuted = false
                    watchdogJob = null
                }
            }
        }
    }

    fun notifyPlaybackStopped() {
        synchronized(lock) {
            if (activePlaybackCount > 0) {
                activePlaybackCount--
            }
            if (activePlaybackCount == 0) {
                tailJob?.cancel()
                tailJob = scope.launch {
                    delay(echoTailMs)
                    synchronized(lock) {
                        if (activePlaybackCount == 0) {
                            micMuted = false
                            watchdogJob?.cancel()
                            watchdogJob = null
                        }
                    }
                }
            }
        }
    }

    fun isMicMuted(): Boolean = micMuted

    fun activeCount(): Int = synchronized(lock) { activePlaybackCount }

    fun reset() {
        synchronized(lock) {
            tailJob?.cancel()
            tailJob = null
            watchdogJob?.cancel()
            watchdogJob = null
            activePlaybackCount = 0
            micMuted = false
        }
    }
}

object EchoGuard : EchoGuardController()

class LiveAudioIO(
    private val onMicChunk: (ByteArray) -> Unit,
    private val onMicAmplitude: (Float) -> Unit
) {
    companion object {
        private const val MIC_SAMPLE_RATE = 16000
        private const val PLAYBACK_SAMPLE_RATE = 24000
        private const val MIC_CHUNK_BYTES = 2048

        fun rms(pcmBytes: ByteArray): Float {
            val sampleCount = pcmBytes.size / 2
            if (sampleCount <= 0) return 0f
            var sumSq = 0.0
            var i = 0
            while (i + 1 < pcmBytes.size) {
                val lo = pcmBytes[i].toInt() and 0xFF
                val hi = pcmBytes[i + 1].toInt()
                val sample = (hi shl 8) or lo
                val d = sample.toDouble()
                sumSq += d * d
                i += 2
            }
            val meanSq = sumSq / sampleCount
            return (sqrt(meanSq) / 32768.0).toFloat().coerceIn(0f, 1f)
        }
    }

    @Volatile
    private var recording = false
    private var micThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var gainControl: AutomaticGainControl? = null

    private val playbackLock = Any()
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var playbackVolume = 1.0f

    @SuppressLint("MissingPermission")
    fun startMic(): Boolean {
        if (recording) return true
        return try {
            val minBuf = AudioRecord.getMinBufferSize(
                MIC_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferSize = maxOf(minBuf, 4096)
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                MIC_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                return false
            }
            val sessionId = record.audioSessionId
            try {
                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                }
            } catch (_: Throwable) {
            }
            try {
                if (NoiseSuppressor.isAvailable()) {
                    noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }
            } catch (_: Throwable) {
            }
            try {
                if (AutomaticGainControl.isAvailable()) {
                    gainControl = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
                }
            } catch (_: Throwable) {
            }

            audioRecord = record
            recording = true
            record.startRecording()

            micThread = Thread({
                val buf = ByteArray(MIC_CHUNK_BYTES)
                while (recording) {
                    val read = try {
                        record.read(buf, 0, buf.size)
                    } catch (_: Throwable) {
                        -1
                    }
                    if (read > 0) {
                        val chunk = if (read == buf.size) buf.copyOf() else buf.copyOf(read)
                        val level = rms(chunk)
                        onMicAmplitude(level)
                        onMicChunk(chunk)
                    } else if (read < 0) {
                        break
                    }
                }
            }, "LiaMicCapture").apply {
                priority = Thread.MAX_PRIORITY
                start()
            }
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun playChunk(bytes: ByteArray): Float {
        if (bytes.isEmpty()) return 0f
        synchronized(playbackLock) {
            val track = ensureAudioTrackLocked() ?: return 0f
            try {
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                }
                track.write(bytes, 0, bytes.size)
            } catch (_: Throwable) {
            }
        }
        return rms(bytes)
    }

    fun flushPlayback() {
        synchronized(playbackLock) {
            val track = audioTrack ?: return
            try {
                track.pause()
                track.flush()
                track.play()
            } catch (_: Throwable) {
            }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        playbackVolume = clamped
        synchronized(playbackLock) {
            try {
                audioTrack?.setVolume(clamped)
            } catch (_: Throwable) {
            }
        }
    }

    private fun ensureAudioTrackLocked(): AudioTrack? {
        audioTrack?.let { return it }
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                PLAYBACK_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val safeMin = if (minBuf > 0) minBuf else 4096
            val bufSize = safeMin * 4
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(PLAYBACK_SAMPLE_RATE)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build().also { track ->
                    track.setVolume(playbackVolume)
                    track.play()
                    audioTrack = track
                }
        } catch (_: Throwable) {
            null
        }
    }

    fun stopMic() {
        recording = false
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        try {
            micThread?.join(300)
        } catch (_: Throwable) {
        }
        micThread = null
        try { echoCanceler?.release() } catch (_: Throwable) {}
        try { noiseSuppressor?.release() } catch (_: Throwable) {}
        try { gainControl?.release() } catch (_: Throwable) {}
        echoCanceler = null
        noiseSuppressor = null
        gainControl = null
        try { audioRecord?.release() } catch (_: Throwable) {}
        audioRecord = null
    }

    fun release() {
        stopMic()
        synchronized(playbackLock) {
            try {
                audioTrack?.pause()
                audioTrack?.flush()
                audioTrack?.release()
            } catch (_: Throwable) {
            }
            audioTrack = null
        }
    }
}
