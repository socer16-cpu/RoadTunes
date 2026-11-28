package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CachedSafTrackEntity
import com.example.data.local.PlaylistDao
import com.example.data.local.RoadTunesDatabase
import com.example.data.local.SafDao
import com.example.data.local.SafSourceEntity
import com.example.data.local.TrackStatsDao
import com.example.data.local.TrackStatsEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeleteTrackCleanupTest {

    private lateinit var context: Context
    private lateinit var db: RoadTunesDatabase
    private lateinit var playlistDao: PlaylistDao
    private lateinit var statsDao: TrackStatsDao
    private lateinit var safDao: SafDao

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RoadTunesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        playlistDao = db.playlistDao()
        statsDao = db.trackStatsDao()
        safDao = db.safDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `removeTrackFromAllPlaylistsAndReindex removes track across playlists and compacts positions`() = runTest {
        val targetUri = "content://media/external/audio/media/42"
        val keepA = "content://media/external/audio/media/1"
        val keepB = "content://media/external/audio/media/2"
        val keepC = "content://media/external/audio/media/3"

        val playlist1 = playlistDao.createPlaylistWithTracks(
            name = "Highway Run",
            trackUris = listOf(keepA, targetUri, keepB),
            now = 1_000L
        )
        val playlist2 = playlistDao.createPlaylistWithTracks(
            name = "Late Night",
            trackUris = listOf(targetUri, keepC),
            now = 1_000L
        )
        val unaffected = playlistDao.createPlaylistWithTracks(
            name = "Chill",
            trackUris = listOf(keepA, keepC),
            now = 1_000L
        )

        playlistDao.removeTrackFromAllPlaylistsAndReindex(targetUri, now = 5_000L)

        val p1Tracks = playlistDao.getTracksForPlaylist(playlist1)
        assertEquals(listOf(keepA, keepB), p1Tracks.map { it.trackUri })
        assertEquals(listOf(0, 1), p1Tracks.map { it.position })
        assertEquals(5_000L, playlistDao.getPlaylistById(playlist1)?.updatedAt)

        val p2Tracks = playlistDao.getTracksForPlaylist(playlist2)
        assertEquals(listOf(keepC), p2Tracks.map { it.trackUri })
        assertEquals(listOf(0), p2Tracks.map { it.position })
        assertEquals(5_000L, playlistDao.getPlaylistById(playlist2)?.updatedAt)

        val unaffectedTracks = playlistDao.getTracksForPlaylist(unaffected)
        assertEquals(listOf(keepA, keepC), unaffectedTracks.map { it.trackUri })
        assertEquals(1_000L, playlistDao.getPlaylistById(unaffected)?.updatedAt)
    }

    @Test
    fun `deleteStatsForUri deletes only the specified track stats`() = runTest {
        val deletedUri = "content://media/external/audio/media/99"
        val retainedUri = "content://media/external/audio/media/100"

        statsDao.upsertStats(
            TrackStatsEntity(
                uriString = deletedUri,
                isFavorite = true,
                playCount = 12,
                lastPlayedAt = 9_000L
            )
        )
        statsDao.upsertStats(
            TrackStatsEntity(
                uriString = retainedUri,
                isFavorite = true,
                playCount = 4,
                lastPlayedAt = 8_000L
            )
        )

        statsDao.deleteStatsForUri(deletedUri)

        assertNull(statsDao.getStatsForUri(deletedUri))
        val remaining = statsDao.getStatsForUri(retainedUri)
        assertNotNull(remaining)
        assertEquals(4, remaining?.playCount)
    }

    @Test
    fun `SAF deletion helpers remove single file source and cached track while preserving tree sources`() = runTest {
        val singleFileUri = "content://com.android.externalstorage.documents/document/primary%3AMusic%2Fsolo.mp3"
        val treeUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic"
        val otherTrackUri = "content://com.android.externalstorage.documents/document/primary%3AMusic%2Fkeep.mp3"

        safDao.upsertSafSource(SafSourceEntity(singleFileUri, isTree = false, displayName = "solo.mp3", addedAt = 1_000L))
        safDao.upsertSafSource(SafSourceEntity(treeUri, isTree = true, displayName = "Music", addedAt = 1_000L))
        safDao.upsertCachedSafTracks(
            listOf(
                CachedSafTrackEntity(
                    uriString = singleFileUri,
                    sourceUriString = singleFileUri,
                    title = "Solo",
                    artist = "Artist",
                    album = "Album",
                    genre = "Rock",
                    folderName = "Music",
                    folderPath = "Music",
                    durationMs = 180_000L,
                    trackNumber = 1,
                    mimeType = "audio/mpeg",
                    formatLabel = "MP3",
                    dateAddedSec = 100L
                ),
                CachedSafTrackEntity(
                    uriString = otherTrackUri,
                    sourceUriString = treeUri,
                    title = "Keep",
                    artist = "Artist",
                    album = "Album",
                    genre = "Rock",
                    folderName = "Music",
                    folderPath = "Music",
                    durationMs = 200_000L,
                    trackNumber = 2,
                    mimeType = "audio/mpeg",
                    formatLabel = "MP3",
                    dateAddedSec = 101L
                )
            )
        )

        // Attempting to remove treeUri via deleteSingleFileSafSource must leave tree source intact
        safDao.deleteSingleFileSafSource(treeUri)
        // Removing singleFileUri deletes the single-file source and its cached track
        safDao.deleteSingleFileSafSource(singleFileUri)
        safDao.deleteCachedTrackByUri(singleFileUri)

        val remainingSources = safDao.getAllSafSources()
        assertEquals(listOf(treeUri), remainingSources.map { it.uriString })

        val remainingCached = safDao.getAllCachedSafTracks()
        assertEquals(listOf(otherTrackUri), remainingCached.map { it.uriString })
    }
}
