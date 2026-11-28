package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SafSourceEntity
import com.example.model.PlaylistUiModel
import com.example.model.SleepTimerPreset
import com.example.model.Track
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<Track>,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onClearQueue: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = BrightOrange
                    )
                    Text(
                        text = "Playback Queue (${queue.size})",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                }
                if (queue.isNotEmpty()) {
                    TextButton(
                        onClick = onClearQueue,
                        modifier = Modifier.testTag("queue_clear_button")
                    ) {
                        Text("Clear", color = ErrorRed)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (queue.isEmpty()) {
                Text(
                    text = "Your queue is empty. Tap any song or album to start playing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 28.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(queue, key = { idx, item -> "${idx}_${item.uriString}" }) { idx, track ->
                        val isCurrent = idx == currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCurrent) BrightOrange.copy(alpha = 0.16f)
                                    else CharcoalElevated
                                )
                                .clickable { onJumpToIndex(idx) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                track = track,
                                modifier = Modifier.size(44.dp),
                                shape = RoundedCornerShape(8.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) BrightOrange else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { if (idx > 0) onMoveItem(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowUpward,
                                    contentDescription = "Move up",
                                    tint = if (idx > 0) TextSecondary else TextMuted
                                )
                            }
                            IconButton(
                                onClick = { if (idx < queue.lastIndex) onMoveItem(idx, idx + 1) },
                                enabled = idx < queue.lastIndex,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ArrowDownward,
                                    contentDescription = "Move down",
                                    tint = if (idx < queue.lastIndex) TextSecondary else TextMuted
                                )
                            }
                            IconButton(
                                onClick = { onRemoveItem(idx) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove from queue",
                                    tint = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerBottomSheet(
    remainingMs: Long,
    isEndOfTrack: Boolean,
    onSelectMinutes: (Int) -> Unit,
    onExtendMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val isActive = remainingMs > 0L || isEndOfTrack
    var customMinutes by remember { mutableIntStateOf(20) }
    val durationPresets = remember {
        SleepTimerPreset.entries.filter { it.minutes != null }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Master Enable / Disable Toggle Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bedtime,
                        contentDescription = null,
                        tint = BrightOrange
                    )
                    Column {
                        Text(
                            text = "Sleep Timer",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (isActive) "Active · Auto-pause enabled" else "Off · Tap to schedule pause",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                Switch(
                    checked = isActive,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            onSelectMinutes(customMinutes)
                        } else {
                            onCancelTimer()
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBlack,
                        checkedTrackColor = BrightOrange,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = CharcoalElevated,
                        uncheckedBorderColor = CharcoalBorder
                    ),
                    modifier = Modifier.testTag("sleep_timer_switch")
                )
            }

            // Live Active Status Banner with +5 min & Turn Off
            if (isActive) {
                Surface(
                    color = BrightOrange.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BrightOrange.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column {
                            Text(
                                text = if (isEndOfTrack) "Pausing when current track ends"
                                else "Pausing in ${formatDuration(remainingMs)}",
                                style = MaterialTheme.typography.titleLarge,
                                color = BrightOrange
                            )
                            Text(
                                text = if (isEndOfTrack) {
                                    "Playback pauses automatically as soon as this song finishes"
                                } else {
                                    "Audio gently fades out over the final 3 seconds before pausing"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!isEndOfTrack) {
                                Button(
                                    onClick = { onExtendMinutes(5) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = BrightOrange,
                                        contentColor = ObsidianBlack
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sleep_timer_extend_5m")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+5 min")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    onCancelTimer()
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sleep_timer_cancel")
                            ) {
                                Text("Turn Off", color = TextPrimary)
                            }
                        }
                    }
                }
            }

            // Dedicated "End of Current Track" Toggle Option
            Surface(
                color = if (isEndOfTrack) BrightOrange.copy(alpha = 0.16f) else CharcoalElevated,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(
                        1.dp,
                        if (isEndOfTrack) BrightOrange else CharcoalBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable {
                        if (isEndOfTrack) {
                            onCancelTimer()
                        } else {
                            onSelectEndOfTrack()
                            onDismiss()
                        }
                    }
                    .testTag("sleep_timer_end_of_track")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = null,
                            tint = if (isEndOfTrack) BrightOrange else TextSecondary
                        )
                        Column {
                            Text(
                                text = "End of current track",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isEndOfTrack) BrightOrange else TextPrimary
                            )
                            Text(
                                text = "Pause right after this song finishes",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    if (isEndOfTrack) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Active",
                            tint = BrightOrange
                        )
                    } else {
                        Text(
                            text = "Select",
                            style = MaterialTheme.typography.labelLarge,
                            color = BrightOrange
                        )
                    }
                }
            }

            // Quick Duration Presets (2 rows of 3)
            Text(
                text = "QUICK DURATIONS",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )

            durationPresets.chunked(3).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowPresets.forEach { preset ->
                        val mins = preset.minutes ?: return@forEach
                        Surface(
                            color = CharcoalElevated,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, CharcoalBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    customMinutes = mins
                                    onSelectMinutes(mins)
                                    onDismiss()
                                }
                                .testTag("sleep_preset_$mins")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Custom Duration Slider & Stepper
            HorizontalDivider(color = CharcoalBorder)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CUSTOM DURATION",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "$customMinutes min",
                        style = MaterialTheme.typography.titleMedium,
                        color = BrightOrange
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { customMinutes = (customMinutes - 5).coerceAtLeast(1) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = "Decrease 5 minutes",
                            tint = TextPrimary
                        )
                    }

                    Slider(
                        value = customMinutes.toFloat(),
                        onValueChange = { customMinutes = it.toInt().coerceIn(1, 120) },
                        valueRange = 1f..120f,
                        colors = SliderDefaults.colors(
                            thumbColor = BrightOrange,
                            activeTrackColor = BrightOrange,
                            inactiveTrackColor = CharcoalElevated
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sleep_timer_custom_slider")
                    )

                    IconButton(
                        onClick = { customMinutes = (customMinutes + 5).coerceAtMost(120) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Increase 5 minutes",
                            tint = TextPrimary
                        )
                    }
                }

                Button(
                    onClick = {
                        onSelectMinutes(customMinutes)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrightOrange,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sleep_timer_custom_start")
                ) {
                    Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Set $customMinutes min Sleep Timer")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistBottomSheet(
    playlists: List<PlaylistUiModel>,
    targetTrack: Track? = null,
    onSelectPlaylist: (Long) -> Unit,
    onCreateNewPlaylist: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showCreateField by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    val existingNamesLower = remember(playlists) {
        playlists.map { it.name.trim().lowercase() }.toSet()
    }
    val trimmedName = newName.trim()
    val isDuplicate = trimmedName.isNotEmpty() && trimmedName.lowercase() in existingNamesLower
    val isTooLong = trimmedName.length > 60

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Add to Playlist",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                if (targetTrack != null) {
                    Text(
                        text = "${targetTrack.title} · ${targetTrack.artist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showCreateField) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { if (it.length <= 60) newName = it },
                            label = { Text("Playlist name") },
                            singleLine = true,
                            isError = isDuplicate || isTooLong,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("quick_playlist_name_input")
                        )
                        Button(
                            onClick = {
                                if (trimmedName.isNotEmpty() && !isDuplicate && !isTooLong) {
                                    onCreateNewPlaylist(trimmedName)
                                    onDismiss()
                                }
                            },
                            enabled = trimmedName.isNotEmpty() && !isDuplicate && !isTooLong,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrightOrange,
                                contentColor = ObsidianBlack
                            ),
                            modifier = Modifier.testTag("quick_playlist_create_button")
                        ) {
                            Text("Create")
                        }
                    }
                    if (isDuplicate) {
                        Text(
                            text = "A playlist with this name already exists.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRed
                        )
                    }
                }
            } else {
                Surface(
                    color = BrightOrange.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showCreateField = true }
                        .testTag("add_to_new_playlist_row")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = BrightOrange)
                        Text(
                            text = "New Playlist",
                            style = MaterialTheme.typography.titleMedium,
                            color = BrightOrange
                        )
                    }
                }
            }

            if (playlists.isEmpty()) {
                Text(
                    text = "No custom playlists yet. Create one above!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                HorizontalDivider(color = CharcoalBorder)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(playlists, key = { _, p -> p.id }) { _, playlist ->
                        val alreadyAdded = targetTrack != null &&
                            playlist.tracks.any { it.uriString == targetTrack.uriString }
                        Surface(
                            color = if (alreadyAdded) BrightOrange.copy(alpha = 0.12f) else CharcoalElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (alreadyAdded) BrightOrange.copy(alpha = 0.45f) else CharcoalBorder.copy(alpha = 0.4f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    onSelectPlaylist(playlist.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val countLabel = if (playlist.tracks.size == 1) "1 song" else "${playlist.tracks.size} songs"
                                    val subtitle = if (playlist.description.isNotBlank()) {
                                        "${playlist.description} · $countLabel"
                                    } else {
                                        countLabel
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (alreadyAdded) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = "Already in playlist",
                                            tint = BrightOrange,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Added",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = BrightOrange
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistNameDialog(
    title: String,
    initialValue: String = "",
    initialDescription: String = "",
    existingNames: Set<String> = emptySet(),
    confirmLabel: String,
    onConfirm: (name: String, description: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(initialValue) { mutableStateOf(initialValue) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }

    val trimmedName = name.trim()
    val initialNormalized = initialValue.trim().lowercase()
    val isDuplicate = trimmedName.isNotEmpty() &&
        trimmedName.lowercase() != initialNormalized &&
        trimmedName.lowercase() in existingNames
    val canSubmit = trimmedName.isNotEmpty() && trimmedName.length <= 60 && !isDuplicate

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text(title, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Playlist name") },
                    placeholder = { Text("e.g., Highway Classics") },
                    singleLine = true,
                    isError = isDuplicate,
                    supportingText = {
                        when {
                            isDuplicate -> Text("A playlist with this name already exists.", color = ErrorRed)
                            else -> Text("${trimmedName.length}/60", color = TextMuted)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 160) description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Add a note for this mix") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_description_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (canSubmit) {
                        onConfirm(trimmedName, description.trim())
                        onDismiss()
                    }
                },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                modifier = Modifier.testTag("playlist_name_confirm")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
fun DeleteTrackConfirmDialog(
    track: Track,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        icon = {
            Surface(
                color = ErrorRed.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = ErrorRed,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(28.dp)
                )
            }
        },
        title = {
            Text(
                text = stringResource(R.string.delete_song_dialog_title),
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackArtwork(
                            track = track,
                            modifier = Modifier.size(48.dp),
                            shape = RoundedCornerShape(8.dp)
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
                            Text(
                                text = "${track.formatLabel} · ${track.folderName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.delete_song_dialog_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ErrorRed,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("confirm_delete_track_button")
            ) {
                Text(stringResource(R.string.delete_song_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_delete_track_button")
            ) {
                Text(stringResource(R.string.action_cancel), color = TextSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafSourcesBottomSheet(
    sources: List<SafSourceEntity>,
    onAddFolder: () -> Unit,
    onAddFiles: () -> Unit,
    onRemoveSource: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingRemoveSource by remember { mutableStateOf<SafSourceEntity?>(null) }

    pendingRemoveSource?.let { source ->
        AlertDialog(
            onDismissRequest = { pendingRemoveSource = null },
            containerColor = CharcoalCard,
            title = { Text("Remove \"${source.displayName}\"?", color = TextPrimary) },
            text = {
                Text(
                    "This removes this source from RoadTunes. Your original audio files on device storage will not be deleted.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveSource(source.uriString)
                        pendingRemoveSource = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorRed,
                        contentColor = ObsidianBlack
                    ),
                    modifier = Modifier.testTag("confirm_remove_source_button")
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveSource = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Selected Music Sources",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Manually selected folders and files stay linked and are rescanned automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAddFolder,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrightOrange,
                        contentColor = ObsidianBlack
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Folder")
                }
                OutlinedButton(
                    onClick = onAddFiles,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Files", color = TextPrimary)
                }
            }

            if (sources.isEmpty()) {
                Text(
                    text = "No manual folders or files added yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextMuted,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(sources, key = { _, s -> s.uriString }) { _, source ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CharcoalElevated)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (source.isTree) Icons.Filled.Folder else Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = BrightOrange
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (source.isTree) "Folder Tree" else "Audio File",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            IconButton(
                                onClick = { pendingRemoveSource = source },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Remove source",
                                    tint = ErrorRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
