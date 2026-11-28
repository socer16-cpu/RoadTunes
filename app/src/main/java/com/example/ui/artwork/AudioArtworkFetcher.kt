package com.example.ui.artwork

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.graphics.drawable.toDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import coil.size.pxOrElse
import com.example.model.Track
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

class TrackImageKeyer : Keyer<Track> {
    override fun key(data: Track, options: Options): String {
        val reqW = options.size.width.pxOrElse { 512 }
        val reqH = options.size.height.pxOrElse { 512 }
        val bucket = maxOf(reqW, reqH).coerceAtMost(1024)
        return "track_art:${data.uriString}:${data.albumArtUriString.orEmpty()}:v${data.artworkVersion}:s$bucket"
    }
}

class AudioArtworkFetcher(
    private val context: Context,
    private val track: Track,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val negativeKey = "${track.uriString}:v${track.artworkVersion}"
        if (noArtworkKeys.contains(negativeKey)) return null

        val targetWidth = options.size.width.pxOrElse { 512 }.coerceIn(64, 1024)
        val targetHeight = options.size.height.pxOrElse { 512 }.coerceIn(64, 1024)

        // 1. Try embedded artwork directly from audio tags (downsampled to target dimensions)
        val embeddedBytes = retrieverSemaphore.withPermit {
            extractEmbeddedBytes(track.uriString)
        }
        if (embeddedBytes != null) {
            val bitmap = decodeDownsampledByteArray(embeddedBytes, targetWidth, targetHeight)
            if (bitmap != null) {
                return DrawableResult(
                    drawable = bitmap.toDrawable(context.resources),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }

        // 2. Fallback to MediaStore album art URI if available (downsampled)
        val albumArtStr = track.albumArtUriString
        if (!albumArtStr.isNullOrBlank()) {
            val bitmap = runCatching {
                val uri = Uri.parse(albumArtStr)
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                bytes?.let { decodeDownsampledByteArray(it, targetWidth, targetHeight) }
            }.getOrNull()
            if (bitmap != null) {
                return DrawableResult(
                    drawable = bitmap.toDrawable(context.resources),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }

        if (noArtworkKeys.size > 4096) {
            noArtworkKeys.clear()
        }
        noArtworkKeys.add(negativeKey)
        return null
    }

    private fun decodeDownsampledByteArray(
        bytes: ByteArray,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqWidth, reqHeight)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun extractEmbeddedBytes(uriString: String): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(uriString))
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<Track> {
        override fun create(data: Track, options: Options, imageLoader: ImageLoader): Fetcher {
            return AudioArtworkFetcher(context, data, options)
        }
    }

    companion object {
        private val retrieverSemaphore = Semaphore(permits = 4)
        private val noArtworkKeys = ConcurrentHashMap.newKeySet<String>()
    }
}
