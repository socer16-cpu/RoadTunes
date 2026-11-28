package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackStatsDao {
    @Query("SELECT * FROM track_stats")
    fun observeAllStats(): Flow<List<TrackStatsEntity>>

    @Query("SELECT * FROM track_stats WHERE uriString = :uriString LIMIT 1")
    suspend fun getStatsForUri(uriString: String): TrackStatsEntity?

    @Query("SELECT * FROM track_stats WHERE isFavorite = 1")
    fun observeFavorites(): Flow<List<TrackStatsEntity>>

    @Query("SELECT * FROM track_stats WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 100")
    fun observeRecentlyPlayed(): Flow<List<TrackStatsEntity>>

    @Query("SELECT * FROM track_stats WHERE playCount > 0 ORDER BY playCount DESC, lastPlayedAt DESC LIMIT 100")
    fun observeMostPlayed(): Flow<List<TrackStatsEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStats(stats: TrackStatsEntity)

    @Query("DELETE FROM track_stats WHERE uriString = :uriString")
    suspend fun deleteStatsForUri(uriString: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylistsWithTracks(): Flow<List<PlaylistWithTracks>>

    @Transaction
    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    fun observePlaylistWithTracks(playlistId: Long): Flow<PlaylistWithTracks?>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findPlaylistByName(name: String): PlaylistEntity?

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackCrossRef>>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getTracksForPlaylist(playlistId: Long): List<PlaylistTrackCrossRef>

    @Query("SELECT trackUri FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getTrackUrisForPlaylist(playlistId: Long): List<String>

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxTrackPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET name = :name, description = :description, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun updatePlaylistDetails(
        playlistId: Long,
        name: String,
        description: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun touchPlaylist(playlistId: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistTracks(refs: List<PlaylistTrackCrossRef>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackUri = :trackUri")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackUri: String): Int

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("SELECT DISTINCT playlistId FROM playlist_tracks WHERE trackUri = :trackUri")
    suspend fun getPlaylistIdsContainingTrack(trackUri: String): List<Long>

    @Transaction
    suspend fun removeTrackFromAllPlaylistsAndReindex(
        trackUri: String,
        now: Long = System.currentTimeMillis()
    ) {
        val playlistIds = getPlaylistIdsContainingTrack(trackUri)
        for (playlistId in playlistIds) {
            removeTrackAndReindex(playlistId, trackUri, now)
        }
    }

    @Transaction
    suspend fun createPlaylistWithTracks(
        name: String,
        description: String = "",
        trackUris: List<String> = emptyList(),
        now: Long = System.currentTimeMillis()
    ): Long {
        val playlistId = insertPlaylist(
            PlaylistEntity(
                name = name,
                description = description,
                createdAt = now,
                updatedAt = now
            )
        )
        val distinctUris = trackUris.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (distinctUris.isNotEmpty()) {
            val refs = distinctUris.mapIndexed { idx, uri ->
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackUri = uri,
                    position = idx,
                    addedAt = now
                )
            }
            insertPlaylistTracks(refs)
        }
        return playlistId
    }

    @Transaction
    suspend fun appendTracksToPlaylist(
        playlistId: Long,
        trackUris: List<String>,
        now: Long = System.currentTimeMillis()
    ): Int {
        if (trackUris.isEmpty()) return 0
        val existingUris = getTrackUrisForPlaylist(playlistId).toHashSet()
        var nextPos = getMaxTrackPosition(playlistId) + 1
        val newRefs = trackUris
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .filter { it !in existingUris }
            .map { uri ->
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackUri = uri,
                    position = nextPos++,
                    addedAt = now
                )
            }
            .toList()
        if (newRefs.isNotEmpty()) {
            insertPlaylistTracks(newRefs)
            touchPlaylist(playlistId, now)
        }
        return newRefs.size
    }

    @Transaction
    suspend fun removeTrackAndReindex(
        playlistId: Long,
        trackUri: String,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        val deleted = removeTrackFromPlaylist(playlistId, trackUri)
        if (deleted <= 0) return false
        val remaining = getTracksForPlaylist(playlistId)
        val reindexed = remaining.mapIndexed { idx, ref -> ref.copy(position = idx) }
        clearPlaylistTracks(playlistId)
        if (reindexed.isNotEmpty()) {
            insertPlaylistTracks(reindexed)
        }
        touchPlaylist(playlistId, now)
        return true
    }

    @Transaction
    suspend fun replacePlaylistTracks(playlistId: Long, refs: List<PlaylistTrackCrossRef>) {
        clearPlaylistTracks(playlistId)
        if (refs.isNotEmpty()) {
            insertPlaylistTracks(refs)
        }
        touchPlaylist(playlistId)
    }
}

@Dao
interface SafDao {
    @Query("SELECT * FROM saf_sources ORDER BY addedAt DESC")
    fun observeSafSources(): Flow<List<SafSourceEntity>>

    @Query("SELECT * FROM saf_sources ORDER BY addedAt DESC")
    suspend fun getAllSafSources(): List<SafSourceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSafSource(source: SafSourceEntity)

    @Query("DELETE FROM saf_sources WHERE uriString = :uriString")
    suspend fun deleteSafSource(uriString: String)

    @Query("SELECT * FROM cached_saf_tracks")
    suspend fun getAllCachedSafTracks(): List<CachedSafTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedSafTracks(tracks: List<CachedSafTrackEntity>)

    @Query("DELETE FROM cached_saf_tracks WHERE sourceUriString = :sourceUriString")
    suspend fun deleteCachedTracksForSource(sourceUriString: String)

    @Query("DELETE FROM cached_saf_tracks WHERE uriString NOT IN (:validUris)")
    suspend fun pruneMissingSafTracks(validUris: List<String>)

    @Query("DELETE FROM saf_sources WHERE uriString = :uriString AND isTree = 0")
    suspend fun deleteSingleFileSafSource(uriString: String)

    @Query("DELETE FROM cached_saf_tracks WHERE uriString = :uriString")
    suspend fun deleteCachedTrackByUri(uriString: String)

    @Query("DELETE FROM cached_saf_tracks")
    suspend fun clearAllCachedSafTracks()
}

@Dao
interface ExclusionDao {
    @Query("SELECT * FROM excluded_tracks ORDER BY excludedAt DESC")
    fun observeExcludedTracks(): Flow<List<ExcludedTrackEntity>>

    @Query("SELECT * FROM excluded_tracks ORDER BY excludedAt DESC")
    suspend fun getAllExcludedTracks(): List<ExcludedTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExcludedTrack(track: ExcludedTrackEntity)

    @Query("DELETE FROM excluded_tracks WHERE uriString = :uriString")
    suspend fun deleteExcludedTrack(uriString: String)

    @Query("DELETE FROM excluded_tracks")
    suspend fun clearAllExcludedTracks()

    @Query("SELECT * FROM excluded_folders ORDER BY excludedAt DESC")
    fun observeExcludedFolders(): Flow<List<ExcludedFolderEntity>>

    @Query("SELECT * FROM excluded_folders ORDER BY excludedAt DESC")
    suspend fun getAllExcludedFolders(): List<ExcludedFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExcludedFolder(folder: ExcludedFolderEntity)

    @Query("DELETE FROM excluded_folders WHERE normalizedPath = :normalizedPath")
    suspend fun deleteExcludedFolder(normalizedPath: String)

    @Query("DELETE FROM excluded_folders")
    suspend fun clearAllExcludedFolders()

    @Transaction
    suspend fun clearAllExclusions() {
        clearAllExcludedTracks()
        clearAllExcludedFolders()
    }
}
