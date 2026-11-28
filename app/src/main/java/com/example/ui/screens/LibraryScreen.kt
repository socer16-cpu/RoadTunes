package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlbumGroup
import com.example.model.ArtistGroup
import com.example.model.FolderGroup
import com.example.model.GenreGroup
import com.example.model.LibraryCategory
import com.example.model.Track
import com.example.model.TrackStats
import com.example.ui.LibraryDrillDown
import com.example.ui.components.TrackArtwork
import com.example.ui.components.TrackRow
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

@Composable
fun LibraryScreen(
    allTracks: List<Track>,
    filteredTracks: List<Track>,
    albums: List<AlbumGroup>,
    artists: List<ArtistGroup>,
    genres: List<GenreGroup>,
    folders: List<FolderGroup>,
    trackStatsMap: Map<String, TrackStats>,
    currentTrackUri: String?,
    isPlaying: Boolean,
    hasAudioPermission: Boolean,
    isScanning: Boolean,
    searchQuery: String,
    selectedCategory: LibraryCategory,
    drillDown: LibraryDrillDown?,
    safSourceCount: Int,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (LibraryCategory) -> Unit,
    onOpenDrillDown: (LibraryDrillDown) -> Unit,
    onCloseDrillDown: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onShuffleAll: (List<Track>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onRequestPermission: () -> Unit,
    onAddFolder: () -> Unit,
    onAddFiles: () -> Unit,
    onManageSources: () -> Unit,
    onRescan: () -> Unit,
    onOpenDrivingMode: () -> Unit,
    onOpenEqualizer: () -> Unit,
    isEqualizerEnabled: Boolean,
    onOpenBatchCoverArt: () -> Unit,
    onPinWidget: () -> Unit,
    onUpdateTrackCoverArt: (Track) -> Unit,
    onExcludeTrack: (Track) -> Unit = {},
    onExcludeFolder: (folderName: String, folderPath: String) -> Unit = { _, _ -> },
    onDeleteTrack: (Track) -> Unit = {},
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    if (drillDown != null) {
        BackHandler { onCloseDrillDown() }
        val drillTracks = when (drillDown) {
            is LibraryDrillDown.Album -> albums.firstOrNull { it.name == drillDown.name }?.tracks.orEmpty()
            is LibraryDrillDown.Artist -> artists.firstOrNull { it.name == drillDown.name }?.tracks.orEmpty()
            is LibraryDrillDown.Genre -> genres.firstOrNull { it.name == drillDown.name }?.tracks.orEmpty()
            is LibraryDrillDown.Folder -> folders.firstOrNull { it.folderPath == drillDown.folderPath }?.tracks.orEmpty()
        }
        val title = when (drillDown) {
            is LibraryDrillDown.Album -> drillDown.name
            is LibraryDrillDown.Artist -> drillDown.name
            is LibraryDrillDown.Genre -> drillDown.name
            is LibraryDrillDown.Folder -> drillDown.folderName
        }
        val subtitle = when (drillDown) {
            is LibraryDrillDown.Album -> "${drillTracks.firstOrNull()?.artist.orEmpty()} · ${drillTracks.size} songs"
            is LibraryDrillDown.Artist -> "${drillTracks.size} songs"
            is LibraryDrillDown.Genre -> "${drillTracks.size} songs"
            is LibraryDrillDown.Folder -> drillDown.folderPath
        }

        DrillDownTracksScreen(
            title = title,
            subtitle = subtitle,
            tracks = drillTracks,
            trackStatsMap = trackStatsMap,
            currentTrackUri = currentTrackUri,
            isPlaying = isPlaying,
            onBack = onCloseDrillDown,
            onPlayTracks = onPlayTracks,
            onToggleFavorite = onToggleFavorite,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onAddToPlaylist = onAddToPlaylist,
            onUpdateTrackCoverArt = onUpdateTrackCoverArt,
            onExcludeTrack = onExcludeTrack,
            onExcludeFolder = onExcludeFolder,
            onExcludeCurrentFolder = (drillDown as? LibraryDrillDown.Folder)?.let { folderDrill ->
                { onExcludeFolder(folderDrill.folderName, folderDrill.folderPath) }
            },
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
        Spacer(modifier = Modifier.height(10.dp))

        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "RoadTunes",
                    style = MaterialTheme.typography.displayMedium,
                    color = TextPrimary
                )
                Text(
                    text = "${allTracks.size} offline tracks",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = BrightOrange.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, BrightOrange.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenDrivingMode)
                        .testTag("open_driving_mode_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = stringResource(R.string.action_driving_mode),
                            tint = BrightOrange,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Drive",
                            style = MaterialTheme.typography.labelLarge,
                            color = BrightOrange
                        )
                    }
                }

                IconButton(
                    onClick = onRescan,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("rescan_library_button")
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
                            tint = TextPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = BrightOrange)
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = CharcoalElevated,
                unfocusedContainerColor = CharcoalElevated,
                focusedBorderColor = BrightOrange,
                unfocusedBorderColor = CharcoalBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("library_search_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Actions Strip (Shuffle All + Add Folder/Files + Sources)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { onShuffleAll(filteredTracks.ifEmpty { allTracks }) },
                enabled = allTracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("shuffle_all_button")
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_shuffle_all))
            }

            OutlinedButton(
                onClick = onAddFolder,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("add_folder_button")
            ) {
                Icon(
                    Icons.Filled.CreateNewFolder,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Add Folder", color = TextPrimary)
            }

            OutlinedButton(
                onClick = onAddFiles,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("add_files_button")
            ) {
                Icon(
                    Icons.Filled.MusicNote,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Add Files", color = TextPrimary)
            }

            OutlinedButton(
                onClick = onOpenEqualizer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("library_equalizer_button")
            ) {
                Icon(
                    Icons.Filled.Equalizer,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isEqualizerEnabled) "EQ On" else stringResource(R.string.action_equalizer),
                    color = if (isEqualizerEnabled) BrightOrange else TextPrimary
                )
            }

            OutlinedButton(
                onClick = onOpenBatchCoverArt,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("batch_cover_art_button")
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Cover Art", color = TextPrimary)
            }

            OutlinedButton(
                onClick = onPinWidget,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("pin_widget_button")
            ) {
                Icon(
                    Icons.Filled.Widgets,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_pin_widget), color = TextPrimary)
            }

            if (safSourceCount > 0) {
                OutlinedButton(
                    onClick = onManageSources,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Sources ($safSourceCount)", color = TextSecondary)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryCategory.entries.forEach { category ->
                val selected = selectedCategory == category
                FilterChip(
                    selected = selected,
                    onClick = { onSelectCategory(category) },
                    label = { Text(category.label) },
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
                    modifier = Modifier.testTag("category_chip_${category.name.lowercase()}")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!hasAudioPermission && allTracks.isEmpty()) {
            EmptyPermissionCard(
                onRequestPermission = onRequestPermission,
                onAddFolder = onAddFolder,
                onAddFiles = onAddFiles
            )
        } else if (allTracks.isEmpty() && !isScanning) {
            EmptyLibraryCard(
                hasPermission = hasAudioPermission,
                onRequestPermission = onRequestPermission,
                onAddFolder = onAddFolder,
                onAddFiles = onAddFiles,
                onRescan = onRescan
            )
        } else {
            when (selectedCategory) {
                LibraryCategory.SONGS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = filteredTracks,
                            key = { _, t -> t.uriString }
                        ) { index, track ->
                            val stats = trackStatsMap[track.uriString]
                            TrackRow(
                                track = track,
                                isCurrentTrack = track.uriString == currentTrackUri,
                                isPlaying = isPlaying && track.uriString == currentTrackUri,
                                isFavorite = stats?.isFavorite == true,
                                onClick = { onPlayTracks(filteredTracks, index, false) },
                                onToggleFavorite = { onToggleFavorite(track.uriString) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onUpdateCoverArt = { onUpdateTrackCoverArt(track) },
                                onExcludeTrack = { onExcludeTrack(track) },
                                onExcludeFolder = { onExcludeFolder(track.folderName, track.folderPath) },
                                onDeleteTrack = { onDeleteTrack(track) },
                                extraBadgeText = track.formatLabel
                            )
                        }
                    }
                }

                LibraryCategory.ALBUMS -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 152.dp),
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(albums, key = { it.name }) { album ->
                            Surface(
                                color = CharcoalCard,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(1.dp, CharcoalBorder, RoundedCornerShape(16.dp))
                                    .clickable { onOpenDrillDown(LibraryDrillDown.Album(album.name)) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    TrackArtwork(
                                        track = album.coverTrack,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = album.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${album.artist} · ${album.tracks.size} tracks",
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

                LibraryCategory.ARTISTS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(artists, key = { it.name }) { artist ->
                            GroupListCard(
                                icon = Icons.Filled.Person,
                                title = artist.name,
                                subtitle = "${artist.albumCount} albums · ${artist.tracks.size} songs",
                                onClick = { onOpenDrillDown(LibraryDrillDown.Artist(artist.name)) }
                            )
                        }
                    }
                }

                LibraryCategory.GENRES -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(genres, key = { it.name }) { genre ->
                            GroupListCard(
                                icon = Icons.Filled.Tag,
                                title = genre.name,
                                subtitle = "${genre.tracks.size} songs",
                                onClick = { onOpenDrillDown(LibraryDrillDown.Genre(genre.name)) }
                            )
                        }
                    }
                }

                LibraryCategory.FOLDERS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomContentPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(folders, key = { it.folderPath }) { folder ->
                            GroupListCard(
                                icon = Icons.Filled.Folder,
                                title = folder.folderName,
                                subtitle = "${folder.tracks.size} songs · ${folder.folderPath}",
                                onClick = {
                                    onOpenDrillDown(
                                        LibraryDrillDown.Folder(folder.folderPath, folder.folderName)
                                    )
                                },
                                trailingAction = {
                                    IconButton(
                                        onClick = { onExcludeFolder(folder.folderName, folder.folderPath) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("folder_exclude_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.FolderOff,
                                            contentDescription = stringResource(R.string.cd_exclude_folder),
                                            tint = WarmAmber
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupListCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, CharcoalBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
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
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BrightOrange.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = BrightOrange)
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailingAction != null) {
                trailingAction()
            }
        }
    }
}

@Composable
private fun DrillDownTracksScreen(
    title: String,
    subtitle: String,
    tracks: List<Track>,
    trackStatsMap: Map<String, TrackStats>,
    currentTrackUri: String?,
    isPlaying: Boolean,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onUpdateTrackCoverArt: (Track) -> Unit,
    onExcludeTrack: (Track) -> Unit,
    onExcludeFolder: (folderName: String, folderPath: String) -> Unit,
    onExcludeCurrentFolder: (() -> Unit)? = null,
    onDeleteTrack: (Track) -> Unit,
    bottomContentPadding: androidx.compose.ui.unit.Dp
) {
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
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onExcludeCurrentFolder != null) {
                IconButton(
                    onClick = onExcludeCurrentFolder,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("drilldown_exclude_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOff,
                        contentDescription = stringResource(R.string.cd_exclude_folder),
                        tint = WarmAmber
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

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
                Text("Play All")
            }
            OutlinedButton(
                onClick = {
                    if (tracks.isNotEmpty()) {
                        onPlayTracks(tracks, tracks.indices.random(), true)
                    }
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

        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(tracks, key = { _, t -> t.uriString }) { idx, track ->
                val stats = trackStatsMap[track.uriString]
                TrackRow(
                    track = track,
                    isCurrentTrack = track.uriString == currentTrackUri,
                    isPlaying = isPlaying && track.uriString == currentTrackUri,
                    isFavorite = stats?.isFavorite == true,
                    onClick = { onPlayTracks(tracks, idx, false) },
                    onToggleFavorite = { onToggleFavorite(track.uriString) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onUpdateCoverArt = { onUpdateTrackCoverArt(track) },
                    onExcludeTrack = { onExcludeTrack(track) },
                    onExcludeFolder = { onExcludeFolder(track.folderName, track.folderPath) },
                    onDeleteTrack = { onDeleteTrack(track) },
                    extraBadgeText = track.formatLabel
                )
            }
        }
    }
}

@Composable
private fun EmptyPermissionCard(
    onRequestPermission: () -> Unit,
    onAddFolder: () -> Unit,
    onAddFiles: () -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .border(1.dp, CharcoalBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(BrightOrange.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(34.dp)
                )
            }
            Text(
                text = "Discover Your Local Music",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = stringResource(R.string.empty_library_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrightOrange,
                    contentColor = ObsidianBlack
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("grant_audio_permission_button")
            ) {
                Text(stringResource(R.string.permission_grant))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onAddFolder,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pick Folder", color = TextPrimary)
                }
                OutlinedButton(
                    onClick = onAddFiles,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pick Files", color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onAddFolder: () -> Unit,
    onAddFiles: () -> Unit,
    onRescan: () -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp)
            .border(1.dp, CharcoalBorder, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Album,
                contentDescription = null,
                tint = BrightOrange,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = stringResource(R.string.empty_library_title),
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Copy MP3, FLAC, WAV, M4A, AAC, or OGG files to your Pixel Music folder, or pick a custom folder below.",
                style = MaterialTheme.typography.bodyMedium,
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
                    Text("Add Folder")
                }
                OutlinedButton(
                    onClick = onAddFiles,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Add Files", color = TextPrimary)
                }
            }
            if (hasPermission) {
                OutlinedButton(
                    onClick = onRescan,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Rescan Device Audio", color = TextPrimary)
                }
            } else {
                OutlinedButton(
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Allow Audio Access", color = TextPrimary)
                }
            }
        }
    }
}
