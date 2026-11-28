package com.example.data.repository

import com.example.data.local.ExcludedFolderEntity
import com.example.data.local.ExcludedTrackEntity
import com.example.model.AudioExclusionSettings
import com.example.model.ExcludedFolderItem
import com.example.model.ExcludedTrackItem
import com.example.model.ExclusionReason
import com.example.model.ExclusionSummary
import com.example.model.Track

data class ExclusionEvaluationResult(
    val activeTracks: List<Track>,
    val excludedTrackUris: Set<String>,
    val summary: ExclusionSummary
)

/**
 * Pure matching & evaluation engine for individual file exclusions, folder + subfolder
 * exclusions, and automatic audio filtering (ringtones, notifications, alarms, voice
 * recordings, and minimum duration).
 */
object AudioExclusionEngine {

    private val emulatedStorageRegex = Regex("""^/storage/emulated/\d+/""", RegexOption.IGNORE_CASE)
    private val sdcardAliasRegex = Regex("""^/(?:sdcard|mnt/sdcard)/""", RegexOption.IGNORE_CASE)
    private val externalVolumeRegex = Regex("""^/storage/[^/]+/""", RegexOption.IGNORE_CASE)
    private val safVolumePrefixRegex = Regex("""^[a-z0-9._-]+:""", RegexOption.IGNORE_CASE)
    private val multiSlashRegex = Regex("""/+""")

    private val ringtoneSegments = setOf("ringtone", "ringtones")
    private val notificationSegments = setOf("notification", "notifications")
    private val alarmSegments = setOf("alarm", "alarms")
    private val voiceRecordingSegments = setOf(
        "recording",
        "recordings",
        "voice recorder",
        "voicerecorder",
        "voice_recorder",
        "voice memos",
        "voicememos",
        "voice_memos",
        "voice notes",
        "voicenotes",
        "voice_notes",
        "soundrecorder",
        "sound_recorder",
        "sound recorder",
        "audiorecorder",
        "audio_recorder",
        "audio recorder",
        "callrecordings",
        "call_recordings",
        "call recordings",
        "call recorder",
        "call_recorder",
        "recorder",
        "pixel recorder",
        "dictaphone",
        "whatsapp voice notes"
    )

    /**
     * Normalizes any folder path representation (MediaStore RELATIVE_PATH, legacy DATA parent path,
     * SAF tree relative path, or volume-qualified canonical folder path) into a consistent
     * lowercase relative path without leading/trailing slashes (e.g. "music/roadtrip/disc1").
     */
    fun normalizeFolderPath(rawPath: String): String {
        var cleaned = rawPath.trim().replace('\\', '/')
        if (cleaned.isEmpty()) return ""
        cleaned = multiSlashRegex.replace(cleaned, "/")
        cleaned = when {
            emulatedStorageRegex.containsMatchIn(cleaned) ->
                cleaned.replaceFirst(emulatedStorageRegex, "")
            sdcardAliasRegex.containsMatchIn(cleaned) ->
                cleaned.replaceFirst(sdcardAliasRegex, "")
            externalVolumeRegex.containsMatchIn(cleaned) ->
                cleaned.replaceFirst(externalVolumeRegex, "")
            else -> cleaned
        }
        cleaned = cleaned.replaceFirst(safVolumePrefixRegex, "")
        cleaned = multiSlashRegex.replace(cleaned, "/").trim('/').lowercase()
        return cleaned
    }

    /**
     * Extracts a normalized parent folder path from a canonical file path (e.g.
     * "primary:music/roadtrip/song.mp3" -> "music/roadtrip").
     */
    fun parentFolderFromCanonicalPath(canonicalFilePath: String?): String {
        val raw = canonicalFilePath?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val normalizedFile = normalizeFolderPath(raw)
        val slashIdx = normalizedFile.lastIndexOf('/')
        return if (slashIdx > 0) normalizedFile.substring(0, slashIdx) else ""
    }

    /**
     * Returns true when [trackFolderPath] (or parent of [trackCanonicalPath]) is the same folder
     * as [excludedNormalizedPath] or a subfolder nested inside it.
     */
    fun folderMatchesOrIsSubfolder(
        trackFolderPath: String,
        excludedNormalizedPath: String,
        trackCanonicalPath: String? = null
    ): Boolean {
        val target = normalizeFolderPath(excludedNormalizedPath)
        if (target.isEmpty()) return false

        val normalizedTrackFolder = normalizeFolderPath(trackFolderPath)
        if (normalizedTrackFolder.isNotEmpty() &&
            (normalizedTrackFolder == target || normalizedTrackFolder.startsWith("$target/"))
        ) {
            return true
        }

        val canonicalParent = parentFolderFromCanonicalPath(trackCanonicalPath)
        if (canonicalParent.isNotEmpty() &&
            (canonicalParent == target || canonicalParent.startsWith("$target/"))
        ) {
            return true
        }
        return false
    }

