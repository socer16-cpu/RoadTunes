package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ExcludedFolderEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.data.local.PlaybackPreferences
import com.example.data.local.RoadTunesDatabase
import com.example.data.local.TrackStatsEntity
import com.example.data.repository.AudioExclusionEngine
import com.example.model.AudioExclusionSettings
import com.example.model.AudioSourceType
import com.example.model.Track
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AudioExclusionTest {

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

    private fun sampleTrack(
        id: Long,
        title: String = "Track $id",
        folderName: String = "Music",
        folderPath: String = "Music",
        durationMs: Long = 210_000L,
        canonicalPath: String? = "primary:${folderPath.trim('/').lowercase()}/track_$id.mp3",
        isRingtone: Boolean = false,
        isNotification: Boolean = false,
        isAlarm: Boolean = false,
        isRecording: Boolean = false
    ): Track = Track(
        uriString = "content://media/external/audio/media/$id",
        mediaStoreId = id,
        title = title,
        artist = "Road Artist",
        album = "Highway Album",
        albumId = 10L,
        genre = "Rock",
        folderName = folderName,
        folderPath = folderPath,
        durationMs = durationMs,
        trackNumber = id.toInt(),
        mimeType = "audio/mpeg",
        formatLabel = "MP3",
        dateAddedSec = 1_700_000_000L,
        sourceType = AudioSourceType.MEDIA_STORE,
        albumArtUriString = null,
        canonicalPath = canonicalPath,
        isRingtone = isRingtone,
        isNotification = isNotification,
        isAlarm = isAlarm,
        isRecording = isRecording
    )

    @Test
    fun `default automatic filter settings match specification`() {
        val defaults = AudioExclusionSettings()
        assertTrue(defaults.excludeRingtoneFolders)
        assertTrue(defaults.excludeNotificationFolders)
        assertTrue(defaults.excludeAlarmFolders)
        assertFalse(defaults.excludeVoiceRecordingFolders)
        assertFalse(defaults.excludeShortAudio)
        assertEquals(30, defaults.minDurationSeconds)
        assertEquals(listOf(15, 30, 60, 90), AudioExclusionSettings.PRESET_DURATIONS_SEC)
    }

    @Test
    fun `automatic filters exclude ringtones, notifications, and alarms by default while keeping voice recordings and short clips until enabled`() {
        val musicTrack = sampleTrack(1, title = "Highway Song", folderPath = "Music/Rock", durationMs = 240_000L)
        val ringtoneTrack = sampleTrack(2, title = "Pixel Ring", folderName = "Ringtones", folderPath = "Ringtones", durationMs = 25_000L)
        val notificationTrack = sampleTrack(3, title = "Ping", folderName = "Notifications", folderPath = "Notifications", durationMs = 4_000L)
        val alarmTrack = sampleTrack(4, title = "Morning Bell", folderName = "Alarms", folderPath = "Alarms/Custom", durationMs = 40_000L)
        val recordingTrack = sampleTrack(5, title = "Meeting Note", folderName = "Recordings", folderPath = "Recordings/Voice Recorder", durationMs = 120_000L)
        val shortTrack = sampleTrack(6, title = "Intro Skit", folderName = "Rock", folderPath = "Music/Rock", durationMs = 12_000L)

        val all = listOf(musicTrack, ringtoneTrack, notificationTrack, alarmTrack, recordingTrack, shortTrack)

        // Default settings: ringtones, notifications, alarms excluded; recordings & short clips kept
        val defaultEval = AudioExclusionEngine.evaluate(
            allScannedTracks = all,
            excludedTracks = emptyList(),
            excludedFolders = emptyList(),
            settings = AudioExclusionSettings()
        )
        assertEquals(
            listOf(musicTrack.uriString, recordingTrack.uriString, shortTrack.uriString),
            defaultEval.activeTracks.map { it.uriString }
        )
        assertEquals(3, defaultEval.summary.totalExcludedFileCount)
        assertEquals(1, defaultEval.summary.autoRingtoneCount)
        assertEquals(1, defaultEval.summary.autoNotificationCount)
        assertEquals(1, defaultEval.summary.autoAlarmCount)
        assertEquals(0, defaultEval.summary.autoVoiceRecordingCount)
        assertEquals(0, defaultEval.summary.autoShortDurationCount)

        // Enable voice recording exclusion and 15-second minimum duration
        val strictEval = AudioExclusionEngine.evaluate(
            allScannedTracks = all,
            excludedTracks = emptyList(),
            excludedFolders = emptyList(),
            settings = AudioExclusionSettings(
                excludeVoiceRecordingFolders = true,
                excludeShortAudio = true,
                minDurationSeconds = 15
            )
        )
        assertEquals(listOf(musicTrack.uriString), strictEval.activeTracks.map { it.uriString })
        assertEquals(5, strictEval.summary.totalExcludedFileCount)
        assertEquals(1, strictEval.summary.autoVoiceRecordingCount)
        assertEquals(1, strictEval.summary.autoShortDurationCount)

        // Custom minimum duration of 45 seconds excludes 40s track when alarm filter is off
        val customDurationEval = AudioExclusionEngine.evaluate(
            allScannedTracks = listOf(musicTrack, alarmTrack, shortTrack),
            excludedTracks = emptyList(),
            excludedFolders = emptyList(),
            settings = AudioExclusionSettings(
                excludeAlarmFolders = false,
                excludeShortAudio = true,
                minDurationSeconds = 45
            )
        )
        assertEquals(listOf(musicTrack.uriString), customDurationEval.activeTracks.map { it.uriString })
        assertEquals(2, customDurationEval.summary.autoShortDurationCount)
    }

    @Test
    fun `individual file exclusion matches by URI, canonical path, or MediaStore ID across rescans`() {
        val originalTrack = sampleTrack(
            id = 101,
            title = "Bonus Track",
            folderPath = "Music/Extras",
            canonicalPath = "primary:music/extras/bonus.mp3"
        )
        // Simulate re-indexed track after reboot with a new URI/ID but same persistent canonical path
        val reindexedTrack = sampleTrack(
            id = 999,
            title = "Bonus Track",
            folderPath = "Music/Extras",
            canonicalPath = "primary:music/extras/bonus.mp3"
        )
        val keepTrack = sampleTrack(id = 102, title = "Keep Me", folderPath = "Music/Extras")

        val excludedEntity = ExcludedTrackEntity(
            uriString = originalTrack.uriString,
            canonicalPath = originalTrack.canonicalPath.orEmpty(),
            mediaStoreId = originalTrack.mediaStoreId,
            title = originalTrack.title,
            artist = originalTrack.artist,
            album = originalTrack.album,
            folderName = originalTrack.folderName,
            folderPath = originalTrack.folderPath,
            durationMs = originalTrack.durationMs,
            formatLabel = originalTrack.formatLabel
        )

        val eval = AudioExclusionEngine.evaluate(
            allScannedTracks = listOf(reindexedTrack, keepTrack),
            excludedTracks = listOf(excludedEntity),
            excludedFolders = emptyList(),
            settings = AudioExclusionSettings()
        )
        assertEquals(listOf(keepTrack.uriString), eval.activeTracks.map { it.uriString })
        assertEquals(1, eval.summary.totalExcludedFileCount)
    }

    @Test
    fun `folder exclusion normalizes paths and excludes nested subfolders including newly discovered files`() {
        assertEquals("music/podcasts", AudioExclusionEngine.normalizeFolderPath("/storage/emulated/0/Music/Podcasts/"))
        assertEquals("music/podcasts", AudioExclusionEngine.normalizeFolderPath("primary:Music/Podcasts"))
        assertEquals("music/podcasts", AudioExclusionEngine.normalizeFolderPath("Music/Podcasts/"))

        val rootPodcast = sampleTrack(1, folderName = "Podcasts", folderPath = "Music/Podcasts")
        val nestedPodcast = sampleTrack(2, folderName = "Season 2", folderPath = "/storage/emulated/0/Music/Podcasts/Season 2")
        val newlyDiscoveredDeep = sampleTrack(3, folderName = "Bonus", folderPath = "Music/Podcasts/Season 2/Bonus")
        val siblingFolder = sampleTrack(4, folderName = "Podcasts2", folderPath = "Music/Podcasts2")
        val rockMusic = sampleTrack(5, folderName = "Rock", folderPath = "Music/Rock")

        val all = listOf(rootPodcast, nestedPodcast, newlyDiscoveredDeep, siblingFolder, rockMusic)

        // Pre-confirmation count includes folder + subfolders, not similarly named sibling
        assertEquals(3, AudioExclusionEngine.countAffectedTracksInFolder(all, "Music/Podcasts"))

        val excludedFolder = ExcludedFolderEntity(
            normalizedPath = AudioExclusionEngine.normalizeFolderPath("Music/Podcasts"),
            displayPath = "Music/Podcasts",
            folderName = "Podcasts"
        )
        val eval = AudioExclusionEngine.evaluate(
            allScannedTracks = all,
            excludedTracks = emptyList(),
            excludedFolders = listOf(excludedFolder),
            settings = AudioExclusionSettings()
        )

        assertEquals(listOf(siblingFolder.uriString, rockMusic.uriString), eval.activeTracks.map { it.uriString })
        assertEquals(3, eval.summary.totalExcludedFileCount)
        assertEquals(3, eval.summary.excludedFolders.first().affectedFileCount)
    }

    @Test
    fun `excluding and restoring a track preserves playlist membership, favorites, and listening history`() = runTest {
        val playlistDao = db.playlistDao()
        val statsDao = db.trackStatsDao()
        val exclusionDao = db.exclusionDao()

        val track = sampleTrack(55, title = "Desert Drive", folderPath = "Music/Road")
        val playlistId = playlistDao.createPlaylistWithTracks(
            name = "Route 66",
            trackUris = listOf(track.uriString),
            now = 1_000L
        )
        statsDao.upsertStats(
            TrackStatsEntity(
                uriString = track.uriString,
                isFavorite = true,
                playCount = 9,
                lastPlayedAt = 5_000L
            )
        )

        // Exclude the track
        exclusionDao.upsertExcludedTrack(
            ExcludedTrackEntity(
                uriString = track.uriString,
                canonicalPath = track.canonicalPath.orEmpty(),
                mediaStoreId = track.mediaStoreId,
                title = track.title,
                artist = track.artist,
                album = track.album,
                folderName = track.folderName,
                folderPath = track.folderPath
            )
        )

        // Track is hidden from active evaluation
        val hiddenEval = AudioExclusionEngine.evaluate(
            allScannedTracks = listOf(track),
            excludedTracks = exclusionDao.getAllExcludedTracks(),
            excludedFolders = emptyList(),
            settings = AudioExclusionSettings()
        )
        assertTrue(hiddenEval.activeTracks.isEmpty())

        // Playlist membership, favorite flag, and play history remain untouched in Room
        assertEquals(listOf(track.uriString), playlistDao.getTrackUrisForPlaylist(playlistId))
        val preservedStats = statsDao.getStatsForUri(track.uriString)
        assertNotNull(preservedStats)
        assertTrue(preservedStats!!.isFavorite)
        assertEquals(9, preservedStats.playCount)
        assertEquals(5_000L, preservedStats.lastPlayedAt)

        // Restore the track -> active again with all metadata intact
        exclusionDao.deleteExcludedTrack(track.uriString)
        val restoredEval = AudioExclusionEngine.evaluate(
            allScannedTracks = listOf(track),
            excludedTracks = exclusionDao.getAllExcludedTracks(),
            excludedFolders = emptyList(),
            settings = AudioExclusionSettings()
        )
        assertEquals(listOf(track.uriString), restoredEval.activeTracks.map { it.uriString })
    }

    @Test
    fun `PlaybackPreferences persists AudioExclusionSettings changes`() = runTest {
        val prefs = PlaybackPreferences(context)
        val custom = AudioExclusionSettings(
            excludeRingtoneFolders = false,
            excludeNotificationFolders = true,
            excludeAlarmFolders = false,
            excludeVoiceRecordingFolders = true,
            excludeShortAudio = true,
            minDurationSeconds = 75
        )
        prefs.saveAudioExclusionSettings(custom)
        assertEquals(custom, prefs.getAudioExclusionSettings())
    }

    @Test
    fun `MIGRATION_2_3 creates exclusion tables while preserving v2 playlists and stats`() = runTest {
        val dbName = "migration_2_3_roadtunes.db"
        context.deleteDatabase(dbName)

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
                `description` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_playlists_updatedAt` ON `playlists` (`updatedAt`)")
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
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_playlist_tracks_trackUri` ON `playlist_tracks` (`trackUri`)")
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
        sqlite.execSQL("INSERT INTO playlists (id, name, description, createdAt, updatedAt) VALUES (3, 'Cruise Mix', 'Night drive', 1000, 2000)")
        sqlite.execSQL("INSERT INTO playlist_tracks (playlistId, trackUri, position, addedAt) VALUES (3, 'content://audio/track1', 0, 1500)")
        sqlite.execSQL("INSERT INTO track_stats (uriString, isFavorite, playCount, lastPlayedAt) VALUES ('content://audio/track1', 1, 7, 3000)")
        sqlite.version = 2
        sqlite.close()

        val migratedDb = Room.databaseBuilder(context, RoadTunesDatabase::class.java, dbName)
            .addMigrations(RoadTunesDatabase.MIGRATION_1_2, RoadTunesDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            // Existing v2 data intact
            val playlists = migratedDb.playlistDao().observePlaylistsWithTracks().first()
            assertEquals(1, playlists.size)
            assertEquals("Cruise Mix", playlists.first().playlist.name)
            val stats = migratedDb.trackStatsDao().getStatsForUri("content://audio/track1")
            assertEquals(7, stats?.playCount)

            // New v3 exclusion tables operational
            migratedDb.exclusionDao().upsertExcludedFolder(
                ExcludedFolderEntity(
                    normalizedPath = "recordings/voice",
                    displayPath = "Recordings/Voice",
                    folderName = "Voice"
                )
            )
            val folders = migratedDb.exclusionDao().getAllExcludedFolders()
            assertEquals(1, folders.size)
            assertEquals("recordings/voice", folders.first().normalizedPath)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
