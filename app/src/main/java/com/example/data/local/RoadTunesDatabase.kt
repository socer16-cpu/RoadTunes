package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackStatsEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        SafSourceEntity::class,
        CachedSafTrackEntity::class,
        ExcludedTrackEntity::class,
        ExcludedFolderEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class RoadTunesDatabase : RoomDatabase() {
    abstract fun trackStatsDao(): TrackStatsDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun safDao(): SafDao
    abstract fun exclusionDao(): ExclusionDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE playlists ADD COLUMN description TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playlists_updatedAt ON playlists(updatedAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_playlist_tracks_trackUri ON playlist_tracks(trackUri)")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `excluded_tracks` (
                        `uriString` TEXT NOT NULL,
                        `canonicalPath` TEXT NOT NULL,
                        `mediaStoreId` INTEGER,
                        `title` TEXT NOT NULL,
                        `artist` TEXT NOT NULL,
                        `album` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `folderPath` TEXT NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `formatLabel` TEXT NOT NULL,
                        `excludedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`uriString`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_excluded_tracks_canonicalPath` ON `excluded_tracks` (`canonicalPath`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `excluded_folders` (
                        `normalizedPath` TEXT NOT NULL,
                        `displayPath` TEXT NOT NULL,
                        `folderName` TEXT NOT NULL,
                        `excludedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedPath`)
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: RoadTunesDatabase? = null

        fun getInstance(context: Context): RoadTunesDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RoadTunesDatabase::class.java,
                    "roadtunes_local.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
