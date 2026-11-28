package com.example.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.example.MainActivity
import com.example.R
import com.example.RoadTunesApplication
import com.example.data.repository.MusicRepository
import com.example.model.EqualizerPreset
import com.example.model.EqualizerState
import com.example.model.Track
import com.example.playback.MediaItemMapper.browsableFolderItem
import com.example.playback.MediaItemMapper.toMediaItem
import com.example.widget.RoadTunesWidgetProvider
import com.example.widget.WidgetPlaybackSnapshot
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class RoadTunesMediaService : MediaLibraryService() {

    companion object {
        const val ROOT_ID = "roadtunes_root"
        const val NODE_FAVORITES = "node_favorites"
        const val NODE_RECENT = "node_recent"
        const val NODE_MOST_PLAYED = "node_most_played"
        const val NODE_PLAYLISTS = "node_playlists"
        const val NODE_ALBUMS = "node_albums"
        const val NODE_ARTISTS = "node_artists"
        const val NODE_GENRES = "node_genres"
        const val NODE_FOLDERS = "node_folders"
        const val NODE_SONGS = "node_songs"

        const val PREFIX_PLAYLIST = "playlist:"
        const val PREFIX_ALBUM = "album:"
        const val PREFIX_ARTIST = "artist:"
        const val PREFIX_GENRE = "genre:"
        const val PREFIX_FOLDER = "folder:"

        const val CMD_SET_SLEEP_TIMER = "com.example.roadtunes.CMD_SET_SLEEP_TIMER"
        const val CMD_EXTEND_SLEEP_TIMER = "com.example.roadtunes.CMD_EXTEND_SLEEP_TIMER"
        const val CMD_CANCEL_SLEEP_TIMER = "com.example.roadtunes.CMD_CANCEL_SLEEP_TIMER"
        const val CMD_SET_EQUALIZER = "com.example.roadtunes.CMD_SET_EQUALIZER"
        const val CMD_REFRESH_CURRENT_METADATA = "com.example.roadtunes.CMD_REFRESH_CURRENT_METADATA"
        const val ARG_SLEEP_MINUTES = "sleep_minutes"
        const val ARG_SLEEP_END_OF_TRACK = "sleep_end_of_track"
        const val ARG_EQ_ENABLED = "eq_enabled"
        const val ARG_EQ_PRESET_ID = "eq_preset_id"
        const val ARG_EQ_BANDS = "eq_bands"
        const val ARG_EQ_PREAMP = "eq_preamp"

        const val EXTRA_SLEEP_REMAINING_MS = "extra_sleep_remaining_ms"
        const val EXTRA_SLEEP_END_OF_TRACK = "extra_sleep_end_of_track"
        const val EXTRA_EQ_ENABLED = "extra_eq_enabled"
        const val EXTRA_EQ_PRESET_ID = "extra_eq_preset_id"
        const val EXTRA_EQ_BANDS = "extra_eq_bands"
        const val EXTRA_EQ_PREAMP = "extra_eq_preamp"

        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.roadtunes.SERVICE_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.example.roadtunes.SERVICE_WIDGET_NEXT"
        const val ACTION_WIDGET_PREVIOUS = "com.example.roadtunes.SERVICE_WIDGET_PREVIOUS"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var player: ExoPlayer
    private var mediaLibrarySession: MediaLibrarySession? = null
    private val repository: MusicRepository by lazy {
        (application as RoadTunesApplication).musicRepository
    }

    private val equalizerProcessor = EqualizerAudioProcessor()
    private var equalizerState = EqualizerState()
    private var currentSpeechContentType = false

    private var positionSaveJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var persistStateJob: Job? = null
    private var widgetUpdateJob: Job? = null
    private val sleepTimerEngine = SleepTimerEngine()
    private var lastRecordedUri: String? = null
    private var lastRecordedAtMs: Long = 0L

    override fun onCreate() {
        super.onCreate()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(equalizerProcessor))
                    .build()
            }
        }

        player = ExoPlayer.Builder(this, renderersFactory)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        applyAudioAttributes(isSpeechProfile = false, force = true)
        player.addListener(playerListener)

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(sessionActivityIntent)
            .build()

        restoreSavedEqualizerSettings()
        restoreSavedQueueIfNeeded()
        startPeriodicPositionSaver()
    }

    private fun applyAudioAttributes(isSpeechProfile: Boolean, force: Boolean = false) {
        if (!::player.isInitialized) return
        if (!force && currentSpeechContentType == isSpeechProfile) return
        currentSpeechContentType = isSpeechProfile
        val contentType = if (isSpeechProfile) {
            C.AUDIO_CONTENT_TYPE_SPEECH
        } else {
            C.AUDIO_CONTENT_TYPE_MUSIC
        }
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(contentType)
            .setUsage(C.USAGE_MEDIA)
            .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_AUTO)
            .build()
        player.setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
    }

    private fun restoreSavedEqualizerSettings() {
        serviceScope.launch {
            val saved = repository.preferences.getSavedEqualizerState()
            applyEqualizerState(saved, persist = false)
        }
    }

    private fun applyEqualizerState(newState: EqualizerState, persist: Boolean) {
        val safe = newState.normalized()
        equalizerState = safe
        equalizerProcessor.updateSettings(safe)
        applyAudioAttributes(isSpeechProfile = safe.enabled && safe.activePreset.isSpeechProfile)
        publishSessionExtras()
        if (persist) {
            serviceScope.launch(Dispatchers.IO) {
                repository.preferences.saveEqualizerState(safe)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_WIDGET_PLAY_PAUSE -> handleWidgetPlayPause()
            ACTION_WIDGET_NEXT -> handleWidgetNext()
            ACTION_WIDGET_PREVIOUS -> handleWidgetPrevious()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun handleWidgetPlayPause() {
        if (!::player.isInitialized) return
        if (player.mediaItemCount == 0) {
            serviceScope.launch {
                val loaded = loadSavedOrLibraryQueue()
                if (loaded) {
                    player.play()
                    pushWidgetUpdate()
                }
            }
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.play()
        }
        pushWidgetUpdate()
    }

    private fun handleWidgetNext() {
        if (!::player.isInitialized) return
        if (player.mediaItemCount == 0) {
            serviceScope.launch {
                if (loadSavedOrLibraryQueue()) {
                    player.play()
                    pushWidgetUpdate()
                }
            }
            return
        }
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else {
            player.seekTo(0, 0L)
        }
        player.play()
        pushWidgetUpdate()
    }

    private fun handleWidgetPrevious() {
        if (!::player.isInitialized) return
        if (player.mediaItemCount == 0) return
        if (player.currentPosition > 3000L) {
            player.seekTo(0L)
        } else if (player.hasPreviousMediaItem()) {
            player.seekToPreviousMediaItem()
        } else {
            player.seekTo(0L)
        }
        player.play()
        pushWidgetUpdate()
    }

    private suspend fun loadSavedOrLibraryQueue(): Boolean {
        val saved = repository.preferences.getSavedPlaybackState()
        val library = repository.ensureLibraryLoaded()
        val byUri = library.associateBy { it.uriString }
        val tracks = saved.queueUris.mapNotNull { byUri[it] }.ifEmpty { library }
        if (tracks.isEmpty()) return false

        val mediaItems = tracks.map { it.toMediaItem() }
        val safeIndex = if (saved.queueUris.isNotEmpty()) {
            saved.currentIndex.coerceIn(0, mediaItems.lastIndex)
        } else 0
        val startPos = if (saved.queueUris.isNotEmpty()) saved.positionMs.coerceAtLeast(0L) else 0L
        player.shuffleModeEnabled = saved.shuffleEnabled
        player.repeatMode = saved.repeatMode
        player.setMediaItems(mediaItems, safeIndex, startPos)
        player.prepare()
        return true
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        persistCurrentPlaybackState()
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        persistCurrentPlaybackState()
        sleepTimerJob?.cancel()
        positionSaveJob?.cancel()
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }

    private fun restoreSavedQueueIfNeeded() {
        serviceScope.launch {
            if (player.mediaItemCount > 0) return@launch
            val saved = repository.preferences.getSavedPlaybackState()
            if (saved.queueUris.isEmpty()) return@launch

            val library = repository.ensureLibraryLoaded()
            val byUri = library.associateBy { it.uriString }
            val restoredTracks = saved.queueUris.mapNotNull { byUri[it] }
            if (restoredTracks.isEmpty()) return@launch

            val mediaItems = restoredTracks.map { it.toMediaItem() }
            val safeIndex = saved.currentIndex.coerceIn(0, mediaItems.lastIndex)
            player.shuffleModeEnabled = saved.shuffleEnabled
            player.repeatMode = saved.repeatMode
            player.setMediaItems(mediaItems, safeIndex, saved.positionMs.coerceAtLeast(0L))
            player.prepare()
            player.pause()
        }
    }

    private fun startPeriodicPositionSaver() {
        positionSaveJob?.cancel()
        positionSaveJob = serviceScope.launch {
            while (isActive) {
                delay(5000L)
                if (player.isPlaying && player.mediaItemCount > 0) {
                    repository.preferences.updatePosition(
                        positionMs = player.currentPosition,
                        currentIndex = player.currentMediaItemIndex
                    )
                }
            }
        }
    }

    private fun schedulePersistCurrentPlaybackState() {
        persistStateJob?.cancel()
        persistStateJob = serviceScope.launch {
            delay(350L)
            persistCurrentPlaybackState()
        }
    }

    private fun persistCurrentPlaybackState() {
        if (!::player.isInitialized) return
        val uris = (0 until player.mediaItemCount).map { idx ->
            player.getMediaItemAt(idx).mediaId
        }
        val currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
        val position = player.currentPosition.coerceAtLeast(0L)
        val shuffle = player.shuffleModeEnabled
        val repeat = player.repeatMode
        val currentMeta = player.currentMediaItem?.mediaMetadata
        val lastTitle = currentMeta?.title?.toString().orEmpty()
        val lastArtist = currentMeta?.artist?.toString().orEmpty()
        val lastAlbumArtUri = currentMeta?.artworkUri?.toString().orEmpty()

        CoroutineScope(Dispatchers.IO).launch {
            repository.preferences.savePlaybackState(
                queueUris = uris,
                currentIndex = currentIndex,
                positionMs = position,
                shuffleEnabled = shuffle,
                repeatMode = repeat,
                lastTitle = lastTitle,
                lastArtist = lastArtist,
                lastAlbumArtUri = lastAlbumArtUri
            )
        }
    }

    private fun pushWidgetUpdate(immediate: Boolean = false) {
        if (!::player.isInitialized) return
        val currentItem = player.currentMediaItem
        val meta = currentItem?.mediaMetadata
        val snapshot = if (currentItem != null && meta != null) {
            WidgetPlaybackSnapshot(
                title = meta.title?.toString().orEmpty().ifBlank { getString(R.string.widget_idle_title) },
                subtitle = listOfNotNull(
                    meta.artist?.toString()?.takeIf { it.isNotBlank() },
                    meta.albumTitle?.toString()?.takeIf { it.isNotBlank() }
                ).joinToString(" · ").ifBlank { getString(R.string.widget_idle_subtitle) },
                trackUri = currentItem.mediaId,
                albumArtUri = meta.artworkUri?.toString(),
                isPlaying = player.isPlaying
            )
        } else {
            WidgetPlaybackSnapshot(
                title = getString(R.string.widget_idle_title),
                subtitle = getString(R.string.widget_idle_subtitle),
                trackUri = null,
                albumArtUri = null,
                isPlaying = false
            )
        }
        widgetUpdateJob?.cancel()
        widgetUpdateJob = serviceScope.launch(Dispatchers.IO) {
            if (!immediate) {
                delay(120L)
            }
            RoadTunesWidgetProvider.updateAllWidgets(applicationContext, snapshot)
        }
    }

    private fun refreshQueueMetadataAfterTagEdit() {
        if (!::player.isInitialized || player.mediaItemCount == 0) {
            pushWidgetUpdate(immediate = true)
            return
        }
        val currentIdx = player.currentMediaItemIndex
        val queueIds = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
        serviceScope.launch(Dispatchers.IO) {
            val library = repository.ensureLibraryLoaded()
            val byUri = library.associateBy { it.uriString }
            val updatedItems = queueIds.mapIndexedNotNull { idx, id ->
                val track = byUri[id] ?: return@mapIndexedNotNull null
                val artBytes = if (idx == currentIdx) {
                    repository.extractEmbeddedArtBytes(track.uriString)
                } else null
                idx to track.toMediaItem(artBytes)
            }
            launch(Dispatchers.Main.immediate) {
                for ((idx, item) in updatedItems) {
                    if (idx < player.mediaItemCount && player.getMediaItemAt(idx).mediaId == item.mediaId) {
                        player.replaceMediaItem(idx, item)
                    }
                }
                schedulePersistCurrentPlaybackState()
                pushWidgetUpdate(immediate = true)
            }
        }
    }

    private fun recordCurrentTrackPlayIfNeeded() {
        val currentId = player.currentMediaItem?.mediaId ?: return
        val now = System.currentTimeMillis()
        if (currentId == lastRecordedUri && (now - lastRecordedAtMs) < 10_000L) return
        lastRecordedUri = currentId
        lastRecordedAtMs = now
        serviceScope.launch(Dispatchers.IO) {
            repository.recordPlay(currentId)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                if (!sleepTimerEngine.isActive() && player.volume < 1.0f) {
                    player.volume = 1.0f
                }
                recordCurrentTrackPlayIfNeeded()
            } else {
                schedulePersistCurrentPlaybackState()
            }
            pushWidgetUpdate()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (sleepTimerEngine.shouldPauseOnMediaTransition(reason)) {
                player.pause()
                clearSleepTimer()
            }
            if (player.isPlaying) {
                recordCurrentTrackPlayIfNeeded()
            }
            schedulePersistCurrentPlaybackState()
            pushWidgetUpdate()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && sleepTimerEngine.shouldPauseOnPlaybackEnded()) {
                player.playWhenReady = false
                clearSleepTimer()
                pushWidgetUpdate()
            }
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            schedulePersistCurrentPlaybackState()
            pushWidgetUpdate()
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            pushWidgetUpdate()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            val repeatMode = player.repeatMode
            serviceScope.launch(Dispatchers.IO) {
                repository.preferences.updateModes(shuffleModeEnabled, repeatMode)
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val shuffleMode = player.shuffleModeEnabled
            serviceScope.launch(Dispatchers.IO) {
                repository.preferences.updateModes(shuffleMode, repeatMode)
            }
        }
    }

    private fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        if (::player.isInitialized) {
            player.volume = 1.0f
        }
        sleepTimerEngine.startDuration(minutes)
        publishSessionExtras()
        startSleepCountdownLoop()
    }

    private fun extendSleepTimerMinutes(extraMinutes: Int) {
        sleepTimerJob?.cancel()
        if (::player.isInitialized) {
            player.volume = 1.0f
        }
        sleepTimerEngine.extendByMinutes(extraMinutes)
        publishSessionExtras()
        startSleepCountdownLoop()
    }

    private fun startSleepCountdownLoop() {
        sleepTimerJob?.cancel()
        sleepTimerJob = serviceScope.launch {
            while (isActive) {
                if (sleepTimerEngine.hasDurationExpired()) {
                    if (::player.isInitialized) {
                        player.pause()
                        player.volume = 1.0f
                    }
                    clearSleepTimer()
                    break
                }
                val remaining = sleepTimerEngine.remainingMs()
                if (::player.isInitialized && player.isPlaying) {
                    player.volume = sleepTimerEngine.computeFadeVolume()
                }
                publishSessionExtras()
                val tickDelay = if (remaining <= SleepTimerEngine.FADE_OUT_WINDOW_MS) 200L else 1000L
                delay(tickDelay)
            }
        }
    }

    private fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        if (::player.isInitialized) {
            player.volume = 1.0f
        }
        sleepTimerEngine.startEndOfTrack()
        publishSessionExtras()
    }

    private fun clearSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerEngine.cancel()
        if (::player.isInitialized) {
            player.volume = 1.0f
        }
        publishSessionExtras()
    }

    private fun buildSessionExtras(): Bundle {
        val safeEq = equalizerState.normalized()
        return Bundle().apply {
            putLong(EXTRA_SLEEP_REMAINING_MS, sleepTimerEngine.remainingMs())
            putBoolean(EXTRA_SLEEP_END_OF_TRACK, sleepTimerEngine.isEndOfTrack())
            putBoolean(EXTRA_EQ_ENABLED, safeEq.enabled)
            putString(EXTRA_EQ_PRESET_ID, safeEq.presetId)
            putFloatArray(EXTRA_EQ_BANDS, safeEq.bandGainsDb.toFloatArray())
            putFloat(EXTRA_EQ_PREAMP, safeEq.preampDb)
        }
    }

    private fun publishSessionExtras() {
        mediaLibrarySession?.setSessionExtras(buildSessionExtras())
    }

    private val libraryCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(SessionCommand(CMD_SET_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(CMD_EXTEND_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(CMD_CANCEL_SLEEP_TIMER, Bundle.EMPTY))
                .add(SessionCommand(CMD_SET_EQUALIZER, Bundle.EMPTY))
                .add(SessionCommand(CMD_REFRESH_CURRENT_METADATA, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setSessionExtras(buildSessionExtras())
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_SET_SLEEP_TIMER -> {
                    val endOfTrack = args.getBoolean(ARG_SLEEP_END_OF_TRACK, false)
                    if (endOfTrack) {
                        setSleepTimerEndOfTrack()
                    } else {
                        val minutes = args.getInt(ARG_SLEEP_MINUTES, 15)
                        setSleepTimerMinutes(minutes)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                CMD_EXTEND_SLEEP_TIMER -> {
                    val extraMinutes = args.getInt(ARG_SLEEP_MINUTES, 5)
                    extendSleepTimerMinutes(extraMinutes)
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                CMD_CANCEL_SLEEP_TIMER -> {
                    clearSleepTimer()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                CMD_SET_EQUALIZER -> {
                    val enabled = args.getBoolean(ARG_EQ_ENABLED, equalizerState.enabled)
                    val presetId = args.getString(ARG_EQ_PRESET_ID, EqualizerPreset.CUSTOM.id)
                    val bands = args.getFloatArray(ARG_EQ_BANDS)?.toList() ?: equalizerState.bandGainsDb
                    val preamp = args.getFloat(ARG_EQ_PREAMP, equalizerState.preampDb)
                    applyEqualizerState(
                        newState = EqualizerState(
                            enabled = enabled,
                            presetId = presetId,
                            bandGainsDb = bands,
                            preampDb = preamp
                        ),
                        persist = true
                    )
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                CMD_REFRESH_CURRENT_METADATA -> {
                    refreshQueueMetadataAfterTagEdit()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            // Fast path: items sent from PlaybackController already carry localConfiguration URIs
            if (mediaItems.all { it.localConfiguration != null }) {
                return Futures.immediateFuture(mediaItems)
            }
            val future = SettableFuture.create<MutableList<MediaItem>>()
            serviceScope.launch(Dispatchers.IO) {
                val library = repository.ensureLibraryLoaded()
                val byUri = library.associateBy { it.uriString }
                val resolved = mediaItems.map { item ->
                    if (item.localConfiguration != null) {
                        item
                    } else {
                        byUri[item.mediaId]?.toMediaItem() ?: item
                    }
                }.toMutableList()
                future.set(resolved)
            }
            return future
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            // Fast path: start playback immediately without per-track disk I/O
            if (mediaItems.all { it.localConfiguration != null }) {
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(
                        mediaItems,
                        startIndex,
                        startPositionMs
                    )
                )
            }
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch(Dispatchers.IO) {
                val library = repository.ensureLibraryLoaded()
                val byUri = library.associateBy { it.uriString }
                val resolved = mediaItems.map { item ->
                    if (item.localConfiguration != null) {
                        item
                    } else {
                        byUri[item.mediaId]?.toMediaItem() ?: item
                    }
                }
                future.set(
                    MediaSession.MediaItemsWithStartPosition(
                        resolved,
                        startIndex,
                        startPositionMs
                    )
                )
            }
            return future
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch(Dispatchers.IO) {
                val saved = repository.preferences.getSavedPlaybackState()
                val library = repository.ensureLibraryLoaded()
                val byUri = library.associateBy { it.uriString }
                val tracks = saved.queueUris.mapNotNull { byUri[it] }
                if (tracks.isEmpty()) {
                    val fallback = library.take(20)
                    if (fallback.isEmpty()) {
                        future.setException(IllegalStateException("No local tracks available"))
                    } else {
                        val items = fallback.map { it.toMediaItem() }
                        future.set(MediaSession.MediaItemsWithStartPosition(items, 0, 0L))
                    }
                } else {
                    val items = tracks.map { it.toMediaItem() }
                    val safeIdx = saved.currentIndex.coerceIn(0, items.lastIndex)
                    future.set(
                        MediaSession.MediaItemsWithStartPosition(
                            items,
                            safeIdx,
                            saved.positionMs.coerceAtLeast(0L)
                        )
                    )
                }
            }
            return future
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val root = browsableFolderItem(
                mediaId = ROOT_ID,
                title = "RoadTunes",
                mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            )
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val future = SettableFuture.create<LibraryResult<MediaItem>>()
            serviceScope.launch(Dispatchers.IO) {
                val library = repository.ensureLibraryLoaded()
                val track = library.firstOrNull { it.uriString == mediaId }
                if (track != null) {
                    val art = repository.extractEmbeddedArtBytes(track.uriString)
                    future.set(LibraryResult.ofItem(track.toMediaItem(art), null))
                } else {
                    future.set(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                }
            }
            return future
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch(Dispatchers.IO) {
                val items = buildChildrenForParent(parentId)
                val paged = paginate(items, page, pageSize)
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(paged), params))
            }
            return future
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            val future = SettableFuture.create<LibraryResult<Void>>()
            serviceScope.launch(Dispatchers.IO) {
                val count = searchLibrary(query).size
                session.notifySearchResultChanged(browser, query, count, params)
                future.set(LibraryResult.ofVoid(params))
            }
            return future
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch(Dispatchers.IO) {
                val results = searchLibrary(query).map { it.toMediaItem() }
                val paged = paginate(results, page, pageSize)
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(paged), params))
            }
            return future
        }
    }

    private suspend fun buildChildrenForParent(parentId: String): List<MediaItem> {
        val allTracks = repository.ensureLibraryLoaded()
        return when {
            parentId == ROOT_ID -> listOf(
                browsableFolderItem(NODE_SONGS, "All Songs", "${allTracks.size} tracks"),
                browsableFolderItem(NODE_FAVORITES, "Favorites", "Hearted songs"),
                browsableFolderItem(NODE_RECENT, "Recently Played", "Latest listening"),
                browsableFolderItem(NODE_MOST_PLAYED, "Most Played", "Top rotation"),
                browsableFolderItem(NODE_PLAYLISTS, "Playlists", mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
                browsableFolderItem(NODE_ALBUMS, "Albums", mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                browsableFolderItem(NODE_ARTISTS, "Artists", mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                browsableFolderItem(NODE_GENRES, "Genres", mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_GENRES),
                browsableFolderItem(NODE_FOLDERS, "Folders")
            )
            parentId == NODE_SONGS -> allTracks.map { it.toMediaItem() }
            parentId == NODE_FAVORITES -> repository.favoriteTracks.first().map { it.toMediaItem() }
            parentId == NODE_RECENT -> repository.recentlyPlayedTracks.first().map { it.toMediaItem() }
            parentId == NODE_MOST_PLAYED -> repository.mostPlayedTracks.first().map { it.toMediaItem() }
            parentId == NODE_PLAYLISTS -> repository.playlists.first().map { playlist ->
                browsableFolderItem(
                    mediaId = "$PREFIX_PLAYLIST${playlist.id}",
                    title = playlist.name,
                    subtitle = "${playlist.tracks.size} songs",
                    mediaType = MediaMetadata.MEDIA_TYPE_PLAYLIST
                )
            }
            parentId == NODE_ALBUMS -> allTracks.groupBy { it.album }.entries
                .sortedBy { it.key.lowercase() }
                .map { (albumName, tracks) ->
                    browsableFolderItem(
                        mediaId = "$PREFIX_ALBUM$albumName",
                        title = albumName,
                        subtitle = "${tracks.first().artist} · ${tracks.size} songs",
                        mediaType = MediaMetadata.MEDIA_TYPE_ALBUM,
                        artworkUriString = tracks.first().albumArtUriString
                    )
                }
            parentId == NODE_ARTISTS -> allTracks.groupBy { it.artist }.entries
                .sortedBy { it.key.lowercase() }
                .map { (artistName, tracks) ->
                    browsableFolderItem(
                        mediaId = "$PREFIX_ARTIST$artistName",
                        title = artistName,
                        subtitle = "${tracks.size} songs",
                        mediaType = MediaMetadata.MEDIA_TYPE_ARTIST
                    )
                }
            parentId == NODE_GENRES -> allTracks.groupBy { it.genre }.entries
                .sortedBy { it.key.lowercase() }
                .map { (genreName, tracks) ->
                    browsableFolderItem(
                        mediaId = "$PREFIX_GENRE$genreName",
                        title = genreName,
                        subtitle = "${tracks.size} songs",
                        mediaType = MediaMetadata.MEDIA_TYPE_GENRE
                    )
                }
            parentId == NODE_FOLDERS -> allTracks.groupBy { it.folderPath }.entries
                .sortedBy { it.value.first().folderName.lowercase() }
                .map { (folderPath, tracks) ->
                    browsableFolderItem(
                        mediaId = "$PREFIX_FOLDER$folderPath",
                        title = tracks.first().folderName,
                        subtitle = "${tracks.size} songs"
                    )
                }
            parentId.startsWith(PREFIX_PLAYLIST) -> {
                val id = parentId.removePrefix(PREFIX_PLAYLIST).toLongOrNull()
                val playlist = repository.playlists.first().firstOrNull { it.id == id }
                playlist?.tracks?.map { it.toMediaItem() }.orEmpty()
            }
            parentId.startsWith(PREFIX_ALBUM) -> {
                val album = parentId.removePrefix(PREFIX_ALBUM)
                allTracks.filter { it.album == album }
                    .sortedWith(compareBy<Track> { it.trackNumber }.thenBy { it.title.lowercase() })
                    .map { it.toMediaItem() }
            }
            parentId.startsWith(PREFIX_ARTIST) -> {
                val artist = parentId.removePrefix(PREFIX_ARTIST)
                allTracks.filter { it.artist == artist }.map { it.toMediaItem() }
            }
            parentId.startsWith(PREFIX_GENRE) -> {
                val genre = parentId.removePrefix(PREFIX_GENRE)
                allTracks.filter { it.genre == genre }.map { it.toMediaItem() }
            }
            parentId.startsWith(PREFIX_FOLDER) -> {
                val folderPath = parentId.removePrefix(PREFIX_FOLDER)
                allTracks.filter { it.folderPath == folderPath }.map { it.toMediaItem() }
            }
            else -> emptyList()
        }
    }

    private suspend fun searchLibrary(query: String): List<Track> {
        val q = query.trim().lowercase()
        val allTracks = repository.ensureLibraryLoaded()
        if (q.isBlank()) return allTracks.take(25)
        return allTracks.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q) ||
                it.genre.lowercase().contains(q) ||
                it.folderName.lowercase().contains(q)
        }
    }

    private fun paginate(items: List<MediaItem>, page: Int, pageSize: Int): List<MediaItem> {
        if (page < 0 || pageSize <= 0 || pageSize == Int.MAX_VALUE) return items
        val start = page * pageSize
        if (start >= items.size) return emptyList()
        val end = (start + pageSize).coerceAtMost(items.size)
        return items.subList(start, end)
    }
}
