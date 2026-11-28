package com.example.data.scanner

import com.example.model.AudioSourceType
import com.example.model.Track
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlin.math.abs

data class ScannedTrackCandidate(
    val track: Track,
    val canonicalPath: String? = null,
    val fileName: String? = null,
    val fileSizeBytes: Long = 0L,
    val resolvedMediaStoreId: Long? = track.mediaStoreId
)

object TrackDeduplicator {

    private val emulatedStorageRegex = Regex("""^/storage/emulated/\d+/""", RegexOption.IGNORE_CASE)
    private val sdcardAliasRegex = Regex("""^/(?:sdcard|mnt/sdcard)/""", RegexOption.IGNORE_CASE)
    private val externalVolumeRegex = Regex("""^/storage/([^/]+)/(.+)$""", RegexOption.IGNORE_CASE)
    private val mediaDocAudioIdRegex = Regex("""audio:(\d+)$""", RegexOption.IGNORE_CASE)

    /**
     * Normalizes a MediaStore file path or RELATIVE_PATH + DISPLAY_NAME into a volume-qualified
     * lowercase canonical path (e.g. "primary:music/rock/song.mp3") so it matches SAF document IDs.
     */
    fun canonicalPathFromMediaStore(
        dataPath: String?,
        relativePath: String?,
        displayName: String?
    ): String? {
        val rawData = dataPath?.trim().orEmpty()
        if (rawData.isNotEmpty()) {
            val normalizedSlash = rawData.replace('\\', '/')
            if (emulatedStorageRegex.containsMatchIn(normalizedSlash)) {
                val rel = normalizedSlash.replaceFirst(emulatedStorageRegex, "").trimStart('/')
                if (rel.isNotEmpty()) return "primary:${rel.lowercase()}"
            }
            if (sdcardAliasRegex.containsMatchIn(normalizedSlash)) {
                val rel = normalizedSlash.replaceFirst(sdcardAliasRegex, "").trimStart('/')
                if (rel.isNotEmpty()) return "primary:${rel.lowercase()}"
            }
            val volumeMatch = externalVolumeRegex.matchEntire(normalizedSlash)
            if (volumeMatch != null) {
                val volume = volumeMatch.groupValues[1].lowercase()
                val rel = volumeMatch.groupValues[2].trimStart('/').lowercase()
                if (rel.isNotEmpty()) return "$volume:$rel"
            }
        }

        val name = displayName?.trim().orEmpty()
        if (name.isNotEmpty()) {
            val relDir = relativePath?.trim()?.replace('\\', '/')?.trim('/')?.lowercase().orEmpty()
            return if (relDir.isNotEmpty()) {
                "primary:$relDir/${name.lowercase()}"
            } else {
                "primary:${name.lowercase()}"
            }
        }
        return null
    }

    /**
     * Extracts a canonical volume-qualified relative path from an Android SAF document/tree URI
     * (e.g., ".../document/primary%3AMusic%2FSong.mp3" -> "primary:music/song.mp3").
     */
    fun canonicalPathFromSafUri(uriString: String): String? {
        val docMarker = "/document/"
        val markerIdx = uriString.lastIndexOf(docMarker)
        if (markerIdx < 0) return null
        val encodedDocId = uriString.substring(markerIdx + docMarker.length)
            .substringBefore('?')
            .substringBefore('#')
        if (encodedDocId.isBlank()) return null

        val decoded = runCatching {
            URLDecoder.decode(encodedDocId, StandardCharsets.UTF_8.name())
        }.getOrDefault(encodedDocId).replace('\\', '/').trim()

        val colonIdx = decoded.indexOf(':')
        if (colonIdx <= 0 || colonIdx >= decoded.lastIndex) return null
        val prefix = decoded.substring(0, colonIdx).lowercase()
        // Ignore non-filesystem providers like "audio:1234" or "msf:567"
        if (prefix == "audio" || prefix == "msf" || prefix == "raw") return null

        val rel = decoded.substring(colonIdx + 1).trimStart('/').lowercase()
        if (rel.isEmpty()) return null
        return "$prefix:$rel"
    }

