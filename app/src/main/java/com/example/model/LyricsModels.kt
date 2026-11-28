package com.example.model

enum class LyricsSource(val label: String) {
    LOCAL_LRC("Local .lrc"),
    IMPORTED_LRC("Imported .lrc"),
    EMBEDDED_ID3("Embedded ID3"),
    ONLINE_SYNCED("LRCLIB Synced"),
    ONLINE_PLAIN("LRCLIB Lyrics"),
    CACHED("Saved Offline")
}

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class TrackLyrics(
    val trackUri: String,
    val lines: List<LyricLine>,
    val isSynced: Boolean,
    val source: LyricsSource,
    val rawText: String,
    val sourceDetail: String? = null
)

data class LyricsUiState(
    val trackUri: String? = null,
    val isLoading: Boolean = false,
    val lyrics: TrackLyrics? = null,
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val syncOffsetMs: Long = 0L
)
