package com.example.data.lyrics

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.SafDao
import com.example.model.AudioSourceType
import com.example.model.LyricsSource
import com.example.model.Track
import com.example.model.TrackLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.math.abs

sealed interface LyricsFetchResult {
    data class Found(val lyrics: TrackLyrics) : LyricsFetchResult
    data class NotFound(val message: String, val isError: Boolean = false) : LyricsFetchResult
}

class LyricsRepository(
    private val context: Context,
    private val safDao: SafDao
) {
    private val cacheDir: File by lazy {
        File(context.filesDir, "lyrics_cache").apply { mkdirs() }
    }

    /**
     * Loads lyrics using the offline-first cascade:
     * 1. Cached lyrics in app-private storage (unless [forceOnline] or [localOnly])
     * 2. Local .lrc sidecar files (same folder via MediaStore/filesystem + SAF folders)
     * 3. Embedded ID3v2 USLT/SYLT lyrics inside MP3 files
     * 4. Online metadata lookup via LRCLIB (when [allowOnline] is true and metadata is available)
     */
    suspend fun loadLyrics(
        track: Track,
        allowOnline: Boolean = true,
        localOnly: Boolean = false,
        forceOnline: Boolean = false
    ): LyricsFetchResult = withContext(Dispatchers.IO) {
        if (!localOnly && !forceOnline) {
            readCachedLyrics(track.uriString)?.let { cached ->
                return@withContext LyricsFetchResult.Found(cached)
            }
        }

        if (!forceOnline) {
            scanLocalLyrics(track)?.let { local ->
                saveToCache(track.uriString, local)
                return@withContext LyricsFetchResult.Found(local)
            }
        }

        if (localOnly) {
            return@withContext LyricsFetchResult.NotFound(
                message = "No matching local .lrc file or embedded lyrics found for \"${track.title}\".",
                isError = false
            )
        }

        if (!allowOnline) {
            return@withContext LyricsFetchResult.NotFound(
                message = "No local .lrc file found. Tap Fetch Online or Import .lrc.",
                isError = false
            )
        }

        if (!hasSearchableMetadata(track)) {
            return@withContext LyricsFetchResult.NotFound(
                message = "Track metadata is missing a title. Import a local .lrc file to view lyrics.",
                isError = false
            )
        }

        return@withContext when (val online = fetchFromLrcLib(track)) {
            is LyricsFetchResult.Found -> {
                saveToCache(track.uriString, online.lyrics)
                online
            }
            is LyricsFetchResult.NotFound -> online
        }
    }

    suspend fun importLrcFile(track: Track, lrcUri: Uri): LyricsFetchResult = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(lrcUri) ?: "Imported .lrc"
        val rawText = readTextFromUri(lrcUri)
            ?: return@withContext LyricsFetchResult.NotFound(
                message = "Could not read the selected file.",
                isError = true
            )

        val parsed = LrcParser.parse(
            trackUri = track.uriString,
            rawText = rawText,
            source = LyricsSource.IMPORTED_LRC,
            sourceDetail = displayName
        ) ?: return@withContext LyricsFetchResult.NotFound(
            message = "The selected file did not contain readable lyrics.",
            isError = true
        )

        saveToCache(track.uriString, parsed)
        LyricsFetchResult.Found(parsed)
    }

    suspend fun clearCachedLyrics(trackUri: String) = withContext(Dispatchers.IO) {
        cacheFileFor(trackUri).delete()
    }

    private suspend fun scanLocalLyrics(track: Track): TrackLyrics? {
        val audioInfo = resolveTrackFileInfo(track)
        val candidateStems = buildCandidateStems(track, audioInfo.fileStem)

        // 1. Direct sibling file check when filesystem path is available & readable
        audioInfo.directoryPath?.let { dirPath ->
            findLocalLrcInDirectory(File(dirPath), candidateStems)?.let { lrcFile ->
                val text = runCatching { decodeBytes(lrcFile.readBytes()) }.getOrNull()
                if (!text.isNullOrBlank()) {
                    LrcParser.parse(
                        trackUri = track.uriString,
                        rawText = text,
                        source = LyricsSource.LOCAL_LRC,
                        sourceDetail = lrcFile.name
                    )?.let { return it }
                }
            }
        }

        // 2. MediaStore.Files scan for .lrc sidecars (works with scoped storage)
        findLrcInMediaStore(track, audioInfo.relativePath, candidateStems)?.let { return it }

        // 3. SAF folders configured by the user in RoadTunes
        findLrcInSafFolders(track, candidateStems)?.let { return it }

        // 4. Embedded ID3v2 USLT lyrics in MP3 tracks
        extractEmbeddedId3Lyrics(track)?.let { return it }

        return null
    }

    private data class TrackFileInfo(
        val fileStem: String?,
        val relativePath: String?,
        val directoryPath: String?
    )

    private fun resolveTrackFileInfo(track: Track): TrackFileInfo {
        if (track.sourceType == AudioSourceType.MEDIA_STORE && track.mediaStoreId != null) {
            val projection = buildList {
                add(MediaStore.Audio.Media.DISPLAY_NAME)
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStore.Audio.Media.RELATIVE_PATH)
                }
            }.toTypedArray()

            runCatching {
                val uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    track.mediaStoreId
                )
                context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                        val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        @Suppress("DEPRECATION")
                        val dataIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                        val dataPath = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                        val relPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val relIdx = cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                            if (relIdx >= 0) cursor.getString(relIdx) else null
                        } else null

                        val dirPath = dataPath?.let { File(it).parent }
                        val stem = displayName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
                            ?: dataPath?.let { File(it).nameWithoutExtension }
                        return TrackFileInfo(
                            fileStem = stem,
                            relativePath = relPath,
                            directoryPath = dirPath
                        )
                    }
                }
            }
        }

        val safName = queryDisplayName(Uri.parse(track.uriString))
        return TrackFileInfo(
            fileStem = safName?.substringBeforeLast('.')?.takeIf { it.isNotBlank() },
            relativePath = null,
            directoryPath = null
        )
    }

    private fun buildCandidateStems(track: Track, fileStem: String?): List<String> {
        val candidates = linkedSetOf<String>()
        fileStem?.trim()?.takeIf { it.isNotEmpty() }?.let { candidates.add(normalizeStem(it)) }

        val cleanTitle = track.title.trim()
        val cleanArtist = track.artist.trim().takeUnless { isGenericTag(it) }
        if (cleanTitle.isNotEmpty() && !isGenericTag(cleanTitle)) {
            if (cleanArtist != null) {
                candidates.add(normalizeStem("$cleanArtist - $cleanTitle"))
                candidates.add(normalizeStem("$cleanTitle - $cleanArtist"))
            }
            candidates.add(normalizeStem(cleanTitle))
        }
        return candidates.toList()
    }

    private fun findLocalLrcInDirectory(dir: File, candidateStems: List<String>): File? {
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return null
        val lrcFiles = dir.listFiles { file ->
            file.isFile && file.extension.equals("lrc", ignoreCase = true)
        } ?: return null

        val byNorm = lrcFiles.associateBy { normalizeStem(it.nameWithoutExtension) }
        for (stem in candidateStems) {
            byNorm[stem]?.let { return it }
        }
        return null
    }

    private fun findLrcInMediaStore(
        track: Track,
        preferredRelativePath: String?,
        candidateStems: List<String>
    ): TrackLyrics? {
        if (candidateStems.isEmpty()) return null

        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%.lrc")

        data class LrcMatch(val id: Long, val name: String, val priority: Int)
        var bestMatch: LrcMatch? = null

        runCatching {
            context.contentResolver.query(
                filesUri,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else -1

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    val stem = normalizeStem(name.substringBeforeLast('.'))
                    val stemIndex = candidateStems.indexOf(stem)
                    if (stemIndex < 0) continue

                    val relPath = if (relIdx >= 0) cursor.getString(relIdx) else null
                    val sameFolder = !preferredRelativePath.isNullOrBlank() &&
                        relPath.equals(preferredRelativePath, ignoreCase = true)
                    val priority = (if (sameFolder) 0 else 100) + stemIndex

                    if (bestMatch == null || priority < bestMatch!!.priority) {
                        bestMatch = LrcMatch(cursor.getLong(idIdx), name, priority)
                        if (priority == 0) break
                    }
                }
            }
        }

        val match = bestMatch ?: return null
        val contentUri = ContentUris.withAppendedId(filesUri, match.id)
        val rawText = readTextFromUri(contentUri) ?: return null
        return LrcParser.parse(
            trackUri = track.uriString,
            rawText = rawText,
            source = LyricsSource.LOCAL_LRC,
            sourceDetail = match.name
        )
    }

    private suspend fun findLrcInSafFolders(
        track: Track,
        candidateStems: List<String>
    ): TrackLyrics? {
        if (candidateStems.isEmpty()) return null
        val treeSources = safDao.getAllSafSources().filter { it.isTree }
        if (treeSources.isEmpty()) return null

        var bestDoc: DocumentFile? = null
        var bestPriority = Int.MAX_VALUE

        fun walk(dir: DocumentFile, depth: Int, inPreferredFolder: Boolean) {
            if (depth > 4 || bestPriority == 0) return
            val children = runCatching { dir.listFiles() }.getOrNull() ?: return
            for (child in children) {
                if (bestPriority == 0) return
                val childName = child.name ?: continue
                if (child.isDirectory) {
                    val matchesTrackFolder = childName.equals(track.folderName, ignoreCase = true)
                    walk(child, depth + 1, inPreferredFolder || matchesTrackFolder)
                } else if (child.isFile && childName.endsWith(".lrc", ignoreCase = true)) {
                    val stem = normalizeStem(childName.substringBeforeLast('.'))
                    val stemIndex = candidateStems.indexOf(stem)
                    if (stemIndex >= 0) {
                        val priority = (if (inPreferredFolder) 0 else 100) + stemIndex
                        if (priority < bestPriority) {
                            bestPriority = priority
                            bestDoc = child
                        }
                    }
                }
            }
        }

        for (source in treeSources) {
            val root = runCatching {
                DocumentFile.fromTreeUri(context, Uri.parse(source.uriString))
            }.getOrNull() ?: continue
            val rootMatchesFolder = root.name.equals(track.folderName, ignoreCase = true)
            walk(root, depth = 0, inPreferredFolder = rootMatchesFolder)
            if (bestPriority == 0) break
        }

        val matched = bestDoc ?: return null
        val rawText = readTextFromUri(matched.uri) ?: return null
        return LrcParser.parse(
            trackUri = track.uriString,
            rawText = rawText,
            source = LyricsSource.LOCAL_LRC,
            sourceDetail = matched.name ?: "Folder .lrc"
        )
    }

    /**
     * Lightweight, read-only ID3v2 USLT (unsynchronized lyrics) frame extractor for MP3 files.
     * Supports ID3v2.3 and ID3v2.4 frames (and even handles LRC timestamps embedded inside USLT).
     */
    private fun extractEmbeddedId3Lyrics(track: Track): TrackLyrics? {
        val isMp3 = track.formatLabel.equals("MP3", ignoreCase = true) ||
            track.mimeType.contains("mpeg", ignoreCase = true)
        if (!isMp3) return null

        val rawLyrics = runCatching {
            context.contentResolver.openInputStream(Uri.parse(track.uriString))?.use { stream ->
                readId3v2UsltText(stream)
            }
        }.getOrNull() ?: return null

        return LrcParser.parse(
            trackUri = track.uriString,
            rawText = rawLyrics,
            source = LyricsSource.EMBEDDED_ID3,
            sourceDetail = "ID3v2 USLT Tag"
        )
    }

    private fun readId3v2UsltText(stream: InputStream): String? {
        val header = ByteArray(10)
        if (!readFully(stream, header)) return null
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return null
        }
        val majorVersion = header[3].toInt() and 0xFF
        if (majorVersion != 3 && majorVersion != 4) return null

        val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
            ((header[7].toInt() and 0x7F) shl 14) or
            ((header[8].toInt() and 0x7F) shl 7) or
            (header[9].toInt() and 0x7F)

        // Cap memory read to 4 MB for safety
        if (tagSize <= 0 || tagSize > 4 * 1024 * 1024) return null

        val tagBytes = ByteArray(tagSize)
        if (!readFully(stream, tagBytes)) return null

        var offset = 0
        val hasExtendedHeader = (header[5].toInt() and 0x40) != 0
        if (hasExtendedHeader && tagSize >= 4) {
            val extSize = if (majorVersion == 4) {
                decodeSyncSafe(tagBytes, 0)
            } else {
                decodeBigEndianInt(tagBytes, 0) + 4
            }
            if (extSize in 4 until tagSize) {
                offset = extSize
            }
        }

        while (offset + 10 <= tagBytes.size) {
            if (tagBytes[offset].toInt() == 0) break // padding
            val frameId = String(tagBytes, offset, 4, StandardCharsets.ISO_8859_1)
            val frameSize = if (majorVersion == 4) {
                decodeSyncSafe(tagBytes, offset + 4)
            } else {
                decodeBigEndianInt(tagBytes, offset + 4)
            }
            offset += 10
            if (frameSize <= 0 || offset + frameSize > tagBytes.size) break

            if (frameId == "USLT" && frameSize > 5) {
                val decoded = decodeUsltPayload(tagBytes, offset, frameSize)
                if (!decoded.isNullOrBlank()) return decoded
            }
            offset += frameSize
        }
        return null
    }

    private fun decodeUsltPayload(data: ByteArray, start: Int, length: Int): String? {
        val encoding = data[start].toInt() and 0xFF
        // Bytes start+1..start+3 are ISO-639-2 language code (3 bytes)
        var pos = start + 4
        val end = start + length
        if (pos >= end) return null

        val isUtf16 = encoding == 1 || encoding == 2
        // Skip null-terminated content descriptor
        if (isUtf16) {
            while (pos + 1 < end) {
                if (data[pos].toInt() == 0 && data[pos + 1].toInt() == 0) {
                    pos += 2
                    break
                }
                pos += 2
            }
        } else {
            while (pos < end) {
                if (data[pos].toInt() == 0) {
                    pos += 1
                    break
                }
                pos += 1
            }
        }
        if (pos >= end) return null

        val charset: Charset = when (encoding) {
            0 -> StandardCharsets.ISO_8859_1
            1 -> StandardCharsets.UTF_16
            2 -> StandardCharsets.UTF_16BE
            3 -> StandardCharsets.UTF_8
            else -> StandardCharsets.UTF_8
        }
        return String(data, pos, end - pos, charset).trim().takeIf { it.isNotBlank() }
    }

    private fun fetchFromLrcLib(track: Track): LyricsFetchResult {
        val title = track.title.trim()
        val artist = track.artist.trim().takeUnless { isGenericTag(it) }.orEmpty()
        val album = track.album.trim().takeUnless { isGenericTag(it) }.orEmpty()
        val durationSec = (track.durationMs / 1000L).takeIf { it > 0L }

        // 1. Try exact metadata match via LRCLIB /api/get when artist & title are present
        if (artist.isNotEmpty()) {
            val params = buildList {
                add("track_name=${urlEncode(title)}")
                add("artist_name=${urlEncode(artist)}")
                if (album.isNotEmpty()) add("album_name=${urlEncode(album)}")
                if (durationSec != null) add("duration=$durationSec")
            }.joinToString("&")

            val getResponse = httpGet("https://lrclib.net/api/get?$params")
            if (getResponse.networkError != null) {
                return LyricsFetchResult.NotFound(
                    message = "Unable to reach lyrics service (offline or airplane mode). Import a local .lrc file anytime.",
                    isError = true
                )
            }
            if (getResponse.statusCode == 200 && !getResponse.body.isNullOrBlank()) {
                parseLrcLibEntry(track.uriString, JSONObject(getResponse.body))?.let {
                    return LyricsFetchResult.Found(it)
                }
            }
        }

        // 2. Fallback to LRCLIB /api/search
        val searchUrl = if (artist.isNotEmpty()) {
            "https://lrclib.net/api/search?track_name=${urlEncode(title)}&artist_name=${urlEncode(artist)}"
        } else {
            "https://lrclib.net/api/search?q=${urlEncode(title)}"
        }

        val searchResponse = httpGet(searchUrl)
        if (searchResponse.networkError != null) {
            return LyricsFetchResult.NotFound(
                message = "Unable to reach lyrics service (offline or airplane mode). Import a local .lrc file anytime.",
                isError = true
            )
        }
        if (searchResponse.statusCode == 200 && !searchResponse.body.isNullOrBlank()) {
            val array = runCatching { JSONArray(searchResponse.body) }.getOrNull()
            if (array != null && array.length() > 0) {
                val bestEntry = pickBestLrcLibCandidate(array, durationSec)
                if (bestEntry != null) {
                    parseLrcLibEntry(track.uriString, bestEntry)?.let {
                        return LyricsFetchResult.Found(it)
                    }
                }
            }
        }

        return LyricsFetchResult.NotFound(
            message = "No synchronized lyrics found online for \"${track.title}\". You can import a local .lrc file instead.",
            isError = false
        )
    }

    private fun pickBestLrcLibCandidate(array: JSONArray, targetDurationSec: Long?): JSONObject? {
        var best: JSONObject? = null
        var bestScore = Int.MIN_VALUE

        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
            if (synced == null && plain == null) continue

            var score = if (synced != null) 1000 else 200
            val candidateDuration = obj.optDouble("duration", -1.0)
            if (targetDurationSec != null && candidateDuration > 0.0) {
                val diff = abs(candidateDuration - targetDurationSec.toDouble())
                score += when {
                    diff <= 3.0 -> 300
                    diff <= 8.0 -> 180
                    diff <= 15.0 -> 80
                    else -> -(diff.toInt().coerceAtMost(250))
                }
            }
            if (score > bestScore) {
                bestScore = score
                best = obj
            }
        }
        return best
    }

    private fun parseLrcLibEntry(trackUri: String, obj: JSONObject): TrackLyrics? {
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        val artistName = obj.optString("artistName").takeIf { it.isNotBlank() && it != "null" }
        val trackName = obj.optString("trackName").takeIf { it.isNotBlank() && it != "null" }
        val detail = listOfNotNull(trackName, artistName).joinToString(" · ").takeIf { it.isNotBlank() }

        if (synced != null) {
            LrcParser.parse(
                trackUri = trackUri,
                rawText = synced,
                source = LyricsSource.ONLINE_SYNCED,
                sourceDetail = detail ?: "LRCLIB"
            )?.let { return it }
        }
        if (plain != null) {
            LrcParser.parse(
                trackUri = trackUri,
                rawText = plain,
                source = LyricsSource.ONLINE_PLAIN,
                sourceDetail = detail ?: "LRCLIB"
            )?.let { return it }
        }
        return null
    }

    private data class HttpResult(
        val statusCode: Int,
        val body: String?,
        val networkError: Throwable? = null
    )

    private fun httpGet(urlString: String): HttpResult {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7_000
                readTimeout = 7_000
                setRequestProperty("User-Agent", "RoadTunes/1.0 (Android Offline Music Player)")
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }
            HttpResult(statusCode = code, body = body)
        } catch (t: Throwable) {
            HttpResult(statusCode = -1, body = null, networkError = t)
        } finally {
            connection?.disconnect()
        }
    }

    private fun saveToCache(trackUri: String, lyrics: TrackLyrics) {
        runCatching {
            val file = cacheFileFor(trackUri)
            val safeDetail = (lyrics.sourceDetail ?: "").replace("\n", " ").replace("|", "-")
            val header = "$CACHE_HEADER_PREFIX|${lyrics.source.name}|$safeDetail\n"
            file.writeText(header + lyrics.rawText, StandardCharsets.UTF_8)
        }
    }

    private fun readCachedLyrics(trackUri: String): TrackLyrics? {
        val file = cacheFileFor(trackUri)
        if (!file.exists() || !file.isFile) return null
        val content = runCatching { file.readText(StandardCharsets.UTF_8) }.getOrNull() ?: return null
        if (content.isBlank()) return null

        val firstNewline = content.indexOf('\n')
        return if (firstNewline > 0 && content.startsWith("$CACHE_HEADER_PREFIX|")) {
            val headerParts = content.substring(0, firstNewline).split("|")
            val source = headerParts.getOrNull(1)?.let { name ->
                runCatching { LyricsSource.valueOf(name) }.getOrNull()
            } ?: LyricsSource.CACHED
            val detail = headerParts.getOrNull(2)?.takeIf { it.isNotBlank() }
            val body = content.substring(firstNewline + 1)
            LrcParser.parse(trackUri, body, source, detail)
        } else {
            LrcParser.parse(trackUri, content, LyricsSource.CACHED)
        }
    }

    private fun cacheFileFor(trackUri: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(trackUri.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(cacheDir, "$digest.lrc")
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    private fun readTextFromUri(uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(8192)
                var total = 0
                while (total < MAX_LRC_BYTES) {
                    val read = stream.read(chunk)
                    if (read <= 0) break
                    buffer.write(chunk, 0, read)
                    total += read
                }
                decodeBytes(buffer.toByteArray())
            }
        }.getOrNull()
    }

    private fun decodeBytes(bytes: ByteArray): String {
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if (b0 == 0xFF && b1 == 0xFE) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
            }
            if (b0 == 0xFE && b1 == 0xFF) {
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
            }
        }
        return String(bytes, StandardCharsets.UTF_8)
    }

    private fun hasSearchableMetadata(track: Track): Boolean {
        val title = track.title.trim()
        return title.isNotEmpty() && !isGenericTag(title)
    }

    private fun isGenericTag(value: String): Boolean {
        val lower = value.trim().lowercase()
        return lower.isEmpty() ||
            lower == "unknown" ||
            lower == "unknown artist" ||
            lower == "unknown album" ||
            lower == "unknown title" ||
            lower == "<unknown>" ||
            lower == "untitled"
    }

    private fun normalizeStem(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace(Regex("""\s+"""), " ")
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun readFully(stream: InputStream, target: ByteArray): Boolean {
        var offset = 0
        while (offset < target.size) {
            val read = stream.read(target, offset, target.size - offset)
            if (read < 0) return false
            offset += read
        }
        return true
    }

    private fun decodeSyncSafe(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0x7F) shl 21) or
            ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
            ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
            (bytes[offset + 3].toInt() and 0x7F)
    }

    private fun decodeBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }

    companion object {
        private const val CACHE_HEADER_PREFIX = "#ROADTUNES_LYRICS_META"
        private const val MAX_LRC_BYTES = 512 * 1024 // 512 KB cap for .lrc text files
    }
}
