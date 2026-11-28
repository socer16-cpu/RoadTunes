package com.example.ui

import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.id3.CoverArtCandidate
import com.example.data.id3.CoverArtFetcher
import com.example.data.id3.Id3ArtworkUpdater
import com.example.data.id3.Id3TagUpdate
import com.example.data.id3.Id3WriteOutcome
import com.example.data.local.SafSourceEntity
import com.example.data.lyrics.LyricsFetchResult
import com.example.data.lyrics.LyricsRepository
import com.example.data.repository.DeleteTrackOutcome
import com.example.data.repository.MusicRepository
import com.example.data.repository.PlaylistOperationResult
import com.example.model.AlbumGroup
import com.example.model.ArtistGroup
import com.example.model.AudioExclusionSettings
import com.example.model.ExclusionSummary
import com.example.model.FolderExclusionCandidate
import com.example.model.FolderGroup
import com.example.model.GenreGroup
import com.example.model.LibraryCategory
import com.example.model.LyricsUiState
import com.example.model.PlaylistUiModel
import com.example.model.SmartPlaylistType
import com.example.model.Track
import com.example.model.TrackStats
import com.example.playback.PlaybackController
import com.example.playback.PlaybackUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LibraryDrillDown {
    data class Album(val name: String) : LibraryDrillDown
    data class Artist(val name: String) : LibraryDrillDown
    data class Genre(val name: String) : LibraryDrillDown
    data class Folder(val folderPath: String, val folderName: String) : LibraryDrillDown
}

sealed interface PlaylistDetailTarget {
    data class Smart(val type: SmartPlaylistType) : PlaylistDetailTarget
    data class Custom(val playlistId: Long) : PlaylistDetailTarget
}

data class TrackCoverArtState(
    val isSearching: Boolean = false,
    val isEmbedding: Boolean = false,
    val candidates: List<CoverArtCandidate> = emptyList(),
    val statusMessage: String? = null,
    val isError: Boolean = false
)

data class BatchCoverArtState(
    val isScanningMissing: Boolean = false,
    val isRunning: Boolean = false,
    val totalMp3Count: Int = 0,
    val missingArtTracks: List<Track> = emptyList(),
    val processedCount: Int = 0,
    val totalToProcess: Int = 0,
    val currentTrackTitle: String = "",
    val summaryMessage: String? = null
)

sealed interface PendingWriteAction {
    data class SingleTrack(
        val track: Track,
        val update: Id3TagUpdate
    ) : PendingWriteAction

    data class BatchMissing(
        val tracks: List<Track>
    ) : PendingWriteAction
}

private data class PendingDeleteAction(
    val track: Track,
    val deletesAutomaticallyOnApproval: Boolean
)

sealed interface UndoAction {
    data class RestoreTrack(val uriString: String, val title: String) : UndoAction
    data class RestoreFolder(val normalizedPath: String, val folderName: String) : UndoAction
}

data class FeedbackMessage(
    val message: String,
    val actionLabel: String? = null,
    val undoAction: UndoAction? = null
)

