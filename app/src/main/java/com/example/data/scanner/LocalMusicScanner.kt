package com.example.data.scanner

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.CachedSafTrackEntity
import com.example.data.local.SafDao
import com.example.data.local.SafSourceEntity
import com.example.model.AudioSourceType
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

class LocalMusicScanner(
    private val context: Context,
    private val safDao: SafDao
) {

    companion object {
        val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg")
        val SUPPORTED_MIME_PREFIXES = setOf(
            "audio/mpeg",
            "audio/mp3",
            "audio/flac",
            "audio/x-flac",
            "audio/wav",
            "audio/x-wav",
            "audio/wave",
            "audio/mp4",
            "audio/m4a",
            "audio/x-m4a",
            "audio/aac",
            "audio/aacp",
            "audio/ogg",
            "application/ogg"
        )
        private val ALBUM_ART_BASE_URI: Uri = Uri.parse("content://media/external/audio/albumart")
    }

    fun hasMediaStoreAudioPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanAllLocalMusic(): List<Track> = withContext(Dispatchers.IO) {
        val mediaStoreCandidates = if (hasMediaStoreAudioPermission()) {
            scanMediaStore()
        } else {
            emptyList()
        }

        val safCandidates = scanSafSources()

        TrackDeduplicator.deduplicate(mediaStoreCandidates + safCandidates)
    }

    private fun scanMediaStore(): List<ScannedTrackCandidate> {
        val tracks = mutableListOf<ScannedTrackCandidate>()
        val resolver = context.contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val genreMap = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            loadLegacyGenreMap()
        } else {
            emptyMap()
        }

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.IS_RINGTONE,
            MediaStore.Audio.Media.IS_NOTIFICATION,
            MediaStore.Audio.Media.IS_ALARM
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        @Suppress("DEPRECATION")
        projectionList.add(MediaStore.Audio.Media.DATA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add(MediaStore.Audio.Media.GENRE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            projectionList.add(MediaStore.Audio.Media.IS_RECORDING)
        }

        val selectionParts = mutableListOf("${MediaStore.Audio.Media.DURATION} > 0")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selectionParts.add("${MediaStore.Audio.Media.IS_PENDING} = 0")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selectionParts.add("${MediaStore.Audio.Media.IS_TRASHED} = 0")
        }
        val selection = selectionParts.joinToString(" AND ")
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        val cursor: Cursor? = runCatching {
            resolver.query(
                collection,
                projectionList.toTypedArray(),
                selection,
                null,
                sortOrder
            )
        }.getOrNull()

        cursor?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val trackCol = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val mimeCol = c.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val dateCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val displayNameCol = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val sizeCol = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val isRingtoneCol = c.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
            val isNotificationCol = c.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
            val isAlarmCol = c.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
            val isRecordingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                c.getColumnIndex(MediaStore.Audio.Media.IS_RECORDING)
            } else -1
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else -1
            @Suppress("DEPRECATION")
            val dataCol = c.getColumnIndex(MediaStore.Audio.Media.DATA)
            val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                c.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else -1

            while (c.moveToNext()) {
                val id = c.getLong(idCol)
                val displayName = if (displayNameCol >= 0) c.getString(displayNameCol).orEmpty() else ""
                val fileSize = if (sizeCol >= 0) c.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val mimeType = if (mimeCol >= 0) c.getString(mimeCol).orEmpty().lowercase() else ""
                val dataPath = if (dataCol >= 0) c.getString(dataCol).orEmpty() else ""
                val ext = resolveExtension(displayName, dataPath, mimeType)

                if (!isSupportedFormat(ext, mimeType)) continue

                val duration = if (durationCol >= 0) c.getLong(durationCol) else 0L
                if (duration <= 0L) continue

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )

                val rawTitle = if (titleCol >= 0) c.getString(titleCol) else null
                val title = rawTitle?.takeIf { it.isNotBlank() }
                    ?: displayName.substringBeforeLast('.').ifBlank { "Track $id" }

                val rawArtist = if (artistCol >= 0) c.getString(artistCol) else null
                val artist = rawArtist?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"

                val rawAlbum = if (albumCol >= 0) c.getString(albumCol) else null
                val album = rawAlbum?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album"

                val albumId = if (albumIdCol >= 0) c.getLong(albumIdCol) else null
                val albumArtUri = albumId?.let { ContentUris.withAppendedId(ALBUM_ART_BASE_URI, it).toString() }

                val rawGenre = if (genreCol >= 0) c.getString(genreCol) else genreMap[id]
                val genre = rawGenre?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Genre"

                val relPath = if (relPathCol >= 0) c.getString(relPathCol) else null
                val (folderName, folderPath) = resolveFolderInfo(relPath, dataPath)

                val trackNumber = if (trackCol >= 0) (c.getInt(trackCol) % 1000) else 0
                val dateAdded = if (dateCol >= 0) c.getLong(dateCol) else 0L
                val isRingtone = isRingtoneCol >= 0 && c.getInt(isRingtoneCol) != 0
                val isNotification = isNotificationCol >= 0 && c.getInt(isNotificationCol) != 0
                val isAlarm = isAlarmCol >= 0 && c.getInt(isAlarmCol) != 0
                val isRecording = isRecordingCol >= 0 && c.getInt(isRecordingCol) != 0
                val canonicalPath = TrackDeduplicator.canonicalPathFromMediaStore(
                    dataPath = dataPath,
                    relativePath = relPath,
                    displayName = displayName
                )

                val track = Track(
                    uriString = contentUri.toString(),
                    mediaStoreId = id,
                    title = title,
                    artist = artist,
                    album = album,
                    albumId = albumId,
                    genre = genre,
                    folderName = folderName,
                    folderPath = folderPath,
                    durationMs = duration,
                    trackNumber = trackNumber,
                    mimeType = mimeType.ifBlank { mimeFromExtension(ext) },
                    formatLabel = ext.uppercase().ifBlank { "AUDIO" },
                    dateAddedSec = dateAdded,
                    sourceType = AudioSourceType.MEDIA_STORE,
                    albumArtUriString = albumArtUri,
                    canonicalPath = canonicalPath,
                    isRingtone = isRingtone,
                    isNotification = isNotification,
                    isAlarm = isAlarm,
                    isRecording = isRecording
                )
                tracks.add(
                    ScannedTrackCandidate(
                        track = track,
                        canonicalPath = canonicalPath,
                        fileName = displayName,
                        fileSizeBytes = fileSize,
                        resolvedMediaStoreId = id
                    )
                )
            }
        }
        return tracks
    }

    @Suppress("DEPRECATION")
    private fun loadLegacyGenreMap(): Map<Long, String> {
        val map = HashMap<Long, String>()
        val resolver = context.contentResolver
        val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
        runCatching {
            resolver.query(
                genresUri,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null,
                null,
                null
            )?.use { genreCursor ->
                val idCol = genreCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val nameCol = genreCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (genreCursor.moveToNext()) {
                    val genreId = genreCursor.getLong(idCol)
                    val genreName = genreCursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    resolver.query(
                        membersUri,
                        arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                        null,
                        null,
                        null
                    )?.use { membersCursor ->
                        val audioIdCol = membersCursor.getColumnIndex(MediaStore.Audio.Genres.Members.AUDIO_ID)
                        if (audioIdCol >= 0) {
                            while (membersCursor.moveToNext()) {
                                val audioId = membersCursor.getLong(audioIdCol)
                                map[audioId] = genreName
                            }
                        }
                    }
                }
            }
        }
        return map
    }

    private suspend fun scanSafSources(): List<ScannedTrackCandidate> {
        val sources = safDao.getAllSafSources()
        if (sources.isEmpty()) return emptyList()

        val cachedMap = safDao.getAllCachedSafTracks().associateBy { it.uriString }
        val discoveredTracks = mutableListOf<ScannedTrackCandidate>()
        val newlyCached = mutableListOf<CachedSafTrackEntity>()
        val validUris = mutableListOf<String>()

        for (source in sources) {
            val sourceUri = Uri.parse(source.uriString)
            if (source.isTree) {
                val rootDoc = DocumentFile.fromTreeUri(context, sourceUri) ?: continue
                if (!rootDoc.exists()) continue
                val folderLabel = rootDoc.name ?: source.displayName
                collectTreeAudioFiles(
                    doc = rootDoc,
                    source = source,
                    currentFolderName = folderLabel,
                    currentFolderPath = folderLabel,
                    cachedMap = cachedMap,
                    outTracks = discoveredTracks,
                    outNewCache = newlyCached,
                    validUris = validUris
                )
            } else {
                val doc = DocumentFile.fromSingleUri(context, sourceUri) ?: continue
                if (!doc.exists() || !doc.isFile) continue
                val fileName = doc.name ?: source.displayName
                val fileSize = runCatching { doc.length() }.getOrDefault(0L)
                val mimeType = doc.type.orEmpty().lowercase()
                val ext = resolveExtension(fileName, "", mimeType)
                if (!isSupportedFormat(ext, mimeType)) continue

                val uriStr = doc.uri.toString()
                validUris.add(uriStr)
                val cached = cachedMap[uriStr]
                val track = if (cached != null) {
                    cached.toTrack()
                } else {
                    val entity = extractSafTrackEntity(
                        uri = doc.uri,
                        sourceUriString = source.uriString,
                        fileName = fileName,
                        mimeType = mimeType,
                        ext = ext,
                        folderName = "Selected Files",
                        folderPath = "Selected Files"
                    )
                    if (entity != null) {
                        newlyCached.add(entity)
                        entity.toTrack()
                    } else null
                }
                if (track != null) {
                    discoveredTracks.add(
                        ScannedTrackCandidate(
                            track = track,
                            canonicalPath = TrackDeduplicator.canonicalPathFromSafUri(uriStr),
                            fileName = fileName,
                            fileSizeBytes = fileSize,
                            resolvedMediaStoreId = TrackDeduplicator.mediaStoreIdFromSafUri(uriStr)
                        )
                    )
                }
            }
        }

        if (newlyCached.isNotEmpty()) {
            safDao.upsertCachedSafTracks(newlyCached)
        }
        if (validUris.isNotEmpty()) {
            safDao.pruneMissingSafTracks(validUris)
        } else {
            safDao.clearAllCachedSafTracks()
        }

        return discoveredTracks
    }

    private fun collectTreeAudioFiles(
        doc: DocumentFile,
        source: SafSourceEntity,
        currentFolderName: String,
        currentFolderPath: String,
        cachedMap: Map<String, CachedSafTrackEntity>,
        outTracks: MutableList<ScannedTrackCandidate>,
        outNewCache: MutableList<CachedSafTrackEntity>,
        validUris: MutableList<String>
    ) {
        val children = runCatching { doc.listFiles() }.getOrDefault(emptyArray())
        for (child in children) {
            if (child.isDirectory) {
                val subName = child.name ?: "Folder"
                collectTreeAudioFiles(
                    doc = child,
                    source = source,
                    currentFolderName = subName,
                    currentFolderPath = "$currentFolderPath/$subName",
                    cachedMap = cachedMap,
                    outTracks = outTracks,
                    outNewCache = outNewCache,
                    validUris = validUris
                )
            } else if (child.isFile) {
                val fileName = child.name.orEmpty()
                val fileSize = runCatching { child.length() }.getOrDefault(0L)
                val mimeType = child.type.orEmpty().lowercase()
                val ext = resolveExtension(fileName, "", mimeType)
                if (!isSupportedFormat(ext, mimeType)) continue

                val uriStr = child.uri.toString()
                validUris.add(uriStr)
                val cached = cachedMap[uriStr]
                val track = if (cached != null) {
                    cached.toTrack()
                } else {
                    val entity = extractSafTrackEntity(
                        uri = child.uri,
                        sourceUriString = source.uriString,
                        fileName = fileName,
                        mimeType = mimeType,
                        ext = ext,
                        folderName = currentFolderName,
                        folderPath = currentFolderPath
                    )
                    if (entity != null) {
                        outNewCache.add(entity)
                        entity.toTrack()
                    } else null
                }
                if (track != null) {
                    outTracks.add(
                        ScannedTrackCandidate(
                            track = track,
                            canonicalPath = TrackDeduplicator.canonicalPathFromSafUri(uriStr),
                            fileName = fileName,
                            fileSizeBytes = fileSize,
                            resolvedMediaStoreId = TrackDeduplicator.mediaStoreIdFromSafUri(uriStr)
                        )
                    )
                }
            }
        }
    }

    private fun extractSafTrackEntity(
        uri: Uri,
        sourceUriString: String,
        fileName: String,
        mimeType: String,
        ext: String,
        folderName: String,
        folderPath: String
    ): CachedSafTrackEntity? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: fileName.substringBeforeLast('.').ifBlank { "Unknown Track" }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                    ?.takeIf { it.isNotBlank() }
                ?: "Unknown Artist"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
                ?: folderName
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.takeIf { it.isNotBlank() }
                ?: "Unknown Genre"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val trackNumRaw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            val trackNumber = trackNumRaw?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0

            if (durationMs <= 0L) return null

            CachedSafTrackEntity(
                uriString = uri.toString(),
                sourceUriString = sourceUriString,
                title = title,
                artist = artist,
                album = album,
                genre = genre,
                folderName = folderName,
                folderPath = folderPath,
                durationMs = durationMs,
                trackNumber = trackNumber,
                mimeType = mimeType.ifBlank { mimeFromExtension(ext) },
                formatLabel = ext.uppercase().ifBlank { "AUDIO" },
                dateAddedSec = System.currentTimeMillis() / 1000L
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun CachedSafTrackEntity.toTrack(): Track = Track(
        uriString = uriString,
        mediaStoreId = TrackDeduplicator.mediaStoreIdFromSafUri(uriString),
        title = title,
        artist = artist,
        album = album,
        albumId = null,
        genre = genre,
        folderName = folderName,
        folderPath = folderPath,
        durationMs = durationMs,
        trackNumber = trackNumber,
        mimeType = mimeType,
        formatLabel = formatLabel,
        dateAddedSec = dateAddedSec,
        sourceType = AudioSourceType.SAF,
        albumArtUriString = null,
        canonicalPath = TrackDeduplicator.canonicalPathFromSafUri(uriString)
    )

    private fun resolveExtension(displayName: String, dataPath: String, mimeType: String): String {
        val fromName = displayName.substringAfterLast('.', "").lowercase()
        if (fromName in SUPPORTED_EXTENSIONS) return fromName
        val fromPath = dataPath.substringAfterLast('.', "").lowercase()
        if (fromPath in SUPPORTED_EXTENSIONS) return fromPath
        return when {
            mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
            mimeType.contains("flac") -> "flac"
            mimeType.contains("wav") || mimeType.contains("wave") -> "wav"
            mimeType.contains("mp4") || mimeType.contains("m4a") -> "m4a"
            mimeType.contains("aac") -> "aac"
            mimeType.contains("ogg") -> "ogg"
            else -> ""
        }
    }

    private fun isSupportedFormat(ext: String, mimeType: String): Boolean {
        if (ext in SUPPORTED_EXTENSIONS) return true
        return SUPPORTED_MIME_PREFIXES.any { mimeType.startsWith(it) }
    }

    private fun mimeFromExtension(ext: String): String = when (ext.lowercase()) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "m4a" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        else -> "audio/*"
    }

    private fun resolveFolderInfo(relPath: String?, dataPath: String): Pair<String, String> {
        if (!relPath.isNullOrBlank()) {
            val trimmed = relPath.trimEnd('/')
            val name = trimmed.substringAfterLast('/').ifBlank { "Internal Storage" }
            return name to trimmed.ifBlank { "Internal Storage" }
        }
        if (dataPath.isNotBlank()) {
            val parent = File(dataPath).parentFile
            if (parent != null) {
                return parent.name.ifBlank { "Storage" } to parent.absolutePath
            }
        }
        return "Music" to "Music"
    }

    fun extractEmbeddedArtBytes(uriString: String, maxDimensionPx: Int = 512): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, Uri.parse(uriString))
            val raw = retriever.embeddedPicture ?: return null
            if (raw.size <= 250_000) return raw

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimensionPx ||
                bounds.outHeight / sampleSize > maxDimensionPx
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts) ?: return raw
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
            bitmap.recycle()
            stream.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