    fun isRingtoneTrack(track: Track): Boolean {
        if (track.isRingtone) return true
        return folderSegments(track).any { it in ringtoneSegments }
    }

    fun isNotificationTrack(track: Track): Boolean {
        if (track.isNotification) return true
        val segments = folderSegments(track)
        if (segments.any { it in notificationSegments }) return true
        val norm = normalizeFolderPath(track.folderPath)
        return norm == "media/audio/ui" || norm.startsWith("media/audio/ui/")
    }

    fun isAlarmTrack(track: Track): Boolean {
        if (track.isAlarm) return true
        return folderSegments(track).any { it in alarmSegments }
    }

    fun isVoiceRecordingTrack(track: Track): Boolean {
        if (track.isRecording) return true
        return folderSegments(track).any { it in voiceRecordingSegments }
    }

    fun isShortDurationTrack(track: Track, minDurationSeconds: Int): Boolean {
        if (minDurationSeconds <= 0) return false
        return track.durationMs < minDurationSeconds * 1000L
    }

    private fun folderSegments(track: Track): List<String> {
        val fromFolder = normalizeFolderPath(track.folderPath)
            .split('/')
            .filter { it.isNotBlank() }
        val fromCanonical = parentFolderFromCanonicalPath(track.canonicalPath)
            .split('/')
            .filter { it.isNotBlank() }
        return if (fromCanonical.isEmpty()) fromFolder else (fromFolder + fromCanonical).distinct()
    }

    /**
     * Counts how many tracks in [tracks] reside in [folderPath] or any of its subfolders.
     */
    fun countAffectedTracksInFolder(tracks: List<Track>, folderPath: String): Int {
        val norm = normalizeFolderPath(folderPath)
        if (norm.isEmpty()) return 0
        return tracks.count { track ->
            folderMatchesOrIsSubfolder(
                trackFolderPath = track.folderPath,
                excludedNormalizedPath = norm,
                trackCanonicalPath = track.canonicalPath
            )
        }
    }

