package com.example.data.id3

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.min

data class CoverArtCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val sourceLabel: String,
    val imageUrl: String? = null,
    val localBytes: ByteArray? = null
)

class CoverArtFetcher(private val context: Context) {

    companion object {
        private const val USER_AGENT = "RoadTunes/1.0 (Android Local Music Player)"
        private const val MAX_ART_DIM_PX = 600
        private const val CONNECT_TIMEOUT_MS = 8000
        private const val READ_TIMEOUT_MS = 10000
    }

    /**
     * Searches for album cover art candidates:
     * 1. Checks local sibling tracks in the same album or folder (works 100% offline).
     * 2. Queries iTunes Search API (high-res 600x600 artwork, no API key required).
     * 3. Falls back to MusicBrainz + Cover Art Archive if needed.
     */
    suspend fun searchCandidates(
        title: String,
        artist: String,
        album: String,
        siblingTracks: List<Track> = emptyList(),
        extractLocalArt: (String) -> ByteArray? = { null }
    ): List<CoverArtCandidate> = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<CoverArtCandidate>()

        // 1. Offline local album/folder match first
        for (sibling in siblingTracks) {
            val bytes = extractLocalArt(sibling.uriString)
            if (bytes != null && bytes.isNotEmpty()) {
                candidates.add(
                    CoverArtCandidate(
                        id = "local_${sibling.uriString}",
                        title = sibling.album.ifBlank { sibling.title },
                        artist = sibling.artist,
                        sourceLabel = "Local Album Match",
                        localBytes = bytes
                    )
                )
                break
            }
        }

        // 2. Online iTunes Search API (album first, then song)
        val cleanArtist = artist.takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty()
        val cleanAlbum = album.takeUnless { it.equals("Unknown Album", ignoreCase = true) }.orEmpty()
        val cleanTitle = title.trim()

        val primaryQuery = listOf(cleanArtist, cleanAlbum.ifBlank { cleanTitle })
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { cleanTitle }

        if (primaryQuery.isNotBlank()) {
            candidates.addAll(queryItunes(primaryQuery, entity = "album", limit = 5))
            if (candidates.none { it.imageUrl != null } && cleanTitle.isNotBlank()) {
                val songQuery = listOf(cleanArtist, cleanTitle)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                candidates.addAll(queryItunes(songQuery, entity = "song", limit = 4))
            }
        }

        // 3. MusicBrainz + Cover Art Archive fallback
        if (candidates.none { it.imageUrl != null } && primaryQuery.isNotBlank()) {
            candidates.addAll(queryMusicBrainz(cleanArtist, cleanAlbum.ifBlank { cleanTitle }))
        }

        candidates.distinctBy { it.imageUrl ?: it.id }
    }

    suspend fun downloadAndNormalizeJpeg(candidate: CoverArtCandidate): ByteArray? =
        withContext(Dispatchers.IO) {
            val rawBytes = candidate.localBytes ?: candidate.imageUrl?.let { downloadBytes(it) }
            if (rawBytes == null || rawBytes.isEmpty()) return@withContext null
            normalizeToId3Jpeg(rawBytes)
        }

    suspend fun loadAndNormalizeUriJpeg(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext null
        normalizeToId3Jpeg(raw)
    }

    fun normalizeToId3Jpeg(rawBytes: ByteArray): ByteArray? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (bounds.outWidth / (sampleSize * 2) >= MAX_ART_DIM_PX &&
                bounds.outHeight / (sampleSize * 2) >= MAX_ART_DIM_PX
            ) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts) ?: return null

            val scale = min(
                MAX_ART_DIM_PX.toFloat() / decoded.width.toFloat(),
                MAX_ART_DIM_PX.toFloat() / decoded.height.toFloat()
            ).coerceAtMost(1f)

            val finalBitmap = if (scale < 1f) {
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }

            val out = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
            finalBitmap.recycle()
            out.toByteArray()
        }.getOrNull()
    }

    private fun queryItunes(term: String, entity: String, limit: Int): List<CoverArtCandidate> {
        val encoded = URLEncoder.encode(term, "UTF-8")
        val urlStr = "https://itunes.apple.com/search?term=$encoded&media=music&entity=$entity&limit=$limit"
        val body = fetchString(urlStr) ?: return emptyList()

        return runCatching {
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return emptyList()
            val list = mutableListOf<CoverArtCandidate>()
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val art100 = item.optString("artworkUrl100").takeIf { it.isNotBlank() } ?: continue
                val hiResUrl = art100
                    .replace("100x100bb", "600x600bb")
                    .replace("100x100-", "600x600-")
                val albumTitle = item.optString("collectionName")
                    .ifBlank { item.optString("trackName") }
                    .ifBlank { term }
                val artistName = item.optString("artistName").ifBlank { "Unknown Artist" }
                list.add(
                    CoverArtCandidate(
                        id = "itunes_${item.optLong("collectionId", i.toLong())}_$i",
                        title = albumTitle,
                        artist = artistName,
                        sourceLabel = "iTunes Cover Art",
                        imageUrl = hiResUrl
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun queryMusicBrainz(artist: String, releaseTitle: String): List<CoverArtCandidate> {
        val lucene = buildString {
            if (releaseTitle.isNotBlank()) append("release:\"$releaseTitle\"")
            if (artist.isNotBlank()) {
                if (isNotEmpty()) append(" AND ")
                append("artist:\"$artist\"")
            }
        }.ifBlank { return emptyList() }

        val encoded = URLEncoder.encode(lucene, "UTF-8")
        val urlStr = "https://musicbrainz.org/ws/2/release/?query=$encoded&fmt=json&limit=3"
        val body = fetchString(urlStr) ?: return emptyList()

        return runCatching {
            val root = JSONObject(body)
            val releases = root.optJSONArray("releases") ?: return emptyList()
            val list = mutableListOf<CoverArtCandidate>()
            for (i in 0 until releases.length()) {
                val rel = releases.optJSONObject(i) ?: continue
                val mbid = rel.optString("id").takeIf { it.isNotBlank() } ?: continue
                val relTitle = rel.optString("title").ifBlank { releaseTitle }
                val credits = rel.optJSONArray("artist-credit")
                val relArtist = credits?.optJSONObject(0)?.optString("name").orEmpty()
                    .ifBlank { artist.ifBlank { "Unknown Artist" } }
                list.add(
                    CoverArtCandidate(
                        id = "caa_$mbid",
                        title = relTitle,
                        artist = relArtist,
                        sourceLabel = "Cover Art Archive",
                        imageUrl = "https://coverartarchive.org/release/$mbid/front-500"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun fetchString(urlStr: String): String? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun downloadBytes(urlStr: String): ByteArray? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { it.readBytes() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
