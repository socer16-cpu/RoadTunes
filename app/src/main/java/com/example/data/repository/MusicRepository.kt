package com.example.data.repository

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.ExcludedFolderEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.PlaybackPreferences
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.PlaylistEntity
import com.example.data.local.RoadTunesDatabase
import com.example.data.local.SafSourceEntity
import com.example.data.local.TrackStatsEntity
import com.example.data.scanner.LocalMusicScanner
import com.example.model.AudioExclusionSettings
import com.example.model.AudioSourceType
import com.example.model.ExclusionSummary
import com.example.model.FolderExclusionCandidate
import com.example.model.PlaylistUiModel
import com.example.model.Track
import com.example.model.TrackStats
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

sealed interface PlaylistOperationResult {
    data class Success(
        val playlistId: Long,
        val message: String,
        val addedCount: Int = 0
    ) : PlaylistOperationResult

    data class Error(
        val message: String
    ) : PlaylistOperationResult
}

sealed interface DeleteTrackOutcome {
    data class Deleted(val track: Track) : DeleteTrackOutcome

    data class NeedsSystemConfirmation(
        val track: Track,
        val intentSender: IntentSender,
        val deletesAutomaticallyOnApproval: Boolean
    ) : DeleteTrackOutcome

    data class Failure(val message: String) : DeleteTrackOutcome
}

