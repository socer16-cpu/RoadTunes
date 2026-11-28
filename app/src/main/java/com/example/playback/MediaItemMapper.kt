package com.example.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.model.Track

object MediaItemMapper {

    const val EXTRA_DURATION_MS = "roadtunes_duration_ms"
    const val EXTRA_FORMAT_LABEL = "roadtunes_format_label"
    const val EXTRA_FOLDER_NAME = "roadtunes_folder_name"
    const val EXTRA_GENRE = "roadtunes_genre"

    fun Track.toMediaItem(embeddedArtBytes: ByteArray? = null): MediaItem {
        val extras = Bundle().apply {
            putLong(EXTRA_DURATION_MS, durationMs)
            putString(EXTRA_FORMAT_LABEL, formatLabel)
            putString(EXTRA_FOLDER_NAME, folderName)
            putString(EXTRA_GENRE, genre)
        }

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setGenre(genre)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .setExtras(extras)

        if (trackNumber > 0) {
            metadataBuilder.setTrackNumber(trackNumber)
        }
        if (embeddedArtBytes != null) {
            metadataBuilder.setArtworkData(embeddedArtBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        } else if (!albumArtUriString.isNullOrBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(albumArtUriString))
        }

        return MediaItem.Builder()
            .setMediaId(uriString)
            .setUri(Uri.parse(uriString))
            .setMimeType(mimeType.ifBlank { null })
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    fun browsableFolderItem(
        mediaId: String,
        title: String,
        subtitle: String? = null,
        mediaType: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        artworkUriString: String? = null
    ): MediaItem {
        val builder = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)

        if (!artworkUriString.isNullOrBlank()) {
            builder.setArtworkUri(Uri.parse(artworkUriString))
        }

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(builder.build())
            .build()
    }
}