    /**
     * Extracts a MediaStore audio ID if a SAF URI came from Android's MediaDocumentsProvider
     * (e.g., "content://com.android.providers.media.documents/document/audio%3A12345").
     */
    fun mediaStoreIdFromSafUri(uriString: String): Long? {
        val docMarker = "/document/"
        val markerIdx = uriString.lastIndexOf(docMarker)
        if (markerIdx < 0) return null
        val encodedDocId = uriString.substring(markerIdx + docMarker.length)
            .substringBefore('?')
            .substringBefore('#')
        val decoded = runCatching {
            URLDecoder.decode(encodedDocId, StandardCharsets.UTF_8.name())
        }.getOrDefault(encodedDocId)
        val match = mediaDocAudioIdRegex.find(decoded) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    /**
     * Deduplicates scanned tracks across MediaStore and SAF sources while keeping MediaStore
     * tracks primary. Prevents the same physical audio file from appearing twice when discovered
     * by both MediaStore and SAF (or overlapping SAF folders/file picks).
     */
    fun deduplicate(candidates: List<ScannedTrackCandidate>): List<Track> {
        if (candidates.isEmpty()) return emptyList()

        // Ensure MediaStore candidates are processed before SAF candidates
        val ordered = candidates.sortedBy {
            if (it.track.sourceType == AudioSourceType.MEDIA_STORE) 0 else 1
        }

        val accepted = mutableListOf<ScannedTrackCandidate>()
        val seenUris = HashSet<String>(ordered.size)
        val seenMediaIds = HashSet<Long>(ordered.size)
        val seenPaths = HashSet<String>(ordered.size)
        val seenFileNameAndSize = HashSet<String>(ordered.size)

        for (candidate in ordered) {
            val track = candidate.track
            if (!seenUris.add(track.uriString)) continue

            val mediaId = candidate.resolvedMediaStoreId
            if (mediaId != null && !seenMediaIds.add(mediaId)) continue

            val pathKey = candidate.canonicalPath?.takeIf { it.isNotBlank() }
            if (pathKey != null && !seenPaths.add(pathKey)) continue

            val normFileName = candidate.fileName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val nameSizeKey = if (normFileName != null && candidate.fileSizeBytes > 0L) {
                "$normFileName|${candidate.fileSizeBytes}"
            } else null
            if (nameSizeKey != null && !seenFileNameAndSize.add(nameSizeKey)) continue

            // Fallback metadata check for SAF tracks whose provider uses opaque URIs/sizes
            if (track.sourceType == AudioSourceType.SAF && isMetadataDuplicate(candidate, accepted)) {
                continue
            }

            accepted.add(candidate)
        }

        return accepted
            .map { it.track }
            .sortedWith(
                compareBy<Track> { it.title.lowercase() }.thenBy { it.artist.lowercase() }
            )
    }

    private fun isMetadataDuplicate(
        candidate: ScannedTrackCandidate,
        accepted: List<ScannedTrackCandidate>
    ): Boolean {
        val t = candidate.track
        val title = normalizeMeta(t.title)
        if (title.isEmpty()) return false
        val artist = normalizeMeta(t.artist)
        val album = normalizeMeta(t.album)
        val format = t.formatLabel.trim().lowercase()
        val candidateFile = candidate.fileName?.trim()?.lowercase()

        for (existing in accepted) {
            val e = existing.track
            if (e.formatLabel.trim().lowercase() != format) continue
            if (t.durationMs > 0L && e.durationMs > 0L && abs(t.durationMs - e.durationMs) > 2_000L) {
                continue
            }

            val existingFile = existing.fileName?.trim()?.lowercase()
            if (!candidateFile.isNullOrEmpty() && candidateFile == existingFile) {
                return true
            }

            if (normalizeMeta(e.title) != title) continue
            val existingArtist = normalizeMeta(e.artist)
            val artistMatches = artist == existingArtist ||
                isUnknown(artist) || isUnknown(existingArtist)
            if (!artistMatches) continue

            val existingAlbum = normalizeMeta(e.album)
            val albumMatches = album == existingAlbum ||
                isUnknown(album) || isUnknown(existingAlbum) ||
                album == normalizeMeta(t.folderName) || existingAlbum == normalizeMeta(e.folderName)
            if (albumMatches) {
                return true
            }
        }
        return false
    }

    private fun normalizeMeta(value: String): String =
        value.trim().lowercase().replace(Regex("""\s+"""), " ")

    private fun isUnknown(normalized: String): Boolean =
        normalized.isEmpty() ||
            normalized == "unknown" ||
            normalized == "unknown artist" ||
            normalized == "unknown album" ||
            normalized == "<unknown>"
}
