package com.example

import com.example.data.scanner.ScannedTrackCandidate
import com.example.data.scanner.TrackDeduplicator
import com.example.model.AudioSourceType
import com.example.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class TrackDeduplicatorTest {

    private fun sampleTrack(
        uri: String,
        mediaStoreId: Long? = null,
        title: String = "Highway Star",
        artist: String = "Deep Purple",
        album: String = "Machine Head",
        durationMs: Long = 365_000L,
        format: String = "MP3",
        sourceType: AudioSourceType = AudioSourceType.MEDIA_STORE
    ) = Track(
        uriString = uri,
        mediaStoreId = mediaStoreId,
        title = title,
        artist = artist,
        album = album,
        albumId = if (sourceType == AudioSourceType.MEDIA_STORE) 7L else null,
        genre = "Rock",
        folderName = "Music",
        folderPath = "Music",
        durationMs = durationMs,
        trackNumber = 1,
        mimeType = "audio/mpeg",
        formatLabel = format,
        dateAddedSec = 100L,
        sourceType = sourceType,
        albumArtUriString = null
    )

    @Test
    fun deduplicatesMediaStoreAndSafFolderPointingToSameFileAndPrefersMediaStore() {
        val msUri = "content://media/external/audio/media/42"
        val safUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2FRock%2F01%20Highway%20Star.mp3"

        val mediaStore = ScannedTrackCandidate(
            track = sampleTrack(uri = msUri, mediaStoreId = 42L, sourceType = AudioSourceType.MEDIA_STORE),
            canonicalPath = TrackDeduplicator.canonicalPathFromMediaStore(
                dataPath = "/storage/emulated/0/Music/Rock/01 Highway Star.mp3",
                relativePath = "Music/Rock/",
                displayName = "01 Highway Star.mp3"
            ),
            fileName = "01 Highway Star.mp3",
            fileSizeBytes = 9_123_456L,
            resolvedMediaStoreId = 42L
        )
        val saf = ScannedTrackCandidate(
            track = sampleTrack(uri = safUri, mediaStoreId = null, sourceType = AudioSourceType.SAF),
            canonicalPath = TrackDeduplicator.canonicalPathFromSafUri(safUri),
            fileName = "01 Highway Star.mp3",
            fileSizeBytes = 9_123_456L,
            resolvedMediaStoreId = TrackDeduplicator.mediaStoreIdFromSafUri(safUri)
        )

        // Even if SAF arrives before MediaStore, MediaStore must win and only 1 track should remain
        val result = TrackDeduplicator.deduplicate(listOf(saf, mediaStore))
        assertEquals(1, result.size)
        assertEquals(msUri, result.first().uriString)
        assertEquals(AudioSourceType.MEDIA_STORE, result.first().sourceType)
    }

    @Test
    fun deduplicatesMediaDocumentsProviderAudioIdUri() {
        val msUri = "content://media/external/audio/media/99"
        val safDocUri = "content://com.android.providers.media.documents/document/audio%3A99"

        val mediaStore = ScannedTrackCandidate(
            track = sampleTrack(uri = msUri, mediaStoreId = 99L, sourceType = AudioSourceType.MEDIA_STORE),
            resolvedMediaStoreId = 99L
        )
        val saf = ScannedTrackCandidate(
            track = sampleTrack(uri = safDocUri, mediaStoreId = null, sourceType = AudioSourceType.SAF),
            resolvedMediaStoreId = TrackDeduplicator.mediaStoreIdFromSafUri(safDocUri)
        )

        val result = TrackDeduplicator.deduplicate(listOf(mediaStore, saf))
        assertEquals(1, result.size)
        assertEquals(msUri, result.first().uriString)
    }

    @Test
    fun deduplicatesOverlappingSafParentAndChildFolders() {
        val parentTreeUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2FAlbums%2FTrack.flac"
        val childTreeUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic%2FAlbums/document/primary%3AMusic%2FAlbums%2FTrack.flac"

        val c1 = ScannedTrackCandidate(
            track = sampleTrack(uri = parentTreeUri, format = "FLAC", sourceType = AudioSourceType.SAF),
            canonicalPath = TrackDeduplicator.canonicalPathFromSafUri(parentTreeUri),
            fileName = "Track.flac",
            fileSizeBytes = 25_000_000L
        )
        val c2 = ScannedTrackCandidate(
            track = sampleTrack(uri = childTreeUri, format = "FLAC", sourceType = AudioSourceType.SAF),
            canonicalPath = TrackDeduplicator.canonicalPathFromSafUri(childTreeUri),
            fileName = "Track.flac",
            fileSizeBytes = 25_000_000L
        )

        val result = TrackDeduplicator.deduplicate(listOf(c1, c2))
        assertEquals(1, result.size)
    }

    @Test
    fun keepsDistinctVersionsWithDifferentDurationsAndPaths() {
        val studio = ScannedTrackCandidate(
            track = sampleTrack(
                uri = "content://media/external/audio/media/1",
                mediaStoreId = 1L,
                title = "Highway Star",
                album = "Machine Head",
                durationMs = 365_000L
            ),
            canonicalPath = "primary:music/machine head/highway star.mp3",
            fileName = "highway star.mp3",
            fileSizeBytes = 8_000_000L,
            resolvedMediaStoreId = 1L
        )
        val live = ScannedTrackCandidate(
            track = sampleTrack(
                uri = "content://media/external/audio/media/2",
                mediaStoreId = 2L,
                title = "Highway Star",
                album = "Made in Japan",
                durationMs = 403_000L
            ),
            canonicalPath = "primary:music/made in japan/highway star.mp3",
            fileName = "highway star.mp3",
            fileSizeBytes = 9_500_000L,
            resolvedMediaStoreId = 2L
        )

        val result = TrackDeduplicator.deduplicate(listOf(studio, live))
        assertEquals(2, result.size)
    }
}
