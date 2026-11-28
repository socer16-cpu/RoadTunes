package com.example.model

enum class AudioSourceType {
    MEDIA_STORE,
    SAF
}

enum class LibraryCategory(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders")
}

enum class RepeatOption {
    OFF,
    ALL,
    ONE;

    fun next(): RepeatOption = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }
}

enum class SmartPlaylistType(val title: String, val subtitle: String) {
    FAVORITES("Favorites", "Hearted tracks"),
    RECENTLY_PLAYED("Recently Played", "Latest listening history"),
    MOST_PLAYED("Most Played", "Top rotation on the road")
}

enum class SleepTimerPreset(val label: String, val minutes: Int?) {
    FIVE_MIN("5 min", 5),
    TEN_MIN("10 min", 10),
    FIFTEEN_MIN("15 min", 15),
    THIRTY_MIN("30 min", 30),
    FORTY_FIVE_MIN("45 min", 45),
    SIXTY_MIN("60 min", 60),
    END_OF_TRACK("End of track", null)
}

data class Track(
    val uriString: String,
    val mediaStoreId: Long?,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long?,
    val genre: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val trackNumber: Int,
    val mimeType: String,
    val formatLabel: String,
    val dateAddedSec: Long,
    val sourceType: AudioSourceType,
    val albumArtUriString: String?,
    val artworkVersion: Long = 0L,
    val canonicalPath: String? = null,
    val isRingtone: Boolean = false,
    val isNotification: Boolean = false,
    val isAlarm: Boolean = false,
    val isRecording: Boolean = false
)

data class AlbumGroup(
    val name: String,
    val artist: String,
    val albumId: Long?,
    val coverTrack: Track,
    val tracks: List<Track>
)

data class ArtistGroup(
    val name: String,
    val tracks: List<Track>,
    val albumCount: Int,
    val coverTrack: Track
)

data class GenreGroup(
    val name: String,
    val tracks: List<Track>,
    val coverTrack: Track
)

data class FolderGroup(
    val folderName: String,
    val folderPath: String,
    val tracks: List<Track>,
    val coverTrack: Track
)

data class TrackStats(
    val uriString: String,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L
)

data class PlaylistUiModel(
    val id: Long,
    val name: String,
    val description: String = "",
    val tracks: List<Track>,
    val createdAt: Long,
    val updatedAt: Long
)
