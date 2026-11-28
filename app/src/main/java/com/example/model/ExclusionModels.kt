package com.example.model

import kotlinx.serialization.Serializable

@Serializable
data class AudioExclusionSettings(
    val excludeRingtoneFolders: Boolean = true,
    val excludeNotificationFolders: Boolean = true,
    val excludeAlarmFolders: Boolean = true,
    val excludeVoiceRecordingFolders: Boolean = false,
    val excludeShortAudio: Boolean = false,
    val minDurationSeconds: Int = 30
) {
    fun normalized(): AudioExclusionSettings = copy(
        minDurationSeconds = minDurationSeconds.coerceIn(MIN_CUSTOM_DURATION_SEC, MAX_CUSTOM_DURATION_SEC)
    )

    companion object {
        val PRESET_DURATIONS_SEC = listOf(15, 30, 60, 90)
        const val MIN_CUSTOM_DURATION_SEC = 1
        const val MAX_CUSTOM_DURATION_SEC = 3600
    }
}

sealed interface ExclusionReason {
    data object IndividualFile : ExclusionReason
    data class ExcludedFolder(val normalizedPath: String) : ExclusionReason
    data object AutoRingtone : ExclusionReason
    data object AutoNotification : ExclusionReason
    data object AutoAlarm : ExclusionReason
    data object AutoVoiceRecording : ExclusionReason
    data object AutoShortDuration : ExclusionReason
}

data class ExcludedTrackItem(
    val uriString: String,
    val canonicalPath: String,
    val mediaStoreId: Long?,
    val title: String,
    val artist: String,
    val album: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long,
    val formatLabel: String,
    val excludedAt: Long
)

data class ExcludedFolderItem(
    val normalizedPath: String,
    val displayPath: String,
    val folderName: String,
    val affectedFileCount: Int,
    val excludedAt: Long
)

data class FolderExclusionCandidate(
    val folderName: String,
    val folderPath: String,
    val normalizedPath: String,
    val affectedFileCount: Int
)

data class ExclusionSummary(
    val totalExcludedFileCount: Int = 0,
    val excludedTracks: List<ExcludedTrackItem> = emptyList(),
    val excludedFolders: List<ExcludedFolderItem> = emptyList(),
    val settings: AudioExclusionSettings = AudioExclusionSettings(),
    val autoRingtoneCount: Int = 0,
    val autoNotificationCount: Int = 0,
    val autoAlarmCount: Int = 0,
    val autoVoiceRecordingCount: Int = 0,
    val autoShortDurationCount: Int = 0
) {
    val autoFilteredCount: Int
        get() = autoRingtoneCount + autoNotificationCount + autoAlarmCount +
            autoVoiceRecordingCount + autoShortDurationCount

    val hasManualExclusions: Boolean
        get() = excludedTracks.isNotEmpty() || excludedFolders.isNotEmpty()

    val hasAnyExclusions: Boolean
        get() = hasManualExclusions || totalExcludedFileCount > 0
}
