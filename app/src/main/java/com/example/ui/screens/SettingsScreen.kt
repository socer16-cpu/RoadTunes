package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioExclusionSettings
import com.example.model.ExcludedFolderItem
import com.example.model.ExcludedTrackItem
import com.example.model.ExclusionSummary
import com.example.model.FolderExclusionCandidate
import com.example.ui.components.CustomMinDurationDialog
import com.example.ui.components.PickFolderToExcludeDialog
import com.example.ui.components.RestoreAllExclusionsDialog
import com.example.ui.components.formatDuration
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DeepOrangeContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

@Composable
fun SettingsScreen(
    exclusionSummary: ExclusionSummary,
    discoverableFolders: List<FolderExclusionCandidate>,
    isScanning: Boolean,
    safSourceCount: Int,
    isEqualizerEnabled: Boolean,
    onUpdateExclusionSettings: (AudioExclusionSettings) -> Unit,
    onRequestExcludeFolder: (folderName: String, folderPath: String) -> Unit,
    onRestoreExcludedTrack: (uriString: String, title: String) -> Unit,
    onRestoreExcludedFolder: (normalizedPath: String, folderName: String) -> Unit,
    onRestoreAllExclusions: (alsoDisableAutoFilters: Boolean) -> Unit,
    onRescanLibrary: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onManageSources: () -> Unit,
    onOpenBatchCoverArt: () -> Unit,
    onPinWidget: () -> Unit,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    var showCustomDurationDialog by remember { mutableStateOf(false) }
    var showPickFolderDialog by remember { mutableStateOf(false) }
    var showRestoreAllDialog by remember { mutableStateOf(false) }

    val settings = exclusionSummary.settings

    if (showCustomDurationDialog) {
        CustomMinDurationDialog(
            currentSeconds = settings.minDurationSeconds,
            onConfirm = { seconds ->
                onUpdateExclusionSettings(
                    settings.copy(
                        excludeShortAudio = true,
                        minDurationSeconds = seconds
                    )
                )
            },
            onDismiss = { showCustomDurationDialog = false }
        )
    }

    if (showPickFolderDialog) {
        PickFolderToExcludeDialog(
            candidates = discoverableFolders,
            onSelectFolder = { candidate ->
                onRequestExcludeFolder(candidate.folderName, candidate.folderPath)
            },
            onDismiss = { showPickFolderDialog = false }
        )
    }

    if (showRestoreAllDialog) {
        RestoreAllExclusionsDialog(
            summary = exclusionSummary,
            onConfirm = { alsoDisableAuto ->
                onRestoreAllExclusions(alsoDisableAuto)
            },
            onDismiss = { showRestoreAllDialog = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))

        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Library exclusions, filtering & audio tools",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            IconButton(
                onClick = onRescanLibrary,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("settings_header_rescan_button")
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        color = BrightOrange,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.action_rescan),
                        tint = BrightOrange
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Section Title: Library Exclusions
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FilterAlt,
                        contentDescription = null,
                        tint = BrightOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_library_exclusions_title).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = BrightOrange
                    )
                }
            }

            // Exclusion Summary Hero Card
            item {
                ExclusionOverviewCard(
                    summary = exclusionSummary,
                    isScanning = isScanning,
                    onRescanLibrary = onRescanLibrary,
                    onRestoreAllClick = { showRestoreAllDialog = true }
                )
            }

            // Automatic Audio Filtering Card
            item {
                AutomaticFilteringCard(
                    summary = exclusionSummary,
                    onUpdateSettings = onUpdateExclusionSettings,
                    onOpenCustomDuration = { showCustomDurationDialog = true }
                )
            }

            // Excluded Folders Card
            item {
                ExcludedFoldersCard(
                    folders = exclusionSummary.excludedFolders,
                    onAddFolderClick = { showPickFolderDialog = true },
                    onRestoreFolder = onRestoreExcludedFolder
                )
            }

            // Excluded Individual Files Card
            item {
                ExcludedFilesCard(
                    tracks = exclusionSummary.excludedTracks,
                    onRestoreTrack = onRestoreExcludedTrack
                )
            }

            // Playback & Library Tools Section
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "AUDIO & LIBRARY TOOLS",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }

            item {
                Surface(
                    color = CharcoalCard,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CharcoalBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsActionRow(
                            icon = Icons.Filled.Equalizer,
                            title = "Audio Equalizer",
                            subtitle = if (isEqualizerEnabled) "Active · Custom frequency bands" else "Off · 5-band graphic EQ",
                            onClick = onOpenEqualizer,
                            testTag = "settings_equalizer_row"
                        )
                        HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.6f))
                        SettingsActionRow(
                            icon = Icons.Filled.Bedtime,
                            title = "Sleep Timer",
                            subtitle = "Pause after duration or end of track",
                            onClick = onOpenSleepTimer,
                            testTag = "settings_sleep_timer_row"
                        )
                        HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.6f))
                        SettingsActionRow(
                            icon = Icons.Filled.Folder,
                            title = "Linked Music Sources",
                            subtitle = if (safSourceCount == 0) "Manage picked folders and audio files" else "$safSourceCount custom SAF source(s) linked",
                            onClick = onManageSources,
                            testTag = "settings_sources_row"
                        )
                        HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.6f))
                        SettingsActionRow(
                            icon = Icons.Filled.AutoAwesome,
                            title = "Auto-Tag ID3 Cover Art",
                            subtitle = "Embed missing artwork directly into MP3 files",
                            onClick = onOpenBatchCoverArt,
                            testTag = "settings_cover_art_row"
                        )
                        HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.6f))
                        SettingsActionRow(
                            icon = Icons.Filled.Widgets,
                            title = "Home Screen Widget",
                            subtitle = "Pin the RoadTunes playback widget",
                            onClick = onPinWidget,
                            testTag = "settings_widget_row"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExclusionOverviewCard(
    summary: ExclusionSummary,
    isScanning: Boolean,
    onRescanLibrary: () -> Unit,
    onRestoreAllClick: () -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BrightOrange.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            DeepOrangeContainer.copy(alpha = 0.55f),
                            CharcoalCard
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${summary.totalExcludedFileCount}",
                        style = MaterialTheme.typography.displayMedium,
                        color = BrightOrange,
                        modifier = Modifier.testTag("total_excluded_count")
                    )
                    Text(
                        text = if (summary.totalExcludedFileCount == 1) {
                            "Excluded audio file"
                        } else {
                            "Total excluded audio files"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Original files stay untouched on storage. Playlists, favorites, and listening history are preserved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            // Breakdown Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatPill(label = "${summary.excludedTracks.size} files")
                StatPill(label = "${summary.excludedFolders.size} folders")
                StatPill(label = "${summary.autoFilteredCount} auto-filtered")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRescanLibrary,
                    enabled = !isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrightOrange,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_rescan_library_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            color = ObsidianBlack,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Rescan Library", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onRestoreAllClick,
                    enabled = summary.hasAnyExclusions,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_restore_all_exclusions_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restore,
                        contentDescription = null,
                        tint = if (summary.hasAnyExclusions) BrightOrange else TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_restore_all),
                        color = if (summary.hasAnyExclusions) TextPrimary else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StatPill(label: String) {
    Surface(
        color = CharcoalElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.border(1.dp, CharcoalBorder, RoundedCornerShape(10.dp))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = WarmAmber,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun AutomaticFilteringCard(
    summary: ExclusionSummary,
    onUpdateSettings: (AudioExclusionSettings) -> Unit,
    onOpenCustomDuration: () -> Unit
) {
    val settings = summary.settings
    val isCustomDuration = settings.minDurationSeconds !in AudioExclusionSettings.PRESET_DURATIONS_SEC

    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CharcoalBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Automatic Audio Filtering",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = "Automatically keep system tones, recordings, and short clips out of your music library and queues.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            AutoFilterToggleRow(
                icon = Icons.Filled.PhoneInTalk,
                title = "Exclude ringtone folders",
                subtitle = buildFilterSubtitle("Skips Ringtones folders & ringtones", summary.autoRingtoneCount),
                checked = settings.excludeRingtoneFolders,
                onCheckedChange = {
                    onUpdateSettings(settings.copy(excludeRingtoneFolders = it))
                },
                testTag = "toggle_exclude_ringtones"
            )
            HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.5f))

            AutoFilterToggleRow(
                icon = Icons.Filled.NotificationsOff,
                title = "Exclude notification sound folders",
                subtitle = buildFilterSubtitle("Skips Notifications & UI sound folders", summary.autoNotificationCount),
                checked = settings.excludeNotificationFolders,
                onCheckedChange = {
                    onUpdateSettings(settings.copy(excludeNotificationFolders = it))
                },
                testTag = "toggle_exclude_notifications"
            )
            HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.5f))

            AutoFilterToggleRow(
                icon = Icons.Filled.Alarm,
                title = "Exclude alarm sound folders",
                subtitle = buildFilterSubtitle("Skips Alarms folders & alarm tones", summary.autoAlarmCount),
                checked = settings.excludeAlarmFolders,
                onCheckedChange = {
                    onUpdateSettings(settings.copy(excludeAlarmFolders = it))
                },
                testTag = "toggle_exclude_alarms"
            )
            HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.5f))

            AutoFilterToggleRow(
                icon = Icons.Filled.Mic,
                title = "Exclude voice recording folders",
                subtitle = buildFilterSubtitle("Skips Recordings, Voice Recorder & call memos", summary.autoVoiceRecordingCount),
                checked = settings.excludeVoiceRecordingFolders,
                onCheckedChange = {
                    onUpdateSettings(settings.copy(excludeVoiceRecordingFolders = it))
                },
                testTag = "toggle_exclude_recordings"
            )
            HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.5f))

            AutoFilterToggleRow(
                icon = Icons.Filled.Timer,
                title = "Exclude short audio files",
                subtitle = buildFilterSubtitle(
                    "Hide audio shorter than ${settings.minDurationSeconds} seconds",
                    summary.autoShortDurationCount
                ),
                checked = settings.excludeShortAudio,
                onCheckedChange = {
                    onUpdateSettings(settings.copy(excludeShortAudio = it))
                },
                testTag = "toggle_exclude_short_audio"
            )

            AnimatedVisibility(visible = settings.excludeShortAudio) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    Text(
                        text = "MINIMUM TRACK DURATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioExclusionSettings.PRESET_DURATIONS_SEC.forEach { sec ->
                            val selected = settings.minDurationSeconds == sec
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onUpdateSettings(settings.copy(minDurationSeconds = sec))
                                },
                                label = { Text("${sec}s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrightOrange,
                                    selectedLabelColor = ObsidianBlack,
                                    containerColor = CharcoalElevated,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CharcoalBorder,
                                    selectedBorderColor = BrightOrange
                                ),
                                modifier = Modifier.testTag("min_duration_chip_$sec")
                            )
                        }

                        FilterChip(
                            selected = isCustomDuration,
                            onClick = onOpenCustomDuration,
                            label = {
                                Text(
                                    if (isCustomDuration) "Custom (${settings.minDurationSeconds}s)"
                                    else "Custom…"
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrightOrange,
                                selectedLabelColor = ObsidianBlack,
                                containerColor = CharcoalElevated,
                                labelColor = TextPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isCustomDuration,
                                borderColor = BrightOrange.copy(alpha = 0.5f),
                                selectedBorderColor = BrightOrange
                            ),
                            modifier = Modifier.testTag("min_duration_chip_custom")
                        )
                    }
                }
            }
        }
    }
}