    /**
     * Evaluates all scanned tracks against manual file exclusions, manual folder exclusions
     * (including subfolders), and automatic audio filter settings.
     */
    fun evaluate(
        allScannedTracks: List<Track>,
        excludedTracks: List<ExcludedTrackEntity>,
        excludedFolders: List<ExcludedFolderEntity>,
        settings: AudioExclusionSettings
    ): ExclusionEvaluationResult {
        val safeSettings = settings.normalized()

        val excludedUris = HashSet<String>(excludedTracks.size)
        val excludedCanonicalPaths = HashSet<String>(excludedTracks.size)
        val excludedMediaIds = HashSet<Long>(excludedTracks.size)
        for (entity in excludedTracks) {
            excludedUris.add(entity.uriString)
            val normCanon = entity.canonicalPath.trim().lowercase()
            if (normCanon.isNotEmpty()) excludedCanonicalPaths.add(normCanon)
            entity.mediaStoreId?.let { excludedMediaIds.add(it) }
        }

        val normalizedExcludedFolders = excludedFolders
            .mapNotNull { entity ->
                val norm = normalizeFolderPath(entity.normalizedPath.ifBlank { entity.displayPath })
                if (norm.isEmpty()) null else norm to entity
            }

        val activeTracks = ArrayList<Track>(allScannedTracks.size)
        val excludedScannedUris = HashSet<String>()
        val matchedIndividualKeys = HashSet<String>()
        val folderCounts = HashMap<String, Int>(normalizedExcludedFolders.size)

        var autoRingtoneCount = 0
        var autoNotificationCount = 0
        var autoAlarmCount = 0
        var autoVoiceRecordingCount = 0
        var autoShortDurationCount = 0

        for (track in allScannedTracks) {
            // Compute per-folder affected count for UI display even if another rule also matches
            for ((normFolder, entity) in normalizedExcludedFolders) {
                if (folderMatchesOrIsSubfolder(track.folderPath, normFolder, track.canonicalPath)) {
                    folderCounts[entity.normalizedPath] = (folderCounts[entity.normalizedPath] ?: 0) + 1
                }
            }

            val reason = evaluateSingleTrack(
                track = track,
                excludedUris = excludedUris,
                excludedCanonicalPaths = excludedCanonicalPaths,
                excludedMediaIds = excludedMediaIds,
                normalizedExcludedFolders = normalizedExcludedFolders,
                settings = safeSettings
            )

            if (reason == null) {
                activeTracks.add(track)
            } else {
                excludedScannedUris.add(track.uriString)
                when (reason) {
                    ExclusionReason.IndividualFile -> {
                        matchedIndividualKeys.add(track.uriString)
                        track.canonicalPath?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let {
                            matchedIndividualKeys.add("path:$it")
                        }
                        track.mediaStoreId?.let { matchedIndividualKeys.add("id:$it") }
                    }
                    is ExclusionReason.ExcludedFolder -> Unit
                    ExclusionReason.AutoRingtone -> autoRingtoneCount++
                    ExclusionReason.AutoNotification -> autoNotificationCount++
                    ExclusionReason.AutoAlarm -> autoAlarmCount++
                    ExclusionReason.AutoVoiceRecording -> autoVoiceRecordingCount++
                    ExclusionReason.AutoShortDuration -> autoShortDurationCount++
                }
            }
        }

        // Count any persisted individual exclusions not currently present in the scan (e.g., unmounted SD card)
        val unmatchedPersistedIndividualCount = excludedTracks.count { entity ->
            val byUri = entity.uriString in matchedIndividualKeys
            val byPath = entity.canonicalPath.trim().lowercase().let { it.isNotEmpty() && "path:$it" in matchedIndividualKeys }
            val byId = entity.mediaStoreId != null && "id:${entity.mediaStoreId}" in matchedIndividualKeys
            !(byUri || byPath || byId)
        }

        val allExcludedUris = HashSet<String>(excludedScannedUris.size + excludedUris.size).apply {
            addAll(excludedScannedUris)
            addAll(excludedUris)
        }

        val excludedTrackItems = excludedTracks.map { entity ->
            ExcludedTrackItem(
                uriString = entity.uriString,
                canonicalPath = entity.canonicalPath,
                mediaStoreId = entity.mediaStoreId,
                title = entity.title,
                artist = entity.artist,
                album = entity.album,
                folderName = entity.folderName,
                folderPath = entity.folderPath,
                durationMs = entity.durationMs,
                formatLabel = entity.formatLabel,
                excludedAt = entity.excludedAt
            )
        }

        val excludedFolderItems = excludedFolders.map { entity ->
            ExcludedFolderItem(
                normalizedPath = entity.normalizedPath,
                displayPath = entity.displayPath,
                folderName = entity.folderName,
                affectedFileCount = folderCounts[entity.normalizedPath] ?: 0,
                excludedAt = entity.excludedAt
            )
        }

        val summary = ExclusionSummary(
            totalExcludedFileCount = excludedScannedUris.size + unmatchedPersistedIndividualCount,
            excludedTracks = excludedTrackItems,
            excludedFolders = excludedFolderItems,
            settings = safeSettings,
            autoRingtoneCount = autoRingtoneCount,
            autoNotificationCount = autoNotificationCount,
            autoAlarmCount = autoAlarmCount,
            autoVoiceRecordingCount = autoVoiceRecordingCount,
            autoShortDurationCount = autoShortDurationCount
        )

        return ExclusionEvaluationResult(
            activeTracks = activeTracks,
            excludedTrackUris = allExcludedUris,
            summary = summary
        )
    }

    private fun evaluateSingleTrack(
        track: Track,
        excludedUris: Set<String>,
        excludedCanonicalPaths: Set<String>,
        excludedMediaIds: Set<Long>,
        normalizedExcludedFolders: List<Pair<String, ExcludedFolderEntity>>,
        settings: AudioExclusionSettings
    ): ExclusionReason? {
        if (track.uriString in excludedUris) {
            return ExclusionReason.IndividualFile
        }
        val trackCanon = track.canonicalPath?.trim()?.lowercase().orEmpty()
        if (trackCanon.isNotEmpty() && trackCanon in excludedCanonicalPaths) {
            return ExclusionReason.IndividualFile
        }
        if (track.mediaStoreId != null && track.mediaStoreId in excludedMediaIds) {
            return ExclusionReason.IndividualFile
        }

        for ((normFolder, _) in normalizedExcludedFolders) {
            if (folderMatchesOrIsSubfolder(track.folderPath, normFolder, track.canonicalPath)) {
                return ExclusionReason.ExcludedFolder(normFolder)
            }
        }

        if (settings.excludeRingtoneFolders && isRingtoneTrack(track)) {
            return ExclusionReason.AutoRingtone
        }
        if (settings.excludeNotificationFolders && isNotificationTrack(track)) {
            return ExclusionReason.AutoNotification
        }
        if (settings.excludeAlarmFolders && isAlarmTrack(track)) {
            return ExclusionReason.AutoAlarm
        }
        if (settings.excludeVoiceRecordingFolders && isVoiceRecordingTrack(track)) {
            return ExclusionReason.AutoVoiceRecording
        }
        if (settings.excludeShortAudio && isShortDurationTrack(track, settings.minDurationSeconds)) {
            return ExclusionReason.AutoShortDuration
        }

        return null
    }
}
