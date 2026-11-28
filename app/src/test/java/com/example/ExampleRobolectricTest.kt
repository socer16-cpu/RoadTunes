package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PlaylistEntity
import com.example.data.local.PlaylistTrackCrossRef
import com.example.data.local.RoadTunesDatabase
import com.example.data.local.TrackStatsEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: RoadTunesDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RoadTunesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `app name is RoadTunes`() {
        val appName = context.getString(R.string.app_name)
        assertEquals("RoadTunes", appName)
    }

    @Test
    fun `playlists and favorites persist locally in Room`() = runTest {
        val playlistDao = db.playlistDao()
        val statsDao = db.trackStatsDao()

        val id = playlistDao.insertPlaylist(PlaylistEntity(name = "Highway Mix"))
        playlistDao.insertPlaylistTracks(
            listOf(
                PlaylistTrackCrossRef(playlistId = id, trackUri = "content://audio/1", position = 0),
                PlaylistTrackCrossRef(playlistId = id, trackUri = "content://audio/2", position = 1)
            )
        )
        playlistDao.renamePlaylist(id, "Night Drive")

        val playlists = playlistDao.observePlaylists().first()
        assertEquals(1, playlists.size)
        assertEquals("Night Drive", playlists.first().name)

        val tracks = playlistDao.getTracksForPlaylist(id)
        assertEquals(2, tracks.size)

        statsDao.upsertStats(
            TrackStatsEntity(
                uriString = "content://audio/1",
                isFavorite = true,
                playCount = 5,
                lastPlayedAt = 1_700_000_000L
            )
        )
        val favorites = statsDao.observeFavorites().first()
        assertEquals(1, favorites.size)
        assertTrue(favorites.first().isFavorite)
        assertEquals(5, favorites.first().playCount)
    }
}
