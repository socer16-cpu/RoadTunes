package com.example.data.id3

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.model.AudioSourceType
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Id3WriteOutcome {
    data class Success(val updatedUris: List<String>) : Id3WriteOutcome
    data class NeedsPermission(
        val intentSender: IntentSender,
        val pendingUris: List<String>
    ) : Id3WriteOutcome
    data class Failure(val reason: String) : Id3WriteOutcome
}

class Id3ArtworkUpdater(
    private val context: Context
) {

    fun isMp3Track(track: Track): Boolean {
        return track.formatLabel.equals("MP3", ignoreCase = true) ||
            track.mimeType.equals("audio/mpeg", ignoreCase = true) ||
            track.mimeType.equals("audio/mp3", ignoreCase = true) ||
            track.uriString.lowercase().endsWith(".mp3")
    }

    suspend fun trackHasEmbeddedArt(uriString: String): Boolean = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val hasViaRetriever = try {
            retriever.setDataSource(context, Uri.parse(uriString))
            retriever.embeddedPicture?.isNotEmpty() == true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
        if (hasViaRetriever) return@withContext true

        runCatching {
            context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                Id3TagEditor.hasEmbeddedCoverArt(stream)
            } ?: false
        }.getOrDefault(false)
    }

    /**
     * Builds an Android 11+ MediaStore write permission request for one or more MediaStore tracks.
     */
    fun createBatchWritePermissionIntent(tracks: List<Track>): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val mediaStoreUris = tracks
            .filter { it.sourceType == AudioSourceType.MEDIA_STORE && isMp3Track(it) }
            .map { Uri.parse(it.uriString) }
        if (mediaStoreUris.isEmpty()) return null
        return runCatching {
            MediaStore.createWriteRequest(context.contentResolver, mediaStoreUris).intentSender
        }.getOrNull()
    }

    /**
     * Safely writes ID3v2.3 tags + APIC JPEG artwork to a local MP3 URI via cache temp file verification.
     * Automatically handles Android 10 RecoverableSecurityException and Android 11+ MediaStore.createWriteRequest.
     */
    suspend fun writeTagsToTrack(
        track: Track,
        update: Id3TagUpdate,
        hasPreApprovedWrite: Boolean = false
    ): Id3WriteOutcome = withContext(Dispatchers.IO) {
        if (!isMp3Track(track)) {
            return@withContext Id3WriteOutcome.Failure(
                "ID3 tag embedding is supported for MP3 files (selected: ${track.formatLabel})."
            )
        }

        val uri = Uri.parse(track.uriString)

        // For SAF files, verify write capability up front
        if (track.sourceType == AudioSourceType.SAF) {
            val doc = DocumentFile.fromSingleUri(context, uri)
            if (doc != null && !doc.canWrite()) {
                return@withContext Id3WriteOutcome.Failure(
                    "This folder/file was opened read-only. Re-add the folder with write permission to embed ID3 cover art."
                )
            }
        }

        // First stage the updated MP3 safely into a temp file in cacheDir so original audio is never corrupted
        val tempFile = File.createTempFile("roadtunes_id3_", ".mp3", context.cacheDir)
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Id3WriteOutcome.Failure("Unable to read audio file from storage.")

            inputStream.use { input ->
                tempFile.outputStream().use { tempOut ->
                    Id3TagEditor.writeId3v23Tags(
                        input = input,
                        output = tempOut,
                        update = update
                    )
                }
            }

            if (tempFile.length() <= 128L) {
                return@withContext Id3WriteOutcome.Failure("Failed to encode updated MP3 file.")
            }

            // Attempt writing back to the original content URI
            try {
                writeTempFileBackToUri(tempFile, uri)
                Id3WriteOutcome.Success(listOf(track.uriString))
            } catch (sec: SecurityException) {
                if (!hasPreApprovedWrite) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                        track.sourceType == AudioSourceType.MEDIA_STORE
                    ) {
                        val pendingIntent = MediaStore.createWriteRequest(
                            context.contentResolver,
                            listOf(uri)
                        )
                        return@withContext Id3WriteOutcome.NeedsPermission(
                            intentSender = pendingIntent.intentSender,
                            pendingUris = listOf(track.uriString)
                        )
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        sec is RecoverableSecurityException
                    ) {
                        return@withContext Id3WriteOutcome.NeedsPermission(
                            intentSender = sec.userAction.actionIntent.intentSender,
                            pendingUris = listOf(track.uriString)
                        )
                    }
                }
                Id3WriteOutcome.Failure("Write permission was denied by the system.")
            } catch (e: Exception) {
                Id3WriteOutcome.Failure(e.localizedMessage ?: "Unable to write ID3 tag to file.")
            }
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    private fun writeTempFileBackToUri(tempFile: File, targetUri: Uri) {
        val outputStream = context.contentResolver.openOutputStream(targetUri, "wt")
            ?: context.contentResolver.openOutputStream(targetUri, "w")
            ?: throw IllegalStateException("Cannot open audio file for writing")

        outputStream.use { out ->
            tempFile.inputStream().use { input ->
                input.copyTo(out, bufferSize = 32 * 1024)
            }
            out.flush()
        }
    }
}
