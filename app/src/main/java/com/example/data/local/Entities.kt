package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "track_stats")
data class TrackStatsEntity(
    @PrimaryKey val uriString: String,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L
)

@Entity(
    tableName = "playlists",
    indices = [Index(value = ["updatedAt"])]
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackUri"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlistId", "position"]),
        Index(value = ["trackUri"])
    ]
)
data class PlaylistTrackCrossRef(
    val playlistId: Long,
    val trackUri: String,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "playlistId"
    )
    val trackRefs: List<PlaylistTrackCrossRef>
)

@Entity(tableName = "saf_sources")
data class SafSourceEntity(
    @PrimaryKey val uriString: String,
    val isTree: Boolean,
    val displayName: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_saf_tracks")
data class CachedSafTrackEntity(
    @PrimaryKey val uriString: String,
    val sourceUriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val trackNumber: Int,
    val mimeType: String,
    val formatLabel: String,
    val dateAddedSec: Long
)

@Entity(
    tableName = "excluded_tracks",
    indices = [Index(value = ["canonicalPath"])]
)
data class ExcludedTrackEntity(
    @PrimaryKey val uriString: String,
    val canonicalPath: String = "",
    val mediaStoreId: Long? = null,
    val title: String,
    val artist: String,
    val album: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long = 0L,
    val formatLabel: String = "",
    val excludedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "excluded_folders")
data class ExcludedFolderEntity(
    @PrimaryKey val normalizedPath: String,
    val displayPath: String,
    val folderName: String,
    val excludedAt: Long = System.currentTimeMillis()
)
