package com.example.playback

import android.os.SystemClock
import androidx.media3.common.Player

sealed interface SleepTimerMode {
    data object Off : SleepTimerMode
    data class Duration(val endElapsedRealtimeMs: Long) : SleepTimerMode
    data object EndOfTrack : SleepTimerMode
}

/**
 * Monotonic sleep timer engine supporting fixed/custom durations (with 3-second smooth fade-out)
 * and pausing automatically when the current track finishes (including repeat-one and end-of-queue).
 */
class SleepTimerEngine(
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    companion object {
        const val FADE_OUT_WINDOW_MS = 3_000L
        const val MIN_FADE_VOLUME = 0.05f
    }

    var mode: SleepTimerMode = SleepTimerMode.Off
        private set

    fun startDuration(minutes: Int): Long {
        val safeMinutes = minutes.coerceIn(1, 240)
        val durationMs = safeMinutes * 60_000L
        mode = SleepTimerMode.Duration(endElapsedRealtimeMs = clockMs() + durationMs)
        return durationMs
    }

    fun extendByMinutes(extraMinutes: Int): Long {
        val safeExtra = extraMinutes.coerceIn(1, 120)
        val extraMs = safeExtra * 60_000L
        val current = mode
        return if (current is SleepTimerMode.Duration) {
            val base = maxOf(current.endElapsedRealtimeMs, clockMs())
            val newEnd = base + extraMs
            mode = SleepTimerMode.Duration(endElapsedRealtimeMs = newEnd)
            (newEnd - clockMs()).coerceAtLeast(0L)
        } else {
            startDuration(safeExtra)
        }
    }

    fun startEndOfTrack() {
        mode = SleepTimerMode.EndOfTrack
    }

    fun cancel() {
        mode = SleepTimerMode.Off
    }

    fun remainingMs(): Long {
        val current = mode
        return if (current is SleepTimerMode.Duration) {
            (current.endElapsedRealtimeMs - clockMs()).coerceAtLeast(0L)
        } else {
            0L
        }
    }

    fun isEndOfTrack(): Boolean = mode is SleepTimerMode.EndOfTrack

    fun isActive(): Boolean = when (mode) {
        SleepTimerMode.Off -> false
        SleepTimerMode.EndOfTrack -> true
        is SleepTimerMode.Duration -> remainingMs() > 0L
    }

    fun hasDurationExpired(): Boolean {
        val current = mode
        return current is SleepTimerMode.Duration && clockMs() >= current.endElapsedRealtimeMs
    }

    fun computeFadeVolume(): Float {
        val current = mode
        if (current !is SleepTimerMode.Duration) return 1.0f
        val remaining = (current.endElapsedRealtimeMs - clockMs()).coerceAtLeast(0L)
        if (remaining > FADE_OUT_WINDOW_MS) return 1.0f
        if (remaining <= 0L) return MIN_FADE_VOLUME
        val fraction = remaining.toFloat() / FADE_OUT_WINDOW_MS.toFloat()
        return (MIN_FADE_VOLUME + (1.0f - MIN_FADE_VOLUME) * fraction).coerceIn(MIN_FADE_VOLUME, 1.0f)
    }

    fun shouldPauseOnMediaTransition(reason: Int): Boolean {
        if (mode !is SleepTimerMode.EndOfTrack) return false
        return reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
    }

    fun shouldPauseOnPlaybackEnded(): Boolean {
        return mode is SleepTimerMode.EndOfTrack
    }
}