private fun buildFilterSubtitle(base: String, count: Int): String =
    if (count > 0) "$base · $count hidden" else base

@Composable
private fun AutoFilterToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (checked) BrightOrange.copy(alpha = 0.16f) else CharcoalElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) BrightOrange else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = BrightOrange,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = CharcoalElevated,
                uncheckedBorderColor = CharcoalBorder
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ExcludedFoldersCard(
    folders: List<ExcludedFolderItem>,
    onAddFolderClick: () -> Unit,
    onRestoreFolder: (normalizedPath: String, folderName: String) -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CharcoalBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Excluded Folders (${folders.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                TextButton(
                    onClick = onAddFolderClick,
                    modifier = Modifier.testTag("settings_add_excluded_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = BrightOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Exclude Folder", color = BrightOrange)
                }
            }

            if (folders.isEmpty()) {
                Text(
                    text = "No folders manually excluded. Exclude any folder from a song's ⋮ menu, the Folders tab, or by tapping Exclude Folder above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                folders.forEach { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CharcoalElevated)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOff,
                            contentDescription = null,
                            tint = WarmAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.folderName,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = folder.displayPath,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val countText = if (folder.affectedFileCount == 1) {
                                "1 audio file hidden (including subfolders)"
                            } else {
                                "${folder.affectedFileCount} audio files hidden (including subfolders)"
                            }
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.labelSmall,
                                color = WarmAmber
                            )
                        }
                        TextButton(
                            onClick = { onRestoreFolder(folder.normalizedPath, folder.folderName) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("restore_folder_${folder.normalizedPath}")
                        ) {
                            Text(stringResource(R.string.action_restore), color = BrightOrange)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExcludedFilesCard(
    tracks: List<ExcludedTrackItem>,
    onRestoreTrack: (uriString: String, title: String) -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CharcoalBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Excluded Individual Files (${tracks.size})",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )

            if (tracks.isEmpty()) {
                Text(
                    text = "No individual files excluded. Open any song's ⋮ menu and tap \"Exclude from Library\" to hide it without deleting the file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            } else {
                tracks.forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CharcoalElevated)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VisibilityOff,
                            contentDescription = null,
                            tint = WarmAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${track.artist} · ${track.album}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detailParts = buildList {
                                if (track.durationMs > 0L) add(formatDuration(track.durationMs))
                                if (track.formatLabel.isNotBlank()) add(track.formatLabel)
                                if (track.folderPath.isNotBlank()) add(track.folderPath)
                            }
                            if (detailParts.isNotEmpty()) {
                                Text(
                                    text = detailParts.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = { onRestoreTrack(track.uriString, track.title) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("restore_track_button")
                        ) {
                            Text(stringResource(R.string.action_restore), color = BrightOrange)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BrightOrange.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BrightOrange,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}
