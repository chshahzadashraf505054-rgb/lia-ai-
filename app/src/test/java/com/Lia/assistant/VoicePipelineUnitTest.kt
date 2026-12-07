package com.Lia.assistant

import com.Lia.assistant.voice.EchoGuardController
import com.Lia.assistant.voice.LiveAudioIO
import com.Lia.assistant.voice.ToolCallDeduplicator
import com.Lia.assistant.voice.VoiceLatencyTrackerStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoicePipelineUnitTest {

    @Test
    fun toolCallDeduplicatorEvictsOldestAndPreservesBlankIds() {
        val dedup = ToolCallDeduplicator(maxSize = 3)
        assertTrue(dedup.shouldProcess(""))
        assertTrue(dedup.shouldProcess(""))
        assertTrue(dedup.shouldProcess("id1"))
        assertFalse(dedup.shouldProcess("id1"))
        assertTrue(dedup.shouldProcess("id2"))
        assertTrue(dedup.shouldProcess("id3"))
        assertTrue(dedup.shouldProcess("id4"))
        // id1 was evicted when maxSize=3 was exceeded
        assertTrue(dedup.shouldProcess("id1"))
        dedup.clear()
        assertTrue(dedup.shouldProcess("id2"))
    }

    @Test
    fun echoGuardMutesAcrossOverlappingPlaybackAndReleasesAfterTail() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val guard = EchoGuardController(
            scope = TestScope(testDispatcher),
            echoTailMs = 450L,
            watchdogMs = 60_000L
        )
        assertFalse(guard.isMicMuted())

        guard.notifyPlaybackStarted()
        guard.notifyPlaybackStarted()
        assertEquals(2, guard.activeCount())
        assertTrue(guard.isMicMuted())

        guard.notifyPlaybackStopped()
        assertEquals(1, guard.activeCount())
        assertTrue(guard.isMicMuted())

        guard.notifyPlaybackStopped()
        assertEquals(0, guard.activeCount())
        assertTrue(guard.isMicMuted())

        advanceTimeBy(440L)
        runCurrent()
        assertTrue(guard.isMicMuted())

        advanceTimeBy(20L)
        runCurrent()
        assertFalse(guard.isMicMuted())
    }

    @Test
    fun echoGuardWatchdogUnmutesIfStopCallbackNeverArrives() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        val guard = EchoGuardController(
            scope = TestScope(testDispatcher),
            echoTailMs = 450L,
            watchdogMs = 60_000L
        )
        guard.notifyPlaybackStarted()
        assertTrue(guard.isMicMuted())

        advanceTimeBy(59_999L)
        runCurrent()
        assertTrue(guard.isMicMuted())

        advanceTimeBy(2L)
        runCurrent()
        assertFalse(guard.isMicMuted())
        assertEquals(0, guard.activeCount())
    }

    @Test
    fun liveAudioRmsHandlesSilenceAndPeakAmplitude() {
        assertEquals(0f, LiveAudioIO.rms(ByteArray(0)), 0.0001f)
        assertEquals(0f, LiveAudioIO.rms(ByteArray(64)), 0.0001f)

        // Two little-endian 16-bit samples at +32767
        val loud = byteArrayOf(0xFF.toByte(), 0x7F, 0xFF.toByte(), 0x7F)
        val loudRms = LiveAudioIO.rms(loud)
        assertTrue("Expected near-1.0 RMS, got $loudRms", loudRms > 0.99f && loudRms <= 1.0f)
    }

    @Test
    fun latencyTrackerComputesSpansAndRejectsOutOfOrderMarks() {
        val tracker = VoiceLatencyTrackerStore()
        // Ignored before turnStart
        tracker.markFirstAudioSent(100L)
        tracker.markFirstResponseByte(150L)
        assertEquals(0L, tracker.latestTurn.value.firstAudioSentMs)

        tracker.markTurnStart(1000L)
        tracker.markFirstAudioSent(900L) // earlier than start -> ignored
        assertEquals(0L, tracker.latestTurn.value.firstAudioSentMs)

        tracker.markFirstAudioSent(1050L)
        tracker.markFirstResponseByte(1420L)
        tracker.markTurnComplete(1200L) // earlier than firstResponse -> ignored
        assertNull(tracker.latestTurn.value.speechToTurnCompleteMs)

        tracker.markTurnComplete(2100L)
        val latest = tracker.latestTurn.value
        assertEquals(420L, latest.speechToFirstByteMs)
        assertEquals(1100L, latest.speechToTurnCompleteMs)
        assertEquals(680L, latest.responseSpanMs)

        tracker.incrementReconnect()
        tracker.incrementReconnect()
        assertEquals(2, tracker.reconnectCount.value)
        tracker.reset()
        assertEquals(0, tracker.reconnectCount.value)
        assertNull(tracker.latestTurn.value.speechToFirstByteMs)
    }
}
