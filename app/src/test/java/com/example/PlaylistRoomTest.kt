package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.PlaybackPreferences
import com.example.data.local.PlaylistDao
import com.example.data.local.RoadTunesDatabase
import com.example.data.repository.MusicRepository
import com.example.data.repository.PlaylistOperationResult
import com.example.data.scanner.LocalMusicScanner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaylistRoomTest {

    private lateinit var context: Context
    private lateinit var db: RoadTunesDatabase
    private lateinit var playlistDao: PlaylistDao

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, RoadTunesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        playlistDao = db.playlistDao()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `createPlaylistWithTracks inserts playlist and ordered distinct tracks atomically`() = runTest {
        val playlistId = playlistDao.createPlaylistWithTracks(
            name = "Pacific Coast Highway",
            description = "Windows down classics",
            trackUris = listOf(
                "content://media/external/audio/media/10",
                "content://media/external/audio/media/20",
                "content://media/external/audio/media/10", // duplicate ignored
                "   " // blank ignored
            ),
            now = 1_000L
        )

        val observed = playlistDao.observePlaylistsWithTracks().first()
        assertEquals(1, observed.size)
        val item = observed.first()
        assertEquals(playlistId, item.playlist.id)
        assertEquals("Pacific Coast Highway", item.playlist.name)
        assertEquals("Windows down classics", item.playlist.description)
        assertEquals(1_000L, item.playlist.createdAt)
        assertEquals(1_000L, item.playlist.updatedAt)

        val ordered = item.trackRefs.sortedBy { it.position }
        assertEquals(2, ordered.size)
        assertEquals("content://media/external/audio/media/10", ordered[0].trackUri)
        assertEquals(0, ordered[0].position)
        assertEquals("content://media/external/audio/media/20", ordered[1].trackUri)
        assertEquals(1, ordered[1].position)
    }

    @Test
    fun `appendTracksToPlaylist appends sequentially, skips duplicates, and updates timestamp`() = runTest {
        val id = playlistDao.createPlaylistWithTracks(
            name = "Morning Commute",
            trackUris = listOf("content://audio/a"),
            now = 1_000L
        )

        val addedFirst = playlistDao.appendTracksToPlaylist(
            playlistId = id,
            trackUris = listOf("content://audio/a", "content://audio/b", "content://audio/c"),
            now = 2_000L
        )
        assertEquals(2, addedFirst)

        val addedDuplicateOnly = playlistDao.appendTracksToPlaylist(
            playlistId = id,
            trackUris = listOf("content://audio/b"),
            now = 3_000L
        )
        assertEquals(0, addedDuplicateOnly)

        val loaded = playlistDao.observePlaylistWithTracks(id).first()
        assertNotNull(loaded)
        assertEquals(2_000L, loaded!!.playlist.updatedAt)
        val ordered = loaded.trackRefs.sortedBy { it.position }
        assertEquals(listOf("content://audio/a", "content://audio/b", "content://audio/c"), ordered.map { it.trackUri })
        assertEquals(listOf(0, 1, 2), ordered.map { it.position })
    }

    @Test
    fun `findPlaylistByName is case-insensitive and updatePlaylistDetails updates name and description`() = runTest {
        val id = playlistDao.createPlaylistWithTracks(name = "Late Night Jazz", now = 1_000L)

        val found = playlistDao.findPlaylistByName("  late night jazz ")
        assertNotNull(found)
        assertEquals(id, found!!.id)

        playlistDao.updatePlaylistDetails(
            playlistId = id,
            name = "Midnight Jazz",
            description = "Smooth saxophone and piano",
            updatedAt = 2_500L
        )

        val updated = playlistDao.getPlaylistById(id)
        assertNotNull(updated)
        assertEquals("Midnight Jazz", updated!!.name)
        assertEquals("Smooth saxophone and piano", updated.description)
        assertEquals(2_500L, updated.updatedAt)
        assertNull(playlistDao.findPlaylistByName("Late Night Jazz"))
    }

    @Test
    fun `removeTrackAndReindex compacts positions and deletePlaylist cascades tracks`() = runTest {
        val id = playlistDao.createPlaylistWithTracks(
            name = "Workout",
            trackUris = listOf("content://audio/1", "content://audio/2", "content://audio/3"),
            now = 1_000L
        )

        val removed = playlistDao.removeTrackAndReindex(id, "content://audio/2", now = 2_000L)
        assertTrue(removed)

        val remaining = playlistDao.getTracksForPlaylist(id)
        assertEquals(listOf("content://audio/1", "content://audio/3"), remaining.map { it.trackUri })
        assertEquals(listOf(0, 1), remaining.map { it.position })

        playlistDao.deletePlaylist(id)
        assertNull(playlistDao.getPlaylistById(id))
        assertTrue(playlistDao.getTracksForPlaylist(id).isEmpty())
    }

    @Test
    fun `repository validates playlist naming rules and prevents duplicate names`() = runTest {
        val scanner = LocalMusicScanner(context, db.safDao())
        val prefs = PlaybackPreferences(context)
        val repository = MusicRepository(context, scanner, db, prefs)

        // Blank name rejected
        val blankResult = repository.createPlaylist("   ")
        assertTrue(blankResult is PlaylistOperationResult.Error)

        // Valid creation with initial song
        val created = repository.createPlaylist(
            name = "Road Trip",
            description = "Favorites for I-5",
            initialTrackUris = listOf("content://audio/100")
        )
        assertTrue(created is PlaylistOperationResult.Success)
        val playlistId = (created as PlaylistOperationResult.Success).playlistId
        assertEquals(1, created.addedCount)

        // Duplicate name rejected case-insensitively
        val duplicate = repository.createPlaylist("road trip")
        assertTrue(duplicate is PlaylistOperationResult.Error)

        // Adding tracks returns accurate newly added count
        val addRes = repository.addTracksToPlaylist(
            playlistId,
            listOf("content://audio/100", "content://audio/200", "content://audio/300")
        )
        assertTrue(addRes is PlaylistOperationResult.Success)
        assertEquals(2, (addRes as PlaylistOperationResult.Success).addedCount)

        // Renaming to valid new name succeeds
        val renameRes = repository.renamePlaylist(playlistId, "Interstate Mix", "Updated note")
        assertTrue(renameRes is PlaylistOperationResult.Success)
        val entity = playlistDao.getPlaylistById(playlistId)
        assertEquals("Interstate Mix", entity?.name)
        assertEquals("Updated note", entity?.description)
    }

    @Test
    fun `MIGRATION_1_2 preserves existing v1 playlists and tracks`() = runTest {
        val dbName = "migration_test_roadtunes.db"
        context.deleteDatabase(dbName)

        // Create a real SQLite v1 database matching RoadTunesDatabase version 1 schema
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `track_stats` (
                `uriString` TEXT NOT NULL,
                `isFavorite` INTEGER NOT NULL,
                `playCount` INTEGER NOT NULL,
                `lastPlayedAt` INTEGER NOT NULL,
                PRIMARY KEY(`uriString`)
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `playlists` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `name` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `playlist_tracks` (
                `playlistId` INTEGER NOT NULL,
                `trackUri` TEXT NOT NULL,
                `position` INTEGER NOT NULL,
                `addedAt` INTEGER NOT NULL,
                PRIMARY KEY(`playlistId`, `trackUri`),
                FOREIGN KEY(`playlistId`) REFERENCES `playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_tracks_playlistId_position` ON `playlist_tracks` (`playlistId`, `position`)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `saf_sources` (
                `uriString` TEXT NOT NULL,
                `isTree` INTEGER NOT NULL,
                `displayName` TEXT NOT NULL,
                `addedAt` INTEGER NOT NULL,
                PRIMARY KEY(`uriString`)
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cached_saf_tracks` (
                `uriString` TEXT NOT NULL,
                `sourceUriString` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `artist` TEXT NOT NULL,
                `album` TEXT NOT NULL,
                `genre` TEXT NOT NULL,
                `folderName` TEXT NOT NULL,
                `folderPath` TEXT NOT NULL,
                `durationMs` INTEGER NOT NULL,
                `trackNumber` INTEGER NOT NULL,
                `mimeType` TEXT NOT NULL,
                `formatLabel` TEXT NOT NULL,
                `dateAddedSec` INTEGER NOT NULL,
                PRIMARY KEY(`uriString`)
            )
            """.trimIndent()
        )
        sqlite.execSQL("INSERT INTO playlists (id, name, createdAt, updatedAt) VALUES (7, 'Legacy Road Mix', 1000, 2000)")
        sqlite.execSQL("INSERT INTO playlist_tracks (playlistId, trackUri, position, addedAt) VALUES (7, 'content://audio/legacy1', 0, 1500)")
        sqlite.version = 1
        sqlite.close()

        val migratedDb = Room.databaseBuilder(context, RoadTunesDatabase::class.java, dbName)
            .addMigrations(RoadTunesDatabase.MIGRATION_1_2, RoadTunesDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val loaded = migratedDb.playlistDao().observePlaylistsWithTracks().first()
            assertEquals(1, loaded.size)
            assertEquals(7L, loaded.first().playlist.id)
            assertEquals("Legacy Road Mix", loaded.first().playlist.name)
            assertEquals("", loaded.first().playlist.description)
            assertEquals(1, loaded.first().trackRefs.size)
            assertEquals("content://audio/legacy1", loaded.first().trackRefs.first().trackUri)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
