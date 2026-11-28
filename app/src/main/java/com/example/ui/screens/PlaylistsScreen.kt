package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PlaylistUiModel
import com.example.model.SmartPlaylistType
import com.example.model.Track
import com.example.model.TrackStats
import com.example.ui.PlaylistDetailTarget
import com.example.ui.components.PlaylistNameDialog
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRow
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.HeartActive
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

@Composable
fun PlaylistsScreen(
    allTracks: List<Track>,
    favoriteTracks: List<Track>,
    recentlyPlayedTracks: List<Track>,
    mostPlayedTracks: List<Track>,
    playlists: List<PlaylistUiModel>,
    trackStatsMap: Map<String, TrackStats>,
    currentTrackUri: String?,
    isPlaying: Boolean,
    selectedTarget: PlaylistDetailTarget?,
    onOpenTarget: (PlaylistDetailTarget) -> Unit,
    onCloseTarget: () -> Unit,
    onCreatePlaylist: (name: String, description: String) -> Unit,
    onRenamePlaylist: (playlistId: Long, newName: String, description: String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTracksToPlaylist: (Long, List<String>) -> Unit,
    onRemoveTrackFromPlaylist: (Long, String) -> Unit,
    onMovePlaylistTrack: (Long, Int, Int) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddTrackToPlaylist: (Track) -> Unit,
    onUpdateTrackCoverArt: (Track) -> Unit,
    onExcludeTrack: (Track) -> Unit = {},
    onExcludeFolder: (folderName: String, folderPath: String) -> Unit = { _, _ -> },
    onDeleteTrack: (Track) -> Unit = {},
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistUiModel?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<PlaylistUiModel?>(null) }
    val existingPlaylistNames = remember(playlists) {
        playlists.map { it.name.trim().lowercase() }.toSet()
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "Create Playlist",
            existingNames = existingPlaylistNames,
            confirmLabel = "Create",
            onConfirm = { name, desc -> onCreatePlaylist(name, desc) },
            onDismiss = { showCreateDialog = false }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "Edit Playlist",
            initialValue = target.name,
            initialDescription = target.description,
            existingNames = existingPlaylistNames,
            confirmLabel = "Save",
            onConfirm = { newName, newDesc -> onRenamePlaylist(target.id, newName, newDesc) },
            onDismiss = { renameTarget = null }
        )
    }

    deleteConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            containerColor = CharcoalCard,
            title = { Text("Delete \"${target.name}\"?", color = TextPrimary) },
            text = {
                Text(
                    "This removes the playlist from RoadTunes. Your original audio files on storage will not be modified or deleted.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(target.id)
                        deleteConfirmTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ErrorRed,
                        contentColor = ObsidianBlack
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    if (selectedTarget != null) {
        BackHandler { onCloseTarget() }
        PlaylistDetailView(
            target = selectedTarget,
            allTracks = allTracks,
            favoriteTracks = favoriteTracks,
            recentlyPlayedTracks = recentlyPlayedTracks,
            mostPlayedTracks = mostPlayedTracks,
            playlists = playlists,
            trackStatsMap = trackStatsMap,
            currentTrackUri = currentTrackUri,
            isPlaying = isPlaying,
            onBack = onCloseTarget,
            onRenamePlaylist = { renameTarget = it },
            onDeletePlaylist = { deleteConfirmTarget = it },
            onAddTracksToPlaylist = onAddTracksToPlaylist,
            onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
            onMovePlaylistTrack = onMovePlaylistTrack,
            onPlayTracks = onPlayTracks,
            onToggleFavorite = onToggleFavorite,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onAddTrackToPlaylist = onAddTrackToPlaylist,
            onUpdateTrackCoverArt = onUpdateTrackCoverArt,
            onExcludeTrack = onExcludeTrack,
            onExcludeFolder = onExcludeFolder,
            onDeleteTrack = onDeleteTrack,
            bottomContentPadding = bottomContentPadding
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Playlists",
                    style = MaterialTheme.typography.displayMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Smart mixes & local collections",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Button(
                onClick = { showCreateDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("create_playlist_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New")
            }
        }

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Text(
                    text = "SMART LISTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = BrightOrange,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            item {
                SmartPlaylistCard(
                    icon = Icons.Filled.Favorite,
                    iconTint = HeartActive,
                    title = SmartPlaylistType.FAVORITES.title,
                    subtitle = "${favoriteTracks.size} ${SmartPlaylistType.FAVORITES.subtitle.lowercase()}",
                    onClick = { onOpenTarget(PlaylistDetailTarget.Smart(SmartPlaylistType.FAVORITES)) },
                    onPlay = { if (favoriteTracks.isNotEmpty()) onPlayTracks(favoriteTracks, 0, false) }
                )
            }

            item {
                SmartPlaylistCard(
                    icon = Icons.Filled.History,
                    iconTint = WarmAmber,
                    title = SmartPlaylistType.RECENTLY_PLAYED.title,
                    subtitle = "${recentlyPlayedTracks.size} tracks played recently",
                    onClick = { onOpenTarget(PlaylistDetailTarget.Smart(SmartPlaylistType.RECENTLY_PLAYED)) },
                    onPlay = {
                        if (recentlyPlayedTracks.isNotEmpty()) {
                            onPlayTracks(recentlyPlayedTracks, 0, false)
                        }
                    }
                )
            }

            item {
                SmartPlaylistCard(
                    icon = Icons.Filled.LocalFireDepartment,
                    iconTint = BrightOrange,
                    title = SmartPlaylistType.MOST_PLAYED.title,
                    subtitle = "${mostPlayedTracks.size} tracks in rotation",
                    onClick = { onOpenTarget(PlaylistDetailTarget.Smart(SmartPlaylistType.MOST_PLAYED)) },
                    onPlay = {
                        if (mostPlayedTracks.isNotEmpty()) {
                            onPlayTracks(mostPlayedTracks, 0, false)
                        }
                    }
                )
            }

            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "YOUR PLAYLISTS (${playlists.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }

            if (playlists.isEmpty()) {
                item {
                    Surface(
                        color = CharcoalCard,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CharcoalBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = null,
                                tint = BrightOrange,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "No Custom Playlists Yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Create road trip mixes, workout sets, or album collections stored 100% locally.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            } else {
                items(playlists, key = { it.id }) { playlist ->
                    Surface(
                        color = CharcoalCard,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, CharcoalBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .clickable { onOpenTarget(PlaylistDetailTarget.Custom(playlist.id)) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(
                                track = playlist.tracks.firstOrNull(),
                                modifier = Modifier.size(52.dp),
                                shape = RoundedCornerShape(10.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val songCount = if (playlist.tracks.size == 1) "1 song" else "${playlist.tracks.size} songs"
                                val subtitle = if (playlist.description.isNotBlank()) {
                                    "${playlist.description} · $songCount"
                                } else {
                                    songCount
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { renameTarget = playlist },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Rename playlist", tint = TextSecondary)
                            }
                            IconButton(
                                onClick = { deleteConfirmTarget = playlist },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete playlist", tint = ErrorRed)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartPlaylistCard(
    icon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, CharcoalBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            IconButton(
                onClick = onPlay,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "Play $title", tint = BrightOrange)
            }
        }
    }
}

@Composable
private fun PlaylistDetailView(
    target: PlaylistDetailTarget,
    allTracks: List<Track>,
    favoriteTracks: List<Track>,
    recentlyPlayedTracks: List<Track>,
    mostPlayedTracks: List<Track>,
    playlists: List<PlaylistUiModel>,
    trackStatsMap: Map<String, TrackStats>,
    currentTrackUri: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onRenamePlaylist: (PlaylistUiModel) -> Unit,
    onDeletePlaylist: (PlaylistUiModel) -> Unit,
    onAddTracksToPlaylist: (Long, List<String>) -> Unit,
    onRemoveTrackFromPlaylist: (Long, String) -> Unit,
    onMovePlaylistTrack: (Long, Int, Int) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddTrackToPlaylist: (Track) -> Unit,
    onUpdateTrackCoverArt: (Track) -> Unit,
    onExcludeTrack: (Track) -> Unit,
    onExcludeFolder: (folderName: String, folderPath: String) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp
) {
    val customPlaylist = (target as? PlaylistDetailTarget.Custom)?.let { custom ->
        playlists.firstOrNull { it.id == custom.playlistId }
    }
    val tracks: List<Track> = when (target) {
        is PlaylistDetailTarget.Smart -> when (target.type) {
            SmartPlaylistType.FAVORITES -> favoriteTracks
            SmartPlaylistType.RECENTLY_PLAYED -> recentlyPlayedTracks
            SmartPlaylistType.MOST_PLAYED -> mostPlayedTracks
        }
        is PlaylistDetailTarget.Custom -> customPlaylist?.tracks.orEmpty()
    }
    val title = when (target) {
        is PlaylistDetailTarget.Smart -> target.type.title
        is PlaylistDetailTarget.Custom -> customPlaylist?.name ?: "Playlist"
    }

    var showMultiAddDialog by remember { mutableStateOf(false) }

    if (showMultiAddDialog && customPlaylist != null) {
        MultiSelectTracksDialog(
            allTracks = allTracks,
            alreadyInPlaylistUris = customPlaylist.tracks.map { it.uriString }.toSet(),
            onConfirm = { selectedUris ->
                onAddTracksToPlaylist(customPlaylist.id, selectedUris)
                showMultiAddDialog = false
            },
            onDismiss = { showMultiAddDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val countText = if (tracks.size == 1) "1 song" else "${tracks.size} songs"
                val detailSubtitle = if (!customPlaylist?.description.isNullOrBlank()) {
                    "${customPlaylist?.description} · $countText"
                } else {
                    countText
                }
                Text(
                    text = detailSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (customPlaylist != null) {
                IconButton(
                    onClick = { showMultiAddDialog = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = "Add songs",
                        tint = BrightOrange
                    )
                }
                IconButton(
                    onClick = { onRenamePlaylist(customPlaylist) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Rename", tint = TextSecondary)
                }
                IconButton(
                    onClick = { onDeletePlaylist(customPlaylist) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = ErrorRed)
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onPlayTracks(tracks, 0, false) },
                enabled = tracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play")
            }
            OutlinedButton(
                onClick = {
                    if (tracks.isNotEmpty()) onPlayTracks(tracks, tracks.indices.random(), true)
                },
                enabled = tracks.isNotEmpty(),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = null, tint = BrightOrange)
                Spacer(Modifier.width(6.dp))
                Text("Shuffle", color = TextPrimary)
            }
        }

        Spacer(Modifier.height(12.dp))

        if (tracks.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "No songs in this list yet.",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondary
                    )
                    if (customPlaylist != null) {
                        Button(
                            onClick = { showMultiAddDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrightOrange,
                                contentColor = ObsidianBlack
                            )
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Add Songs")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = bottomContentPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(tracks, key = { _, t -> t.uriString }) { idx, track ->
                    val stats = trackStatsMap[track.uriString]
                    val extraBadge = if (target is PlaylistDetailTarget.Smart &&
                        target.type == SmartPlaylistType.MOST_PLAYED &&
                        (stats?.playCount ?: 0) > 0
                    ) {
                        "${stats?.playCount} plays"
                    } else {
                        track.formatLabel
                    }

                    TrackRow(
                        track = track,
                        isCurrentTrack = track.uriString == currentTrackUri,
                        isPlaying = isPlaying && track.uriString == currentTrackUri,
                        isFavorite = stats?.isFavorite == true,
                        onClick = { onPlayTracks(tracks, idx, false) },
                        onToggleFavorite = { onToggleFavorite(track.uriString) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onAddToPlaylist = { onAddTrackToPlaylist(track) },
                        onUpdateCoverArt = { onUpdateTrackCoverArt(track) },
                        onExcludeTrack = { onExcludeTrack(track) },
                        onExcludeFolder = { onExcludeFolder(track.folderName, track.folderPath) },
                        onDeleteTrack = { onDeleteTrack(track) },
                        extraBadgeText = extraBadge,
                        trailingActionContent = if (customPlaylist != null) {
                            {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) onMovePlaylistTrack(customPlaylist.id, idx, idx - 1)
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.ArrowUpward,
                                            contentDescription = "Move up",
                                            tint = if (idx > 0) TextSecondary else TextMuted
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < tracks.lastIndex) {
                                                onMovePlaylistTrack(customPlaylist.id, idx, idx + 1)
                                            }
                                        },
                                        enabled = idx < tracks.lastIndex,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.ArrowDownward,
                                            contentDescription = "Move down",
                                            tint = if (idx < tracks.lastIndex) TextSecondary else TextMuted
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            onRemoveTrackFromPlaylist(customPlaylist.id, track.uriString)
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Remove from playlist",
                                            tint = ErrorRed
                                        )
                                    }
                                }
                            }
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiSelectTracksDialog(
    allTracks: List<Track>,
    alreadyInPlaylistUris: Set<String>,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val candidates = remember(allTracks, alreadyInPlaylistUris) {
        allTracks.filter { it.uriString !in alreadyInPlaylistUris }
    }
    val filteredCandidates = remember(candidates, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) candidates
        else candidates.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }
    }
    val selected = remember { mutableStateListOf<String>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalCard,
        title = { Text("Add Songs to Playlist", color = TextPrimary) },
        text = {
            if (candidates.isEmpty()) {
                Text("All tracks in your library are already in this playlist.", color = TextSecondary)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Filter by song, artist, or album") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary)
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear filter", tint = TextSecondary)
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("playlist_add_songs_search")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selected.size} selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = BrightOrange
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    filteredCandidates.forEach { track ->
                                        if (track.uriString !in selected) {
                                            selected.add(track.uriString)
                                        }
                                    }
                                },
                                enabled = filteredCandidates.isNotEmpty()
                            ) {
                                Text("Select All", color = BrightOrange)
                            }
                            if (selected.isNotEmpty()) {
                                TextButton(onClick = { selected.clear() }) {
                                    Text("Clear", color = TextSecondary)
                                }
                            }
                        }
                    }

                    if (filteredCandidates.isEmpty()) {
                        Text(
                            text = "No matching songs found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredCandidates, key = { it.uriString }) { track ->
                                val isChecked = track.uriString in selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CharcoalElevated)
                                        .clickable {
                                            if (isChecked) selected.remove(track.uriString)
                                            else selected.add(track.uriString)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked) {
                                                if (track.uriString !in selected) selected.add(track.uriString)
                                            } else {
                                                selected.remove(track.uriString)
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = BrightOrange,
                                            checkmarkColor = ObsidianBlack
                                        )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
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
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selected.toList()) },
                enabled = selected.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                modifier = Modifier.testTag("playlist_add_songs_confirm")
            ) {
                Text("Add (${selected.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
