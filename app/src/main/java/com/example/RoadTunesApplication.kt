package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.data.id3.CoverArtFetcher
import com.example.data.id3.Id3ArtworkUpdater
import com.example.data.local.PlaybackPreferences
import com.example.data.local.RoadTunesDatabase
import com.example.data.lyrics.LyricsRepository
import com.example.data.repository.MusicRepository
import com.example.data.scanner.LocalMusicScanner
import com.example.playback.PlaybackController
import com.example.ui.artwork.AudioArtworkFetcher
import com.example.ui.artwork.TrackImageKeyer

class RoadTunesApplication : Application(), ImageLoaderFactory {

    val database: RoadTunesDatabase by lazy {
        RoadTunesDatabase.getInstance(this)
    }

    val playbackPreferences: PlaybackPreferences by lazy {
        PlaybackPreferences(this)
    }

    val musicScanner: LocalMusicScanner by lazy {
        LocalMusicScanner(this, database.safDao())
    }

    val coverArtFetcher: CoverArtFetcher by lazy {
        CoverArtFetcher(this)
    }

    val id3ArtworkUpdater: Id3ArtworkUpdater by lazy {
        Id3ArtworkUpdater(this)
    }

    val lyricsRepository: LyricsRepository by lazy {
        LyricsRepository(this, database.safDao())
    }

    val musicRepository: MusicRepository by lazy {
        MusicRepository(
            context = this,
            scanner = musicScanner,
            database = database,
            preferences = playbackPreferences
        )
    }

    val playbackController: PlaybackController by lazy {
        PlaybackController(this, musicRepository)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                coil.memory.MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .components {
                add(TrackImageKeyer())
                add(AudioArtworkFetcher.Factory(this@RoadTunesApplication))
            }
            .crossfade(false)
            .build()
    }
}
