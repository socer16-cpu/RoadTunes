package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioExclusionSettings
import com.example.model.ExclusionSummary
import com.example.model.FolderExclusionCandidate
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

@Composable
fun ExcludeFolderConfirmDialog(
    folderName: String,
    folderPath: String,
    affectedFileCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val fileCountLabel = if (affectedFileCount == 1) {
        "1 audio file affected"
    } else {
        "$affectedFileCount audio files affected"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        icon = {
            Surface(
                color = WarmAmber.copy(alpha = 0.18f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.FolderOff,
                    contentDescription = null,
                    tint = WarmAmber,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = "Exclude Folder from Library?",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = CharcoalElevated,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CharcoalBorder, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = folderName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = folderPath,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = BrightOrange.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                text = "$fileCountLabel (including subfolders)",
                                style = MaterialTheme.typography.labelMedium,
                                color = BrightOrange,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "RoadTunes will hide all current and future audio files inside this folder and its subfolders. Original files on your device will not be deleted or modified, and your playlists, favorites, and play history will be preserved if you restore this folder later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("confirm_exclude_folder_button")
            ) {
                Text(stringResource(R.string.action_exclude_folder))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_exclude_folder_button")
            ) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}

@Composable
fun CustomMinDurationDialog(
    currentSeconds: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var inputText by remember(currentSeconds) { mutableStateOf(currentSeconds.toString()) }
    val parsed = inputText.trim().toIntOrNull()
    val isValid = parsed != null &&
        parsed in AudioExclusionSettings.MIN_CUSTOM_DURATION_SEC..AudioExclusionSettings.MAX_CUSTOM_DURATION_SEC

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        icon = {
            Surface(
                color = BrightOrange.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Custom Minimum Duration",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Audio files shorter than this length will be excluded from your library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { raw ->
                        inputText = raw.filter { it.isDigit() }.take(4)
                    },
                    label = { Text("Minimum duration (seconds)") },
                    placeholder = { Text("e.g., 45") },
                    singleLine = true,
                    isError = inputText.isNotEmpty() && !isValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    supportingText = {
                        if (inputText.isNotEmpty() && !isValid) {
                            Text(
                                text = "Enter a value between ${AudioExclusionSettings.MIN_CUSTOM_DURATION_SEC} and ${AudioExclusionSettings.MAX_CUSTOM_DURATION_SEC} seconds.",
                                color = ErrorRed
                            )
                        } else {
                            Text(
                                text = "Range: ${AudioExclusionSettings.MIN_CUSTOM_DURATION_SEC}–${AudioExclusionSettings.MAX_CUSTOM_DURATION_SEC} seconds",
                                color = TextMuted
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_min_duration_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isValid && parsed != null) {
                        onConfirm(parsed)
                        onDismiss()
                    }
                },
                enabled = isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("confirm_custom_min_duration_button")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}

@Composable
fun PickFolderToExcludeDialog(
    candidates: List<FolderExclusionCandidate>,
    onSelectFolder: (FolderExclusionCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = {
            Text(
                text = "Exclude a Folder",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        },
        text = {
            if (candidates.isEmpty()) {
                Text(
                    text = "No additional audio folders are available to exclude. Rescan your library or add music folders first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(candidates, key = { it.normalizedPath }) { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CharcoalElevated)
                                .border(1.dp, CharcoalBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectFolder(candidate)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Folder,
                                contentDescription = null,
                                tint = BrightOrange,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.folderName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = candidate.folderPath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val countLabel = if (candidate.affectedFileCount == 1) "1 file" else "${candidate.affectedFileCount} files"
                                Text(
                                    text = countLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WarmAmber
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSecondary)
            }
        }
    )
}

@Composable
fun RestoreAllExclusionsDialog(
    summary: ExclusionSummary,
    onConfirm: (alsoDisableAutoFilters: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val hasActiveAutoFilters = summary.autoFilteredCount > 0 ||
        summary.settings.excludeRingtoneFolders ||
        summary.settings.excludeNotificationFolders ||
        summary.settings.excludeAlarmFolders ||
        summary.settings.excludeVoiceRecordingFolders ||
        summary.settings.excludeShortAudio

    var alsoDisableAutoFilters by remember(summary) {
        mutableStateOf(!summary.hasManualExclusions && hasActiveAutoFilters)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        icon = {
            Surface(
                color = BrightOrange.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Restore,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Restore All Exclusions?",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "This clears all manually excluded files (${summary.excludedTracks.size}) and folders (${summary.excludedFolders.size}) so those songs return to your library with their playlists, favorites, and play history intact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (hasActiveAutoFilters) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CharcoalElevated)
                            .clickable { alsoDisableAutoFilters = !alsoDisableAutoFilters }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = alsoDisableAutoFilters,
                            onCheckedChange = { alsoDisableAutoFilters = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = BrightOrange,
                                checkmarkColor = ObsidianBlack
                            )
                        )
                        Text(
                            text = "Also turn off automatic audio filters",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(alsoDisableAutoFilters)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("confirm_restore_all_exclusions_button")
            ) {
                Text(stringResource(R.string.action_restore_all))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}