class RoadTunesViewModel(
    private val repository: MusicRepository,
    val playbackController: PlaybackController,
    private val coverArtFetcher: CoverArtFetcher,
    private val id3ArtworkUpdater: Id3ArtworkUpdater,
    private val lyricsRepository: LyricsRepository
) : ViewModel() {

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state
    val playbackPositionMs: StateFlow<Long> = playbackController.positionMs

    val allTracks: StateFlow<List<Track>> = repository.tracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isScanning: StateFlow<Boolean> = repository.isScanning
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val hasAudioPermission: StateFlow<Boolean> = repository.hasAudioPermission
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val safSources: StateFlow<List<SafSourceEntity>> = repository.safSources
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackStatsMap: StateFlow<Map<String, TrackStats>> = repository.trackStatsMap
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val favoriteTracks: StateFlow<List<Track>> = repository.favoriteTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayedTracks: StateFlow<List<Track>> = repository.recentlyPlayedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mostPlayedTracks: StateFlow<List<Track>> = repository.mostPlayedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistUiModel>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exclusionSummary: StateFlow<ExclusionSummary> = repository.exclusionSummary
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ExclusionSummary())

    val discoverableFolderCandidates: StateFlow<List<FolderExclusionCandidate>> =
        repository.discoverableFolderCandidates
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow(LibraryCategory.SONGS)
    val selectedCategory: StateFlow<LibraryCategory> = _selectedCategory.asStateFlow()

    private val _drillDown = MutableStateFlow<LibraryDrillDown?>(null)
    val drillDown: StateFlow<LibraryDrillDown?> = _drillDown.asStateFlow()

    private val _selectedPlaylistTarget = MutableStateFlow<PlaylistDetailTarget?>(null)
    val selectedPlaylistTarget: StateFlow<PlaylistDetailTarget?> = _selectedPlaylistTarget.asStateFlow()

    private val _isDrivingMode = MutableStateFlow(false)
    val isDrivingMode: StateFlow<Boolean> = _isDrivingMode.asStateFlow()

    private val _trackCoverArtState = MutableStateFlow(TrackCoverArtState())
    val trackCoverArtState: StateFlow<TrackCoverArtState> = _trackCoverArtState.asStateFlow()

    private val _batchCoverArtState = MutableStateFlow(BatchCoverArtState())
    val batchCoverArtState: StateFlow<BatchCoverArtState> = _batchCoverArtState.asStateFlow()

    private val _pendingWritePermissionRequest = MutableStateFlow<IntentSender?>(null)
    val pendingWritePermissionRequest: StateFlow<IntentSender?> = _pendingWritePermissionRequest.asStateFlow()

    private val _pendingDeletePermissionRequest = MutableStateFlow<IntentSender?>(null)
    val pendingDeletePermissionRequest: StateFlow<IntentSender?> = _pendingDeletePermissionRequest.asStateFlow()

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _feedbackMessages = MutableSharedFlow<FeedbackMessage>(extraBufferCapacity = 8)
    val feedbackMessages: SharedFlow<FeedbackMessage> = _feedbackMessages.asSharedFlow()

    private fun emitMessage(message: String, actionLabel: String? = null, undoAction: UndoAction? = null) {
        _feedbackMessages.tryEmit(
            FeedbackMessage(
                message = message,
                actionLabel = actionLabel,
                undoAction = undoAction
            )
        )
    }

    private var lyricsLoadJob: Job? = null

    private var pendingWriteAction: PendingWriteAction? = null
    private var pendingDeleteAction: PendingDeleteAction? = null

    init {
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack }
                .distinctUntilChanged { old, new -> old?.uriString == new?.uriString }
                .collect { track ->
                    if (track == null) {
                        lyricsLoadJob?.cancel()
                        _lyricsState.value = LyricsUiState()
                    } else {
                        loadLyricsForTrack(track, allowOnline = true, localOnly = false, forceOnline = false)
                    }
                }
        }
    }

    val filteredTracks: StateFlow<List<Track>> = combine(allTracks, _searchQuery) { tracks, query ->
        val q = query.trim().lowercase()
        if (q.isBlank()) tracks
        else tracks.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q) ||
                it.genre.lowercase().contains(q) ||
                it.folderName.lowercase().contains(q)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val albums: StateFlow<List<AlbumGroup>> = combine(allTracks, _searchQuery) { tracks, query ->
        val q = query.trim().lowercase()
        tracks.groupBy { it.album }
            .map { (albumName, albumTracks) ->
                val sorted = albumTracks.sortedWith(
                    compareBy<Track> { it.trackNumber }.thenBy { it.title.lowercase() }
                )
                AlbumGroup(
                    name = albumName,
                    artist = sorted.first().artist,
                    albumId = sorted.first().albumId,
                    coverTrack = sorted.first(),
                    tracks = sorted
                )
            }
            .filter {
                q.isBlank() || it.name.lowercase().contains(q) || it.artist.lowercase().contains(q)
            }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<ArtistGroup>> = combine(allTracks, _searchQuery) { tracks, query ->
        val q = query.trim().lowercase()
        tracks.groupBy { it.artist }
            .map { (artistName, artistTracks) ->
                val sorted = artistTracks.sortedBy { it.title.lowercase() }
                ArtistGroup(
                    name = artistName,
                    tracks = sorted,
                    albumCount = sorted.map { it.album }.distinct().size,
                    coverTrack = sorted.first()
                )
            }
            .filter { q.isBlank() || it.name.lowercase().contains(q) }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val genres: StateFlow<List<GenreGroup>> = combine(allTracks, _searchQuery) { tracks, query ->
        val q = query.trim().lowercase()
        tracks.groupBy { it.genre }
            .map { (genreName, genreTracks) ->
                val sorted = genreTracks.sortedBy { it.title.lowercase() }
                GenreGroup(
                    name = genreName,
                    tracks = sorted,
                    coverTrack = sorted.first()
                )
            }
            .filter { q.isBlank() || it.name.lowercase().contains(q) }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderGroup>> = combine(allTracks, _searchQuery) { tracks, query ->
        val q = query.trim().lowercase()
        tracks.groupBy { it.folderPath }
            .map { (path, folderTracks) ->
                val sorted = folderTracks.sortedBy { it.title.lowercase() }
                FolderGroup(
                    folderName = sorted.first().folderName,
                    folderPath = path,
                    tracks = sorted,
                    coverTrack = sorted.first()
                )
            }
            .filter {
                q.isBlank() ||
                    it.folderName.lowercase().contains(q) ||
                    it.folderPath.lowercase().contains(q)
            }
            .sortedBy { it.folderName.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun isMp3Track(track: Track): Boolean = id3ArtworkUpdater.isMp3Track(track)

    fun resetTrackCoverArtState() {
        _trackCoverArtState.value = TrackCoverArtState()
    }

    fun searchCoverArtCandidates(track: Track, title: String, artist: String, album: String) {
        viewModelScope.launch {
            _trackCoverArtState.update {
                it.copy(isSearching = true, statusMessage = null, isError = false)
            }
            val siblings = allTracks.value.filter {
                it.uriString != track.uriString &&
                    (it.album.equals(album, ignoreCase = true) ||
                        it.folderPath == track.folderPath)
            }.take(8)

            val results = coverArtFetcher.searchCandidates(
                title = title,
                artist = artist,
                album = album,
                siblingTracks = siblings,
                extractLocalArt = { repository.extractEmbeddedArtBytes(it) }
            )
            _trackCoverArtState.update {
                it.copy(
                    isSearching = false,
                    candidates = results,
                    statusMessage = if (results.isEmpty()) {
                        "No cover art found. Check your connection, refine the album/artist name, or tap Pick Photo."
                    } else null,
                    isError = results.isEmpty()
                )
            }
        }
    }

    fun autoFetchAndEmbedCoverArt(track: Track, title: String, artist: String, album: String) {
        viewModelScope.launch {
            _trackCoverArtState.update {
                it.copy(isEmbedding = true, statusMessage = null, isError = false)
            }
            val siblings = allTracks.value.filter {
                it.uriString != track.uriString &&
                    (it.album.equals(album, ignoreCase = true) ||
                        it.folderPath == track.folderPath)
            }.take(8)

            val candidates = _trackCoverArtState.value.candidates.ifEmpty {
                coverArtFetcher.searchCandidates(
                    title = title,
                    artist = artist,
                    album = album,
                    siblingTracks = siblings,
                    extractLocalArt = { repository.extractEmbeddedArtBytes(it) }
                )
            }
            _trackCoverArtState.update { it.copy(candidates = candidates) }

            val best = candidates.firstOrNull()
            if (best == null) {
                _trackCoverArtState.update {
                    it.copy(
                        isEmbedding = false,
                        statusMessage = "No matching album art found automatically. Try refining the album/artist or tap Pick Photo.",
                        isError = true
                    )
                }
                return@launch
            }

            val jpegBytes = coverArtFetcher.downloadAndNormalizeJpeg(best)
            if (jpegBytes == null) {
                _trackCoverArtState.update {
                    it.copy(
                        isEmbedding = false,
                        statusMessage = "Could not download cover art image. Check your internet connection or pick a local photo.",
                        isError = true
                    )
                }
                return@launch
            }

            applyId3UpdateToTrack(
                track = track,
                update = Id3TagUpdate(
                    artworkJpegBytes = jpegBytes,
                    title = title.takeIf { it.isNotBlank() },
                    artist = artist.takeIf { it.isNotBlank() },
                    album = album.takeIf { it.isNotBlank() }
                ),
                hasPreApprovedWrite = false
            )
        }
    }

    fun embedCandidateToTrack(
        track: Track,
        candidate: CoverArtCandidate,
        title: String,
        artist: String,
        album: String
    ) {
        viewModelScope.launch {
            _trackCoverArtState.update {
                it.copy(isEmbedding = true, statusMessage = null, isError = false)
            }
            val jpegBytes = coverArtFetcher.downloadAndNormalizeJpeg(candidate)
            if (jpegBytes == null) {
                _trackCoverArtState.update {
                    it.copy(
                        isEmbedding = false,
                        statusMessage = "Failed to load selected artwork image.",
                        isError = true
                    )
                }
                return@launch
            }
            applyId3UpdateToTrack(
                track = track,
                update = Id3TagUpdate(
                    artworkJpegBytes = jpegBytes,
                    title = title.takeIf { it.isNotBlank() },
                    artist = artist.takeIf { it.isNotBlank() },
                    album = album.takeIf { it.isNotBlank() }
                ),
                hasPreApprovedWrite = false
            )
        }
    }

    fun embedPickedImageToTrack(
        track: Track,
        imageUri: Uri,
        title: String,
        artist: String,
        album: String
    ) {
        viewModelScope.launch {
            _trackCoverArtState.update {
                it.copy(isEmbedding = true, statusMessage = null, isError = false)
            }
            val jpegBytes = coverArtFetcher.loadAndNormalizeUriJpeg(imageUri)
            if (jpegBytes == null) {
                _trackCoverArtState.update {
                    it.copy(
                        isEmbedding = false,
                        statusMessage = "Unable to decode selected image.",
                        isError = true
                    )
                }
                return@launch
            }
            applyId3UpdateToTrack(
                track = track,
                update = Id3TagUpdate(
                    artworkJpegBytes = jpegBytes,
                    title = title.takeIf { it.isNotBlank() },
                    artist = artist.takeIf { it.isNotBlank() },
                    album = album.takeIf { it.isNotBlank() }
                ),
                hasPreApprovedWrite = false
            )
        }
    }

    private suspend fun applyId3UpdateToTrack(
        track: Track,
        update: Id3TagUpdate,
        hasPreApprovedWrite: Boolean
    ) {
        when (val outcome = id3ArtworkUpdater.writeTagsToTrack(track, update, hasPreApprovedWrite)) {
            is Id3WriteOutcome.Success -> {
                repository.notifyArtworkUpdated(outcome.updatedUris)
                playbackController.refreshMetadataAfterTagEdit()
                _trackCoverArtState.update {
                    it.copy(
                        isEmbedding = false,
                        statusMessage = "ID3v2.3 cover art embedded directly into MP3 file!",
                        isError = false
                    )
                }
            }
            is Id3WriteOutcome.NeedsPermission -> {
                pendingWriteAction = PendingWriteAction.SingleTrack(track, update)
                _pendingWritePermissionRequest.value = outcome.intentSender
            }
            is Id3WriteOutcome.Failure -> {
                _trackCoverArtState.update {
                    it.copy(
                        isEmbedding = false,
                        statusMessage = outcome.reason,
                        isError = true
                    )
                }
            }
        }
    }

    fun scanMissingMp3CoverArt(preserveSummary: Boolean = false) {
        viewModelScope.launch {
            _batchCoverArtState.update {
                it.copy(
                    isScanningMissing = true,
                    summaryMessage = if (preserveSummary) it.summaryMessage else null
                )
            }
            val mp3s = allTracks.value.filter { id3ArtworkUpdater.isMp3Track(it) }
            val missing = mutableListOf<Track>()
            for (track in mp3s) {
                if (!id3ArtworkUpdater.trackHasEmbeddedArt(track.uriString)) {
                    missing.add(track)
                }
            }
            _batchCoverArtState.update { current ->
                current.copy(
                    isScanningMissing = false,
                    totalMp3Count = mp3s.size,
                    missingArtTracks = missing,
                    summaryMessage = if (preserveSummary && current.summaryMessage != null) {
                        current.summaryMessage
                    } else if (mp3s.isEmpty()) {
                        "No MP3 files found in your library yet."
                    } else if (missing.isEmpty()) {
                        "All ${mp3s.size} MP3 files already have embedded ID3 cover art!"
                    } else null
                )
            }
        }
    }

    fun startBatchAutoTagMissing() {
        val targets = _batchCoverArtState.value.missingArtTracks
        if (targets.isEmpty()) return

        val permissionSender = id3ArtworkUpdater.createBatchWritePermissionIntent(targets)
        if (permissionSender != null) {
            pendingWriteAction = PendingWriteAction.BatchMissing(targets)
            _pendingWritePermissionRequest.value = permissionSender
        } else {
            executeBatchAutoTag(targets, hasPreApprovedWrite = true)
        }
    }

    private fun executeBatchAutoTag(tracks: List<Track>, hasPreApprovedWrite: Boolean) {
        viewModelScope.launch {
            _batchCoverArtState.update {
                it.copy(
                    isRunning = true,
                    processedCount = 0,
                    totalToProcess = tracks.size,
                    summaryMessage = null
                )
            }
            var updatedCount = 0
            val updatedUris = mutableListOf<String>()
            val albumArtCache = HashMap<String, ByteArray?>()
            val librarySnapshot = allTracks.value

            for ((index, track) in tracks.withIndex()) {
                _batchCoverArtState.update {
                    it.copy(
                        processedCount = index,
                        currentTrackTitle = track.title
                    )
                }
                val albumKey = "${track.artist.lowercase()}|${track.album.lowercase()}"
                val jpegBytes: ByteArray? = if (albumArtCache.containsKey(albumKey)) {
                    albumArtCache[albumKey]
                } else {
                    val siblings = librarySnapshot.filter {
                        it.uriString != track.uriString &&
                            (it.album.equals(track.album, ignoreCase = true) ||
                                it.folderPath == track.folderPath)
                    }.take(6)
                    val candidates = coverArtFetcher.searchCandidates(
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        siblingTracks = siblings,
                        extractLocalArt = { repository.extractEmbeddedArtBytes(it) }
                    )
                    val best = candidates.firstOrNull()
                    val downloaded = best?.let { coverArtFetcher.downloadAndNormalizeJpeg(it) }
                    if (!track.album.equals("Unknown Album", ignoreCase = true)) {
                        albumArtCache[albumKey] = downloaded
                    }
                    downloaded
                }

                if (jpegBytes != null) {
                    val outcome = id3ArtworkUpdater.writeTagsToTrack(
                        track = track,
                        update = Id3TagUpdate(
                            artworkJpegBytes = jpegBytes,
                            title = track.title,
                            artist = track.artist,
                            album = track.album
                        ),
                        hasPreApprovedWrite = hasPreApprovedWrite
                    )
                    if (outcome is Id3WriteOutcome.Success) {
                        updatedCount++
                        updatedUris.addAll(outcome.updatedUris)
                    }
                }
            }

            if (updatedUris.isNotEmpty()) {
                repository.notifyArtworkUpdated(updatedUris)
                playbackController.refreshMetadataAfterTagEdit()
            }

            _batchCoverArtState.update {
                it.copy(
                    isRunning = false,
                    processedCount = tracks.size,
                    currentTrackTitle = "",
                    summaryMessage = "Updated ID3 cover art on $updatedCount of ${tracks.size} MP3 tracks."
                )
            }
            scanMissingMp3CoverArt(preserveSummary = true)
        }
    }

    fun onWritePermissionResult(granted: Boolean) {
        _pendingWritePermissionRequest.value = null
        val action = pendingWriteAction
        pendingWriteAction = null

        if (!granted || action == null) {
            _trackCoverArtState.update {
                it.copy(
                    isEmbedding = false,
                    statusMessage = "Write permission was cancelled. Original MP3 files were not modified.",
                    isError = true
                )
            }
            _batchCoverArtState.update {
                it.copy(
                    isRunning = false,
                    summaryMessage = "Write permission was cancelled."
                )
            }
            return
        }

        when (action) {
            is PendingWriteAction.SingleTrack -> {
                viewModelScope.launch {
                    applyId3UpdateToTrack(action.track, action.update, hasPreApprovedWrite = true)
                }
            }
            is PendingWriteAction.BatchMissing -> {
                executeBatchAutoTag(action.tracks, hasPreApprovedWrite = true)
            }
        }
    }

    fun deleteTrack(track: Track) {
        viewModelScope.launch {
            playbackController.pauseIfCurrentTrack(track.uriString)
            executeDeleteTrack(track, hasPreApprovedDelete = false)
        }
    }

    private suspend fun executeDeleteTrack(track: Track, hasPreApprovedDelete: Boolean) {
        when (val outcome = repository.deleteTrackFromDevice(track, hasPreApprovedDelete)) {
            is DeleteTrackOutcome.Deleted -> {
                onTrackDeletedCleanup(outcome.track)
                emitMessage("Deleted \"${outcome.track.title}\"")
            }
            is DeleteTrackOutcome.NeedsSystemConfirmation -> {
                pendingDeleteAction = PendingDeleteAction(
                    track = outcome.track,
                    deletesAutomaticallyOnApproval = outcome.deletesAutomaticallyOnApproval
                )
                _pendingDeletePermissionRequest.value = outcome.intentSender
            }
            is DeleteTrackOutcome.Failure -> {
                emitMessage(outcome.message)
            }
        }
    }

    fun onDeletePermissionResult(granted: Boolean) {
        _pendingDeletePermissionRequest.value = null
        val action = pendingDeleteAction
        pendingDeleteAction = null

        if (action == null) return
        if (!granted) {
            emitMessage("Deletion cancelled. \"${action.track.title}\" was kept.")
            return
        }

        viewModelScope.launch {
            if (action.deletesAutomaticallyOnApproval) {
                repository.finalizeDeletedTrack(action.track)
                onTrackDeletedCleanup(action.track)
                emitMessage("Deleted \"${action.track.title}\"")
            } else {
                executeDeleteTrack(action.track, hasPreApprovedDelete = true)
            }
        }
    }

    private suspend fun onTrackDeletedCleanup(track: Track) {
        playbackController.removeTrackByUri(track.uriString)
        lyricsRepository.clearCachedLyrics(track.uriString)
    }

    fun excludeTrack(track: Track) {
        viewModelScope.launch {
            repository.excludeTrack(track)
            playbackController.removeTrackByUri(track.uriString)
            emitMessage(
                message = "Excluded \"${track.title}\" from library",
                actionLabel = "Undo",
                undoAction = UndoAction.RestoreTrack(track.uriString, track.title)
            )
        }
    }

    fun restoreExcludedTrack(uriString: String, title: String? = null) {
        viewModelScope.launch {
            repository.restoreExcludedTrack(uriString)
            val label = title?.takeIf { it.isNotBlank() } ?: "song"
            emitMessage("Restored \"$label\" to library")
        }
    }

    fun countAffectedTracksInFolder(folderPath: String): Int =
        repository.countAffectedTracksInFolder(folderPath)

    fun excludeFolder(folderPath: String, folderName: String) {
        viewModelScope.launch {
            val (normalized, affectedCount) = repository.excludeFolder(folderPath, folderName)
            if (normalized.isEmpty()) return@launch
            val currentDrill = _drillDown.value
            if (currentDrill is LibraryDrillDown.Folder &&
                com.example.data.repository.AudioExclusionEngine.folderMatchesOrIsSubfolder(
                    trackFolderPath = currentDrill.folderPath,
                    excludedNormalizedPath = normalized
                )
            ) {
                _drillDown.value = null
            }
            val displayLabel = folderName.ifBlank { folderPath }
            val countSuffix = if (affectedCount == 1) "1 file" else "$affectedCount files"
            emitMessage(
                message = "Excluded folder \"$displayLabel\" ($countSuffix)",
                actionLabel = "Undo",
                undoAction = UndoAction.RestoreFolder(normalized, displayLabel)
            )
        }
    }

    fun restoreExcludedFolder(normalizedPath: String, folderName: String? = null) {
        viewModelScope.launch {
            repository.restoreExcludedFolder(normalizedPath)
            val label = folderName?.takeIf { it.isNotBlank() } ?: normalizedPath
            emitMessage("Restored folder \"$label\"")
        }
    }

    fun restoreAllExclusions(alsoDisableAutoFilters: Boolean = false) {
        viewModelScope.launch {
            repository.restoreAllExclusions(alsoDisableAutoFilters)
            val msg = if (alsoDisableAutoFilters) {
                "Restored all exclusions and turned off automatic filters"
            } else {
                "Restored all excluded files and folders"
            }
            emitMessage(msg)
        }
    }

    fun updateExclusionSettings(settings: AudioExclusionSettings) {
        viewModelScope.launch {
            repository.updateExclusionSettings(settings)
        }
    }

    fun performUndo(action: UndoAction) {
        when (action) {
            is UndoAction.RestoreTrack -> restoreExcludedTrack(action.uriString, action.title)
            is UndoAction.RestoreFolder -> restoreExcludedFolder(action.normalizedPath, action.folderName)
        }
    }

    fun onPermissionResult() {
        repository.updatePermissionState()
        refreshLibrary()
    }

    fun onAppResumed() {
        repository.updatePermissionState()
        if (allTracks.value.isEmpty() && !isScanning.value && hasAudioPermission.value) {
            refreshLibrary()
        }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            repository.refreshLibrary()
        }
    }

    fun addSafFolder(uri: Uri) {
        viewModelScope.launch {
            repository.addSafFolder(uri)
        }
    }

    fun addSafFiles(uris: List<Uri>) {
        viewModelScope.launch {
            repository.addSafFiles(uris)
        }
    }

    fun removeSafSource(uriString: String) {
        viewModelScope.launch {
            repository.removeSafSource(uriString)
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onCategorySelected(category: LibraryCategory) {
        _selectedCategory.value = category
        _drillDown.value = null
    }

    fun openDrillDown(target: LibraryDrillDown) {
        _drillDown.value = target
    }

    fun closeDrillDown() {
        _drillDown.value = null
    }

    fun openPlaylistDetail(target: PlaylistDetailTarget) {
        _selectedPlaylistTarget.value = target
    }

    fun closePlaylistDetail() {
        _selectedPlaylistTarget.value = null
    }

    fun setDrivingMode(enabled: Boolean) {
        _isDrivingMode.value = enabled
    }

    fun toggleFavorite(trackUri: String) {
        viewModelScope.launch {
            repository.toggleFavorite(trackUri)
        }
    }

    fun createPlaylist(
        name: String,
        description: String = "",
        initialTrackUris: List<String> = emptyList(),
        openAfterCreate: Boolean = false
    ) {
        viewModelScope.launch {
            when (
                val result = repository.createPlaylist(
                    name = name,
                    description = description,
                    initialTrackUris = initialTrackUris
                )
            ) {
                is PlaylistOperationResult.Success -> {
                    emitMessage(result.message)
                    if (openAfterCreate) {
                        _selectedPlaylistTarget.value = PlaylistDetailTarget.Custom(result.playlistId)
                    }
                }
                is PlaylistOperationResult.Error -> {
                    emitMessage(result.message)
                }
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String, description: String? = null) {
        viewModelScope.launch {
            when (val result = repository.renamePlaylist(playlistId, newName, description)) {
                is PlaylistOperationResult.Success -> emitMessage(result.message)
                is PlaylistOperationResult.Error -> emitMessage(result.message)
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            if ((_selectedPlaylistTarget.value as? PlaylistDetailTarget.Custom)?.playlistId == playlistId) {
                _selectedPlaylistTarget.value = null
            }
            when (val result = repository.deletePlaylist(playlistId)) {
                is PlaylistOperationResult.Success -> emitMessage(result.message)
                is PlaylistOperationResult.Error -> emitMessage(result.message)
            }
        }
    }

    fun addTracksToPlaylist(playlistId: Long, trackUris: List<String>) {
        viewModelScope.launch {
            when (val result = repository.addTracksToPlaylist(playlistId, trackUris)) {
                is PlaylistOperationResult.Success -> emitMessage(result.message)
                is PlaylistOperationResult.Error -> emitMessage(result.message)
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackUri: String) {
        viewModelScope.launch {
            when (val result = repository.removeTrackFromPlaylist(playlistId, trackUri)) {
                is PlaylistOperationResult.Success -> emitMessage(result.message)
                is PlaylistOperationResult.Error -> emitMessage(result.message)
            }
        }
    }

    fun movePlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repository.movePlaylistTrack(playlistId, fromIndex, toIndex)
        }
    }

    fun loadLyricsForTrack(
        track: Track,
        allowOnline: Boolean = true,
        localOnly: Boolean = false,
        forceOnline: Boolean = false
    ) {
        lyricsLoadJob?.cancel()
        lyricsLoadJob = viewModelScope.launch {
            _lyricsState.update { current ->
                val sameTrack = current.trackUri == track.uriString
                LyricsUiState(
                    trackUri = track.uriString,
                    isLoading = true,
                    lyrics = if (sameTrack) current.lyrics else null,
                    statusMessage = null,
                    isError = false,
                    syncOffsetMs = if (sameTrack) current.syncOffsetMs else 0L
                )
            }
            when (
                val result = lyricsRepository.loadLyrics(
                    track = track,
                    allowOnline = allowOnline,
                    localOnly = localOnly,
                    forceOnline = forceOnline
                )
            ) {
                is LyricsFetchResult.Found -> {
                    _lyricsState.update { current ->
                        if (current.trackUri != track.uriString) current
                        else current.copy(
                            isLoading = false,
                            lyrics = result.lyrics,
                            statusMessage = null,
                            isError = false
                        )
                    }
                }
                is LyricsFetchResult.NotFound -> {
                    _lyricsState.update { current ->
                        if (current.trackUri != track.uriString) current
                        else current.copy(
                            isLoading = false,
                            lyrics = if (forceOnline || localOnly) null else current.lyrics,
                            statusMessage = result.message,
                            isError = result.isError
                        )
                    }
                }
            }
        }
    }

    fun rescanLocalLyrics(track: Track) {
        loadLyricsForTrack(track, allowOnline = false, localOnly = true, forceOnline = false)
    }

    fun fetchOnlineLyrics(track: Track) {
        loadLyricsForTrack(track, allowOnline = true, localOnly = false, forceOnline = true)
    }

    fun importLrcFileForTrack(track: Track, lrcUri: Uri) {
        lyricsLoadJob?.cancel()
        lyricsLoadJob = viewModelScope.launch {
            _lyricsState.update {
                it.copy(
                    trackUri = track.uriString,
                    isLoading = true,
                    statusMessage = null,
                    isError = false
                )
            }
            when (val result = lyricsRepository.importLrcFile(track, lrcUri)) {
                is LyricsFetchResult.Found -> {
                    _lyricsState.update {
                        it.copy(
                            trackUri = track.uriString,
                            isLoading = false,
                            lyrics = result.lyrics,
                            statusMessage = null,
                            isError = false,
                            syncOffsetMs = 0L
                        )
                    }
                }
                is LyricsFetchResult.NotFound -> {
                    _lyricsState.update {
                        it.copy(
                            trackUri = track.uriString,
                            isLoading = false,
                            statusMessage = result.message,
                            isError = result.isError
                        )
                    }
                }
            }
        }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        _lyricsState.update { current ->
            val next = (current.syncOffsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
            current.copy(syncOffsetMs = next)
        }
    }

    fun resetLyricsOffset() {
        _lyricsState.update { it.copy(syncOffsetMs = 0L) }
    }

    fun clearLyricsForTrack(track: Track) {
        viewModelScope.launch {
            lyricsRepository.clearCachedLyrics(track.uriString)
            _lyricsState.update { current ->
                if (current.trackUri == track.uriString) {
                    LyricsUiState(
                        trackUri = track.uriString,
                        isLoading = false,
                        lyrics = null,
                        statusMessage = "Cleared saved lyrics. Scan local .lrc files, import a file, or fetch online."
                    )
                } else {
                    current
                }
            }
        }
    }

    class Factory(
        private val repository: MusicRepository,
        private val playbackController: PlaybackController,
        private val coverArtFetcher: CoverArtFetcher,
        private val id3ArtworkUpdater: Id3ArtworkUpdater,
        private val lyricsRepository: LyricsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RoadTunesViewModel(
                repository = repository,
                playbackController = playbackController,
                coverArtFetcher = coverArtFetcher,
                id3ArtworkUpdater = id3ArtworkUpdater,
                lyricsRepository = lyricsRepository
            ) as T
        }
    }
}