class MusicRepository(
    private val context: Context,
    private val scanner: LocalMusicScanner,
    private val database: RoadTunesDatabase,
    val preferences: PlaybackPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val trackStatsDao = database.trackStatsDao()
    private val playlistDao = database.playlistDao()
    private val safDao = database.safDao()
    private val exclusionDao = database.exclusionDao()

    private val _allScannedTracks = MutableStateFlow<List<Track>>(emptyList())

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _excludedTrackUris = MutableStateFlow<Set<String>>(emptySet())
    val excludedTrackUris: StateFlow<Set<String>> = _excludedTrackUris.asStateFlow()

    private val _exclusionSummary = MutableStateFlow(ExclusionSummary())
    val exclusionSummary: StateFlow<ExclusionSummary> = _exclusionSummary.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _hasAudioPermission = MutableStateFlow(scanner.hasMediaStoreAudioPermission())
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    val safSources: Flow<List<SafSourceEntity>> = safDao.observeSafSources()

    val discoverableFolderCandidates: Flow<List<FolderExclusionCandidate>> = combine(
        _allScannedTracks,
        exclusionDao.observeExcludedFolders()
    ) { scanned, excludedFolders ->
        val excludedNormSet = excludedFolders.map { it.normalizedPath }.toHashSet()
        scanned
            .groupBy { AudioExclusionEngine.normalizeFolderPath(it.folderPath) }
            .filterKeys { it.isNotEmpty() && it !in excludedNormSet }
            .map { (normPath, folderTracks) ->
                val representative = folderTracks.first()
                FolderExclusionCandidate(
                    folderName = representative.folderName,
                    folderPath = representative.folderPath,
                    normalizedPath = normPath,
                    affectedFileCount = AudioExclusionEngine.countAffectedTracksInFolder(scanned, representative.folderPath)
                )
            }
            .sortedBy { it.folderName.lowercase() }
    }

    val trackStatsMap: Flow<Map<String, TrackStats>> = trackStatsDao.observeAllStats().map { list ->
        list.associate { entity ->
            entity.uriString to TrackStats(
                uriString = entity.uriString,
                isFavorite = entity.isFavorite,
                playCount = entity.playCount,
                lastPlayedAt = entity.lastPlayedAt
            )
        }
    }

    val favoriteTracks: Flow<List<Track>> = combine(tracks, trackStatsDao.observeFavorites()) { all, favs ->
        val byUri = all.associateBy { it.uriString }
        favs.mapNotNull { byUri[it.uriString] }
    }

    val recentlyPlayedTracks: Flow<List<Track>> = combine(
        tracks,
        trackStatsDao.observeRecentlyPlayed()
    ) { all, recent ->
        val byUri = all.associateBy { it.uriString }
        recent.mapNotNull { byUri[it.uriString] }
    }

    val mostPlayedTracks: Flow<List<Track>> = combine(
        tracks,
        trackStatsDao.observeMostPlayed()
    ) { all, most ->
        val byUri = all.associateBy { it.uriString }
        most.mapNotNull { byUri[it.uriString] }
    }

    val playlists: Flow<List<PlaylistUiModel>> = combine(
        playlistDao.observePlaylistsWithTracks(),
        tracks
    ) { items, allTracks ->
        val byUri = allTracks.associateBy { it.uriString }
        items.map { item ->
            val playlistTracks = item.trackRefs
                .sortedBy { it.position }
                .mapNotNull { byUri[it.trackUri] }
            PlaylistUiModel(
                id = item.playlist.id,
                name = item.playlist.name,
                description = item.playlist.description,
                tracks = playlistTracks,
                createdAt = item.playlist.createdAt,
                updatedAt = item.playlist.updatedAt
            )
        }
    }

    private var debounceScanJob: Job? = null
    private var observerRegistered = false

    private val mediaStoreObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            super.onChange(selfChange)
            scheduleDebouncedScan()
        }
    }

    init {
        registerMediaStoreObserver()
        scope.launch {
            combine(
                _allScannedTracks,
                exclusionDao.observeExcludedTracks(),
                exclusionDao.observeExcludedFolders(),
                preferences.audioExclusionSettingsFlow
            ) { scanned, excludedTracks, excludedFolders, settings ->
                AudioExclusionEngine.evaluate(
                    allScannedTracks = scanned,
                    excludedTracks = excludedTracks,
                    excludedFolders = excludedFolders,
                    settings = settings
                )
            }.collect { evaluation ->
                _tracks.value = evaluation.activeTracks
                _excludedTrackUris.value = evaluation.excludedTrackUris
                _exclusionSummary.value = evaluation.summary
            }
        }
        scope.launch {
            refreshLibrary()
        }
    }

    private fun registerMediaStoreObserver() {
        if (observerRegistered) return
        runCatching {
            context.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaStoreObserver
            )
            observerRegistered = true
        }
    }

    fun updatePermissionState() {
        val granted = scanner.hasMediaStoreAudioPermission()
        val changed = _hasAudioPermission.value != granted
        _hasAudioPermission.value = granted
        if (changed && granted) {
            scope.launch { refreshLibrary() }
        }
    }

    private fun scheduleDebouncedScan() {
        debounceScanJob?.cancel()
        debounceScanJob = scope.launch {
            delay(800L)
            refreshLibrary()
        }
    }

    private val artworkVersions = java.util.concurrent.ConcurrentHashMap<String, Long>()

    suspend fun refreshLibrary() {
        _hasAudioPermission.value = scanner.hasMediaStoreAudioPermission()
        _isScanning.value = true
        try {
            val scanned = scanner.scanAllLocalMusic().map { track ->
                val ver = artworkVersions[track.uriString] ?: 0L
                if (ver > 0L) track.copy(artworkVersion = ver) else track
            }
            // Evaluate synchronously against persisted exclusions before publishing so excluded
            // audio can never reappear temporarily during app restart or library rescan.
            val excludedTracks = exclusionDao.getAllExcludedTracks()
            val excludedFolders = exclusionDao.getAllExcludedFolders()
            val settings = preferences.getAudioExclusionSettings()
            val evaluation = AudioExclusionEngine.evaluate(
                allScannedTracks = scanned,
                excludedTracks = excludedTracks,
                excludedFolders = excludedFolders,
                settings = settings
            )
            _allScannedTracks.value = scanned
            _tracks.value = evaluation.activeTracks
            _excludedTrackUris.value = evaluation.excludedTrackUris
            _exclusionSummary.value = evaluation.summary
        } finally {
            _isScanning.value = false
        }
    }

    private suspend fun applyExclusionsNow() {
        val evaluation = AudioExclusionEngine.evaluate(
            allScannedTracks = _allScannedTracks.value,
            excludedTracks = exclusionDao.getAllExcludedTracks(),
            excludedFolders = exclusionDao.getAllExcludedFolders(),
            settings = preferences.getAudioExclusionSettings()
        )
        _tracks.value = evaluation.activeTracks
        _excludedTrackUris.value = evaluation.excludedTrackUris
        _exclusionSummary.value = evaluation.summary
    }

    /**
     * Reversibly excludes an individual audio track from RoadTunes without deleting, moving,
     * or modifying the underlying file. Playlist membership, favorites, and play history are preserved.
     */
    suspend fun excludeTrack(track: Track) {
        val entity = ExcludedTrackEntity(
            uriString = track.uriString,
            canonicalPath = track.canonicalPath.orEmpty(),
            mediaStoreId = track.mediaStoreId,
            title = track.title,
            artist = track.artist,
            album = track.album,
            folderName = track.folderName,
            folderPath = track.folderPath,
            durationMs = track.durationMs,
            formatLabel = track.formatLabel,
            excludedAt = System.currentTimeMillis()
        )
        exclusionDao.upsertExcludedTrack(entity)
        applyExclusionsNow()
    }

    suspend fun restoreExcludedTrack(uriString: String) {
        exclusionDao.deleteExcludedTrack(uriString)
        applyExclusionsNow()
    }

    fun countAffectedTracksInFolder(folderPath: String): Int {
        val activeCount = AudioExclusionEngine.countAffectedTracksInFolder(_tracks.value, folderPath)
        if (activeCount > 0) return activeCount
        return AudioExclusionEngine.countAffectedTracksInFolder(_allScannedTracks.value, folderPath)
    }

    /**
     * Reversibly excludes an entire folder and all of its subfolders (including any newly
     * discovered files on future rescans). Returns normalized folder path & affected file count.
     */
    suspend fun excludeFolder(folderPath: String, folderName: String): Pair<String, Int> {
        val normalized = AudioExclusionEngine.normalizeFolderPath(folderPath)
        if (normalized.isEmpty()) return "" to 0
        val affected = countAffectedTracksInFolder(folderPath)
        val displayName = folderName.ifBlank {
            folderPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifBlank { folderPath }
        }
        exclusionDao.upsertExcludedFolder(
            ExcludedFolderEntity(
                normalizedPath = normalized,
                displayPath = folderPath,
                folderName = displayName,
                excludedAt = System.currentTimeMillis()
            )
        )
        applyExclusionsNow()
        return normalized to affected
    }

    suspend fun restoreExcludedFolder(normalizedPath: String) {
        exclusionDao.deleteExcludedFolder(normalizedPath)
        applyExclusionsNow()
    }

    suspend fun restoreAllExclusions(alsoDisableAutoFilters: Boolean = false) {
        exclusionDao.clearAllExclusions()
        if (alsoDisableAutoFilters) {
            preferences.saveAudioExclusionSettings(
                preferences.getAudioExclusionSettings().copy(
                    excludeRingtoneFolders = false,
                    excludeNotificationFolders = false,
                    excludeAlarmFolders = false,
                    excludeVoiceRecordingFolders = false,
                    excludeShortAudio = false
                )
            )
        }
        applyExclusionsNow()
    }

    suspend fun updateExclusionSettings(settings: AudioExclusionSettings) {
        preferences.saveAudioExclusionSettings(settings.normalized())
        applyExclusionsNow()
    }

    suspend fun notifyArtworkUpdated(uris: List<String>) {
        val now = System.currentTimeMillis()
        for (uri in uris) {
            artworkVersions[uri] = now
        }
        // Clear SAF cached metadata so refreshed tags are re-read cleanly
        if (uris.isNotEmpty()) {
            safDao.clearAllCachedSafTracks()
        }
        refreshLibrary()
    }

    suspend fun ensureLibraryLoaded(): List<Track> {
        if (_tracks.value.isEmpty()) {
            refreshLibrary()
        }
        return _tracks.value
    }

    fun extractEmbeddedArtBytes(uriString: String): ByteArray? =
        scanner.extractEmbeddedArtBytes(uriString)

    suspend fun addSafFolder(treeUri: Uri) {
        val tookReadWrite = runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            true
        }.getOrDefault(false)
        if (!tookReadWrite) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        val doc = DocumentFile.fromTreeUri(context, treeUri)
        val displayName = doc?.name ?: treeUri.lastPathSegment ?: "Music Folder"
        safDao.upsertSafSource(
            SafSourceEntity(
                uriString = treeUri.toString(),
                isTree = true,
                displayName = displayName
            )
        )
        refreshLibrary()
    }

    suspend fun addSafFiles(fileUris: List<Uri>) {
        if (fileUris.isEmpty()) return
        for (uri in fileUris) {
            val tookReadWrite = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                true
            }.getOrDefault(false)
            if (!tookReadWrite) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            val doc = DocumentFile.fromSingleUri(context, uri)
            val displayName = doc?.name ?: uri.lastPathSegment ?: "Audio Track"
            safDao.upsertSafSource(
                SafSourceEntity(
                    uriString = uri.toString(),
                    isTree = false,
                    displayName = displayName
                )
            )
        }
        refreshLibrary()
    }

    suspend fun removeSafSource(uriString: String) {
        safDao.deleteCachedTracksForSource(uriString)
        safDao.deleteSafSource(uriString)
        refreshLibrary()
    }

    suspend fun toggleFavorite(trackUri: String): Boolean {
        val current = trackStatsDao.getStatsForUri(trackUri)
        val newFav = !(current?.isFavorite ?: false)
        val updated = (current ?: TrackStatsEntity(uriString = trackUri)).copy(
            isFavorite = newFav
        )
        trackStatsDao.upsertStats(updated)
        return newFav
    }

    suspend fun recordPlay(trackUri: String) {
        val current = trackStatsDao.getStatsForUri(trackUri)
        val updated = (current ?: TrackStatsEntity(uriString = trackUri)).copy(
            playCount = (current?.playCount ?: 0) + 1,
            lastPlayedAt = System.currentTimeMillis()
        )
        trackStatsDao.upsertStats(updated)
    }

    suspend fun createPlaylist(
        name: String,
        description: String = "",
        initialTrackUris: List<String> = emptyList()
    ): PlaylistOperationResult {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) {
            return PlaylistOperationResult.Error("Please enter a playlist name.")
        }
        if (trimmedName.length > MAX_PLAYLIST_NAME_LENGTH) {
            return PlaylistOperationResult.Error(
                "Playlist name must be $MAX_PLAYLIST_NAME_LENGTH characters or fewer."
            )
        }
        val duplicate = playlistDao.findPlaylistByName(trimmedName)
        if (duplicate != null) {
            return PlaylistOperationResult.Error("A playlist named \"$trimmedName\" already exists.")
        }
        val trimmedDescription = description.trim().take(MAX_PLAYLIST_DESCRIPTION_LENGTH)
        val distinctUris = initialTrackUris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val playlistId = playlistDao.createPlaylistWithTracks(
            name = trimmedName,
            description = trimmedDescription,
            trackUris = distinctUris
        )
        val msg = when (distinctUris.size) {
            0 -> "Created playlist \"$trimmedName\""
            1 -> "Created \"$trimmedName\" with 1 song"
            else -> "Created \"$trimmedName\" with ${distinctUris.size} songs"
        }
        return PlaylistOperationResult.Success(
            playlistId = playlistId,
            message = msg,
            addedCount = distinctUris.size
        )
    }

    suspend fun renamePlaylist(
        playlistId: Long,
        newName: String,
        description: String? = null
    ): PlaylistOperationResult {
        val existing = playlistDao.getPlaylistById(playlistId)
            ?: return PlaylistOperationResult.Error("Playlist not found.")
        val trimmedName = newName.trim()
        if (trimmedName.isBlank()) {
            return PlaylistOperationResult.Error("Playlist name cannot be empty.")
        }
        if (trimmedName.length > MAX_PLAYLIST_NAME_LENGTH) {
            return PlaylistOperationResult.Error(
                "Playlist name must be $MAX_PLAYLIST_NAME_LENGTH characters or fewer."
            )
        }
        val duplicate = playlistDao.findPlaylistByName(trimmedName)
        if (duplicate != null && duplicate.id != playlistId) {
            return PlaylistOperationResult.Error("A playlist named \"$trimmedName\" already exists.")
        }
        val updatedDescription = (description ?: existing.description)
            .trim()
            .take(MAX_PLAYLIST_DESCRIPTION_LENGTH)
        playlistDao.updatePlaylistDetails(
            playlistId = playlistId,
            name = trimmedName,
            description = updatedDescription
        )
        return PlaylistOperationResult.Success(
            playlistId = playlistId,
            message = "Updated \"$trimmedName\""
        )
    }

    suspend fun deletePlaylist(playlistId: Long): PlaylistOperationResult {
        val existing = playlistDao.getPlaylistById(playlistId)
            ?: return PlaylistOperationResult.Error("Playlist not found.")
        playlistDao.deletePlaylist(playlistId)
        return PlaylistOperationResult.Success(
            playlistId = playlistId,
            message = "Deleted \"${existing.name}\""
        )
    }

    suspend fun addTracksToPlaylist(playlistId: Long, trackUris: List<String>): PlaylistOperationResult {
        val playlist = playlistDao.getPlaylistById(playlistId)
            ?: return PlaylistOperationResult.Error("Playlist not found.")
        if (trackUris.isEmpty()) {
            return PlaylistOperationResult.Error("No songs selected.")
        }
        val addedCount = playlistDao.appendTracksToPlaylist(playlistId, trackUris)
        val msg = when (addedCount) {
            0 -> "Already in \"${playlist.name}\""
            1 -> "Added 1 song to \"${playlist.name}\""
            else -> "Added $addedCount songs to \"${playlist.name}\""
        }
        return PlaylistOperationResult.Success(
            playlistId = playlistId,
            message = msg,
            addedCount = addedCount
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: Long, trackUri: String): PlaylistOperationResult {
        val playlist = playlistDao.getPlaylistById(playlistId)
            ?: return PlaylistOperationResult.Error("Playlist not found.")
        val removed = playlistDao.removeTrackAndReindex(playlistId, trackUri)
        return if (removed) {
            PlaylistOperationResult.Success(
                playlistId = playlistId,
                message = "Removed song from \"${playlist.name}\""
            )
        } else {
            PlaylistOperationResult.Error("Song was not in \"${playlist.name}\".")
        }
    }

    suspend fun movePlaylistTrack(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val list = playlistDao.getTracksForPlaylist(playlistId).toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        val reindexed = list.mapIndexed { idx, ref -> ref.copy(position = idx) }
        playlistDao.replacePlaylistTracks(playlistId, reindexed)
    }

    /**
     * Deletes a local audio file using Scoped Storage compliant APIs:
     * - MediaStore (API 30+): tries direct delete for app-owned files and falls back to
     *   [MediaStore.createDeleteRequest] system confirmation dialog.
     * - MediaStore (API 29): handles [RecoverableSecurityException].
     * - SAF: deletes via [DocumentsContract.deleteDocument] / [DocumentFile.delete].
     */
    suspend fun deleteTrackFromDevice(
        track: Track,
        hasPreApprovedDelete: Boolean = false
    ): DeleteTrackOutcome = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(track.uriString) }.getOrNull()
            ?: return@withContext DeleteTrackOutcome.Failure("Invalid audio file URI.")

        when (track.sourceType) {
            AudioSourceType.MEDIA_STORE -> {
                try {
                    val deletedRows = context.contentResolver.delete(uri, null, null)
                    if (deletedRows > 0) {
                        finalizeDeletedTrack(track)
                        return@withContext DeleteTrackOutcome.Deleted(track)
                    }
                    if (!hasPreApprovedDelete && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pending = runCatching {
                            MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                        }.getOrNull()
                        if (pending != null) {
                            return@withContext DeleteTrackOutcome.NeedsSystemConfirmation(
                                track = track,
                                intentSender = pending.intentSender,
                                deletesAutomaticallyOnApproval = true
                            )
                        }
                    }
                    DeleteTrackOutcome.Failure("Unable to delete \"${track.title}\" from device storage.")
                } catch (sec: SecurityException) {
                    if (!hasPreApprovedDelete) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val pending = runCatching {
                                MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                            }.getOrNull()
                            if (pending != null) {
                                return@withContext DeleteTrackOutcome.NeedsSystemConfirmation(
                                    track = track,
                                    intentSender = pending.intentSender,
                                    deletesAutomaticallyOnApproval = true
                                )
                            }
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                            sec is RecoverableSecurityException
                        ) {
                            return@withContext DeleteTrackOutcome.NeedsSystemConfirmation(
                                track = track,
                                intentSender = sec.userAction.actionIntent.intentSender,
                                deletesAutomaticallyOnApproval = false
                            )
                        }
                    }
                    DeleteTrackOutcome.Failure("Delete permission was denied by the system.")
                } catch (e: Exception) {
                    DeleteTrackOutcome.Failure(
                        e.localizedMessage ?: "Failed to delete \"${track.title}\"."
                    )
                }
            }

            AudioSourceType.SAF -> {
                val deleted = runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, uri)
                }.getOrDefault(false) || runCatching {
                    DocumentFile.fromSingleUri(context, uri)?.delete() == true
                }.getOrDefault(false)

                if (deleted) {
                    finalizeDeletedTrack(track)
                    DeleteTrackOutcome.Deleted(track)
                } else {
                    DeleteTrackOutcome.Failure(
                        "Unable to delete \"${track.title}\". Its folder may be read-only—re-add the folder with write permission or remove it in Files."
                    )
                }
            }
        }
    }

    /**
     * Removes all local RoadTunes metadata, playlist references, SAF cache entries, and in-memory
     * library entries for a track after its file has been deleted from storage.
     */
    suspend fun finalizeDeletedTrack(track: Track) {
        artworkVersions.remove(track.uriString)
        _allScannedTracks.value = _allScannedTracks.value.filterNot { it.uriString == track.uriString }
        _tracks.value = _tracks.value.filterNot { it.uriString == track.uriString }
        trackStatsDao.deleteStatsForUri(track.uriString)
        playlistDao.removeTrackFromAllPlaylistsAndReindex(track.uriString)
        exclusionDao.deleteExcludedTrack(track.uriString)
        safDao.deleteCachedTrackByUri(track.uriString)
        safDao.deleteSingleFileSafSource(track.uriString)
        refreshLibrary()
    }

    companion object {
        const val MAX_PLAYLIST_NAME_LENGTH = 60
        const val MAX_PLAYLIST_DESCRIPTION_LENGTH = 160
    }
}
