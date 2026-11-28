package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.data.repository.MusicRepository
import com.example.model.EqualizerState
import com.example.model.RepeatOption
import com.example.model.Track
import com.example.playback.MediaItemMapper.toMediaItem
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Discrete playback UI state. High-frequency playback position updates live in
 * [PlaybackController.positionMs] so scrolling screens (Library, Playlists, etc.)
 * do not recompose four times per second while music is playing.
 */
data class PlaybackUiState(
    val isConnected: Boolean = false,
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatOption: RepeatOption = RepeatOption.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val sleepTimerEndOfTrack: Boolean = false,
    val equalizerState: EqualizerState = EqualizerState()
)

class PlaybackController(
    private val context: Context,
    private val repository: MusicRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private var browserFuture: ListenableFuture<MediaBrowser>? = null
    private var browser: MediaBrowser? = null
    private var progressJob: Job? = null

    private var knownTracksByUri: Map<String, Track> = emptyMap()

    private data class PendingPlayRequest(
        val tracks: List<Track>,
        val startIndex: Int,
        val shuffle: Boolean
    )

    private var pendingPlayRequest: PendingPlayRequest? = null
    private var lastPlayTrackUri: String? = null
    private var lastPlayRequestElapsedMs: Long = 0L

    private val controllerListener = object : MediaBrowser.Listener {
        override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
            val remaining = extras.getLong(RoadTunesMediaService.EXTRA_SLEEP_REMAINING_MS, _state.value.sleepTimerRemainingMs)
            val endOfTrack = extras.getBoolean(RoadTunesMediaService.EXTRA_SLEEP_END_OF_TRACK, _state.value.sleepTimerEndOfTrack)
            val eqState = parseEqualizerFromExtras(extras, _state.value.equalizerState)
            _state.update {
                it.copy(
                    sleepTimerRemainingMs = remaining,
                    sleepTimerEndOfTrack = endOfTrack,
                    equalizerState = eqState
                )
            }
        }

        override fun onDisconnected(controller: MediaController) {
            browser = null
            browserFuture = null
            _state.update { it.copy(isConnected = false) }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val shouldRebuildQueue = events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION
            )
            syncFromPlayer(rebuildQueue = shouldRebuildQueue)
        }
    }

    init {
        scope.launch {
            val savedEq = repository.preferences.getSavedEqualizerState()
            _state.update { it.copy(equalizerState = savedEq) }
        }
        scope.launch {
            repository.tracks.collect { list ->
                knownTracksByUri = list.associateBy { it.uriString }
                syncFromPlayer(rebuildQueue = true)
            }
        }
        scope.launch {
            repository.excludedTrackUris.collect { excludedUris ->
                if (excludedUris.isNotEmpty()) {
                    removeTracksByUris(excludedUris)
                }
            }
        }
        connect()
    }

    fun connect() {
        if (browserFuture != null) return
        val token = SessionToken(context, ComponentName(context, RoadTunesMediaService::class.java))
        val future = MediaBrowser.Builder(context, token)
            .setListener(controllerListener)
            .buildAsync()
        browserFuture = future
        future.addListener({
            runCatching {
                val connectedBrowser = future.get()
                browser = connectedBrowser
                connectedBrowser.addListener(playerListener)
                _state.update { it.copy(isConnected = true) }

                val pending = pendingPlayRequest
                if (pending != null) {
                    pendingPlayRequest = null
                    executePlayTracks(connectedBrowser, pending.tracks, pending.startIndex, pending.shuffle)
                } else {
                    syncFromPlayer(rebuildQueue = true)
                }
                startProgressLoop()
            }.onFailure {
                browserFuture = null
            }
        }, MoreExecutors.directExecutor())
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = browser
                if (player != null && player.isPlaying) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    if (_positionMs.value != pos) {
                        _positionMs.value = pos
                    }
                    val playerDur = player.duration.takeIf { it > 0L }
                    if (playerDur != null && playerDur != _state.value.durationMs) {
                        _state.update { it.copy(durationMs = playerDur) }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun syncFromPlayer(rebuildQueue: Boolean = false) {
        val player = browser ?: return
        val existingQueue = _state.value.queue
        val queue = if (rebuildQueue || existingQueue.size != player.mediaItemCount) {
            (0 until player.mediaItemCount).map { idx ->
                val item = player.getMediaItemAt(idx)
                knownTracksByUri[item.mediaId] ?: item.toFallbackTrack()
            }
        } else {
            existingQueue
        }
        val currentIdx = player.currentMediaItemIndex
        val currentTrack = queue.getOrNull(currentIdx)
        val duration = player.duration.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L
        val repeat = when (player.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatOption.ALL
            Player.REPEAT_MODE_ONE -> RepeatOption.ONE
            else -> RepeatOption.OFF
        }
        val extras = player.sessionExtras
        val remainingSleepMs = extras.getLong(RoadTunesMediaService.EXTRA_SLEEP_REMAINING_MS, _state.value.sleepTimerRemainingMs)
        val endOfTrackSleep = extras.getBoolean(RoadTunesMediaService.EXTRA_SLEEP_END_OF_TRACK, _state.value.sleepTimerEndOfTrack)
        val eqState = parseEqualizerFromExtras(extras, _state.value.equalizerState)

        _positionMs.value = player.currentPosition.coerceAtLeast(0L)
        _state.update {
            it.copy(
                isConnected = true,
                currentTrack = currentTrack,
                queue = queue,
                currentIndex = currentIdx,
                isPlaying = player.isPlaying,
                durationMs = duration,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatOption = repeat,
                sleepTimerRemainingMs = remainingSleepMs,
                sleepTimerEndOfTrack = endOfTrackSleep,
                equalizerState = eqState
            )
        }
    }

    private fun parseEqualizerFromExtras(extras: Bundle, fallback: EqualizerState): EqualizerState {
        if (!extras.containsKey(RoadTunesMediaService.EXTRA_EQ_ENABLED)) return fallback
        val enabled = extras.getBoolean(RoadTunesMediaService.EXTRA_EQ_ENABLED, fallback.enabled)
        val presetId = extras.getString(RoadTunesMediaService.EXTRA_EQ_PRESET_ID, fallback.presetId)
        val bands = extras.getFloatArray(RoadTunesMediaService.EXTRA_EQ_BANDS)?.toList() ?: fallback.bandGainsDb
        val preamp = extras.getFloat(RoadTunesMediaService.EXTRA_EQ_PREAMP, fallback.preampDb)
        return EqualizerState(
            enabled = enabled,
            presetId = presetId,
            bandGainsDb = bands,
            preampDb = preamp
        ).normalized()
    }

    private fun MediaItem.toFallbackTrack(): Track {
        val meta = mediaMetadata
        return Track(
            uriString = mediaId,
            mediaStoreId = null,
            title = meta.title?.toString() ?: "Unknown Track",
            artist = meta.artist?.toString() ?: "Unknown Artist",
            album = meta.albumTitle?.toString() ?: "Unknown Album",
            albumId = null,
            genre = meta.genre?.toString() ?: "Unknown Genre",
            folderName = meta.extras?.getString(MediaItemMapper.EXTRA_FOLDER_NAME) ?: "Local",
            folderPath = "",
            durationMs = meta.extras?.getLong(MediaItemMapper.EXTRA_DURATION_MS) ?: 0L,
            trackNumber = meta.trackNumber ?: 0,
            mimeType = localConfiguration?.mimeType ?: "audio/*",
            formatLabel = meta.extras?.getString(MediaItemMapper.EXTRA_FORMAT_LABEL) ?: "AUDIO",
            dateAddedSec = 0L,
            sourceType = com.example.model.AudioSourceType.MEDIA_STORE,
            albumArtUriString = meta.artworkUri?.toString()
        )
    }

    /**
     * Immediately starts playback with lightweight URI-based [MediaItem]s (no blocking disk I/O
     * for embedded cover art across the queue) and ignores accidental duplicate double-taps
     * on the exact same song within 350ms so playback never restarts unexpectedly.
     */
    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        val excludedUris = repository.excludedTrackUris.value
        val eligibleTracks = if (excludedUris.isEmpty()) {
            tracks
        } else {
            tracks.filterNot { it.uriString in excludedUris }
        }
        if (eligibleTracks.isEmpty()) return
        val requestedTrackUri = tracks.getOrNull(startIndex)?.uriString
        val mappedIndex = requestedTrackUri?.let { uri ->
            eligibleTracks.indexOfFirst { it.uriString == uri }.takeIf { it >= 0 }
        } ?: startIndex.coerceIn(0, eligibleTracks.lastIndex)
        val safeIndex = mappedIndex.coerceIn(0, eligibleTracks.lastIndex)
        val targetTrack = eligibleTracks[safeIndex]

        val now = SystemClock.elapsedRealtime()
        if (!shuffle &&
            targetTrack.uriString == lastPlayTrackUri &&
            (now - lastPlayRequestElapsedMs) < DUPLICATE_TAP_DEBOUNCE_MS
        ) {
            return
        }
        lastPlayTrackUri = targetTrack.uriString
        lastPlayRequestElapsedMs = now

        // Optimistic immediate UI feedback so the selected row and mini-player respond on frame 1
        _positionMs.value = 0L
        _state.update {
            it.copy(
                currentTrack = targetTrack,
                queue = eligibleTracks,
                currentIndex = safeIndex,
                isPlaying = true,
                durationMs = targetTrack.durationMs,
                shuffleEnabled = shuffle
            )
        }

        val player = browser
        if (player == null) {
            pendingPlayRequest = PendingPlayRequest(eligibleTracks, safeIndex, shuffle)
            connect()
            return
        }
        executePlayTracks(player, eligibleTracks, safeIndex, shuffle)
    }

    private fun executePlayTracks(
        player: MediaBrowser,
        tracks: List<Track>,
        safeIndex: Int,
        shuffle: Boolean
    ) {
        val mediaItems = tracks.map { it.toMediaItem() }
        player.shuffleModeEnabled = shuffle
        player.setMediaItems(mediaItems, safeIndex, 0L)
        player.prepare()
        player.play()
    }

    fun shuffleAll(tracks: List<Track>) {
        val excludedUris = repository.excludedTrackUris.value
        val eligible = if (excludedUris.isEmpty()) tracks else tracks.filterNot { it.uriString in excludedUris }
        if (eligible.isEmpty()) return
        val randomStart = eligible.indices.random()
        playTracks(tracks = eligible, startIndex = randomStart, shuffle = true)
    }

    fun togglePlayPause() {
        val player = browser ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                player.prepare()
            }
            player.play()
        }
    }

    fun next() {
        val player = browser ?: return
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else if (player.mediaItemCount > 0) {
            player.seekTo(0, 0L)
        }
        player.play()
    }

    fun previous() {
        val player = browser ?: return
        if (player.currentPosition > 3000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            player.seekTo(0L)
        }
        player.play()
    }

    fun seekTo(positionMs: Long) {
        val player = browser ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        player.seekTo(clamped)
        _positionMs.value = clamped
    }

    fun jumpToQueueIndex(index: Int) {
        val player = browser ?: return
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, 0L)
            player.play()
        }
    }

    fun toggleShuffle() {
        val player = browser ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val player = browser ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun playNext(track: Track) {
        if (track.uriString in repository.excludedTrackUris.value) return
        val player = browser ?: return
        val item = track.toMediaItem()
        if (player.mediaItemCount == 0) {
            player.setMediaItem(item)
            player.prepare()
            player.play()
        } else {
            val insertIdx = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
            player.addMediaItem(insertIdx, item)
        }
        syncFromPlayer(rebuildQueue = true)
    }

    fun addToQueue(track: Track) {
        if (track.uriString in repository.excludedTrackUris.value) return
        val player = browser ?: return
        val item = track.toMediaItem()
        if (player.mediaItemCount == 0) {
            player.setMediaItem(item)
            player.prepare()
            player.play()
        } else {
            player.addMediaItem(item)
        }
        syncFromPlayer(rebuildQueue = true)
    }

    fun removeFromQueue(index: Int) {
        val player = browser ?: return
        if (index in 0 until player.mediaItemCount) {
            player.removeMediaItem(index)
            syncFromPlayer(rebuildQueue = true)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val player = browser ?: return
        val count = player.mediaItemCount
        if (fromIndex in 0 until count && toIndex in 0 until count && fromIndex != toIndex) {
            player.moveMediaItem(fromIndex, toIndex)
            syncFromPlayer(rebuildQueue = true)
        }
    }

    fun clearQueue() {
        val player = browser ?: return
        player.clearMediaItems()
        player.stop()
        syncFromPlayer(rebuildQueue = true)
    }

    fun pauseIfCurrentTrack(uriString: String) {
        val player = browser ?: return
        val currentId = player.currentMediaItem?.mediaId
        if (currentId == uriString && player.isPlaying) {
            player.pause()
        }
    }

    fun removeTrackByUri(uriString: String) {
        removeTracksByUris(setOf(uriString))
    }

    fun removeTracksByUris(uris: Set<String>) {
        if (uris.isEmpty()) return
        val player = browser
        if (player == null) {
            _state.update { current ->
                val remaining = current.queue.filterNot { it.uriString in uris }
                if (remaining.size == current.queue.size) return@update current
                val newCurrent = if (current.currentTrack?.uriString in uris) {
                    remaining.firstOrNull()
                } else {
                    current.currentTrack
                }
                val newIdx = newCurrent?.let { nc ->
                    remaining.indexOfFirst { it.uriString == nc.uriString }
                } ?: -1
                current.copy(
                    queue = remaining,
                    currentTrack = newCurrent,
                    currentIndex = newIdx,
                    isPlaying = if (remaining.isEmpty()) false else current.isPlaying
                )
            }
            return
        }
        var removedAny = false
        for (i in player.mediaItemCount - 1 downTo 0) {
            if (player.getMediaItemAt(i).mediaId in uris) {
                player.removeMediaItem(i)
                removedAny = true
            }
        }
        if (removedAny) {
            if (player.mediaItemCount == 0) {
                player.stop()
            }
            syncFromPlayer(rebuildQueue = true)
        }
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val player = browser ?: return
        val args = Bundle().apply {
            putInt(RoadTunesMediaService.ARG_SLEEP_MINUTES, minutes)
            putBoolean(RoadTunesMediaService.ARG_SLEEP_END_OF_TRACK, false)
        }
        player.sendCustomCommand(
            SessionCommand(RoadTunesMediaService.CMD_SET_SLEEP_TIMER, Bundle.EMPTY),
            args
        )
    }

    fun extendSleepTimerMinutes(extraMinutes: Int = 5) {
        val player = browser ?: return
        val args = Bundle().apply {
            putInt(RoadTunesMediaService.ARG_SLEEP_MINUTES, extraMinutes)
        }
        player.sendCustomCommand(
            SessionCommand(RoadTunesMediaService.CMD_EXTEND_SLEEP_TIMER, Bundle.EMPTY),
            args
        )
    }

    fun setSleepTimerEndOfTrack() {
        val player = browser ?: return
        val args = Bundle().apply {
            putBoolean(RoadTunesMediaService.ARG_SLEEP_END_OF_TRACK, true)
        }
        player.sendCustomCommand(
            SessionCommand(RoadTunesMediaService.CMD_SET_SLEEP_TIMER, Bundle.EMPTY),
            args
        )
    }

    fun cancelSleepTimer() {
        val player = browser ?: return
        player.sendCustomCommand(
            SessionCommand(RoadTunesMediaService.CMD_CANCEL_SLEEP_TIMER, Bundle.EMPTY),
            Bundle.EMPTY
        )
    }

    fun updateEqualizer(newState: EqualizerState) {
        val safe = newState.normalized()
        _state.update { it.copy(equalizerState = safe) }
        val player = browser
        if (player != null) {
            val args = Bundle().apply {
                putBoolean(RoadTunesMediaService.ARG_EQ_ENABLED, safe.enabled)
                putString(RoadTunesMediaService.ARG_EQ_PRESET_ID, safe.presetId)
                putFloatArray(RoadTunesMediaService.ARG_EQ_BANDS, safe.bandGainsDb.toFloatArray())
                putFloat(RoadTunesMediaService.ARG_EQ_PREAMP, safe.preampDb)
            }
            player.sendCustomCommand(
                SessionCommand(RoadTunesMediaService.CMD_SET_EQUALIZER, Bundle.EMPTY),
                args
            )
        } else {
            scope.launch(Dispatchers.IO) {
                repository.preferences.saveEqualizerState(safe)
            }
        }
    }

    fun refreshMetadataAfterTagEdit() {
        val player = browser ?: return
        player.sendCustomCommand(
            SessionCommand(RoadTunesMediaService.CMD_REFRESH_CURRENT_METADATA, Bundle.EMPTY),
            Bundle.EMPTY
        )
    }

    companion object {
        private const val DUPLICATE_TAP_DEBOUNCE_MS = 350L
    }
}
