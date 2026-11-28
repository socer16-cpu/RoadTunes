package com.example

import androidx.media3.common.Player
import com.example.playback.SleepTimerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerEngineTest {

    @Test
    fun durationCountdownAndExtensionWorkMonotonically() {
        var now = 10_000L
        val engine = SleepTimerEngine(clockMs = { now })

        assertFalse(engine.isActive())
        assertEquals(0L, engine.remainingMs())

        // Start 15-minute timer
        val initialDuration = engine.startDuration(15)
        assertEquals(15 * 60_000L, initialDuration)
        assertTrue(engine.isActive())
        assertFalse(engine.isEndOfTrack())
        assertFalse(engine.hasDurationExpired())

        // Advance 5 minutes
        now += 5 * 60_000L
        assertEquals(10 * 60_000L, engine.remainingMs())
        assertEquals(1.0f, engine.computeFadeVolume(), 0.001f)

        // Extend by +5 minutes -> 15 minutes remaining again
        val extended = engine.extendByMinutes(5)
        assertEquals(15 * 60_000L, extended)
        assertEquals(15 * 60_000L, engine.remainingMs())

        // Advance into the 3-second smooth fade-out window (1.5s left)
        now += 15 * 60_000L - 1_500L
        val midFadeVolume = engine.computeFadeVolume()
        assertTrue("Expected volume between 0.4 and 0.65, got $midFadeVolume", midFadeVolume in 0.4f..0.65f)
        assertFalse(engine.hasDurationExpired())

        // Expire timer
        now += 1_500L
        assertTrue(engine.hasDurationExpired())
        assertEquals(0L, engine.remainingMs())
    }

    @Test
    fun endOfTrackTriggersOnAutoRepeatAndEndedButNotManualSeek() {
        val engine = SleepTimerEngine(clockMs = { 0L })
        engine.startEndOfTrack()

        assertTrue(engine.isActive())
        assertTrue(engine.isEndOfTrack())
        assertEquals(0L, engine.remainingMs())
        assertEquals(1.0f, engine.computeFadeVolume(), 0.001f)

        // Should pause on natural track completion or Repeat-One wrap
        assertTrue(engine.shouldPauseOnMediaTransition(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO))
        assertTrue(engine.shouldPauseOnMediaTransition(Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT))
        assertTrue(engine.shouldPauseOnPlaybackEnded())

        // Should NOT pause if user manually skips tracks
        assertFalse(engine.shouldPauseOnMediaTransition(Player.MEDIA_ITEM_TRANSITION_REASON_SEEK))

        // Cancelling clears all triggers
        engine.cancel()
        assertFalse(engine.isActive())
        assertFalse(engine.isEndOfTrack())
        assertFalse(engine.shouldPauseOnMediaTransition(Player.MEDIA_ITEM_TRANSITION_REASON_AUTO))
        assertFalse(engine.shouldPauseOnPlaybackEnded())
    }
}
