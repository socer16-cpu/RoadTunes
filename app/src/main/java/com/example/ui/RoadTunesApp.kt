package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.model.Track
import com.example.ui.components.AddToPlaylistBottomSheet
import com.example.ui.components.AutoCoverArtBatchSheet
import com.example.ui.components.DeleteTrackConfirmDialog
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.ExcludeFolderConfirmDialog
import com.example.ui.components.LyricsBottomSheet
import com.example.ui.components.MiniPlayer
import com.example.ui.components.QueueBottomSheet
import com.example.ui.components.SafSourcesBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.TrackCoverArtBottomSheet
import com.example.ui.screens.DrivingModeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.PlaylistsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.widget.RoadTunesWidgetProvider
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

@Serializable
data object PlaylistsRoute

@Serializable
data object NowPlayingRoute

@Serializable
data object SettingsRoute

@Composable
fun RoadTunesApp(
    viewModel: RoadTunesViewModel,
    incomingFileUri: Uri?,
    onConsumedIncomingUri: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val filteredTracks by viewModel.filteredTracks.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val trackStatsMap by viewModel.trackStatsMap.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val recentlyPlayedTracks by viewModel.recentlyPlayedTracks.collectAsStateWithLifecycle()
    val mostPlayedTracks by viewModel.mostPlayedTracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val safSources by viewModel.safSources.collectAsStateWithLifecycle()
    val exclusionSummary by viewModel.exclusionSummary.collectAsStateWithLifecycle()
    val discoverableFolders by viewModel.discoverableFolderCandidates.collectAsStateWithLifecycle()

    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val drillDown by viewModel.drillDown.collectAsStateWithLifecycle()
    val selectedPlaylistTarget by viewModel.selectedPlaylistTarget.collectAsStateWithLifecycle()
    val isDrivingMode by viewModel.isDrivingMode.collectAsStateWithLifecycle()
    val trackCoverArtState by viewModel.trackCoverArtState.collectAsStateWithLifecycle()
    val batchCoverArtState by viewModel.batchCoverArtState.collectAsStateWithLifecycle()
    val pendingWritePermissionRequest by viewModel.pendingWritePermissionRequest.collectAsStateWithLifecycle()
    val pendingDeletePermissionRequest by viewModel.pendingDeletePermissionRequest.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyricsState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showSafSourcesSheet by remember { mutableStateOf(false) }
    var showBatchCoverArtSheet by remember { mutableStateOf(false) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var coverArtTargetTrack by remember { mutableStateOf<Track?>(null) }
    var deleteTargetTrack by remember { mutableStateOf<Track?>(null) }
    var excludeFolderTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingPickInputs by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    // Permissions launchers
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully */ }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.onPermissionResult()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val notifGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!notifGranted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Ask audio permission once on first launch if not granted
    LaunchedEffect(Unit) {
        if (!hasAudioPermission) {
            audioPermissionLauncher.launch(audioPermission)
        }
    }

    // Handle incoming audio file VIEW intent
    LaunchedEffect(incomingFileUri) {
        if (incomingFileUri != null) {
            viewModel.addSafFiles(listOf(incomingFileUri))
            onConsumedIncomingUri()
        }
    }

    // Display action confirmations, undo prompts, and validation feedback
    LaunchedEffect(Unit) {
        viewModel.feedbackMessages.collect { feedback ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = feedback.message,
                actionLabel = feedback.actionLabel,
                duration = if (feedback.undoAction != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && feedback.undoAction != null) {
                viewModel.performUndo(feedback.undoAction)
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.addSafFolder(uri)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSafFiles(uris)
        }
    }

    val launchFilePicker: () -> Unit = {
        filePickerLauncher.launch(arrayOf("audio/*", "application/ogg"))
    }
    val launchFolderPicker: () -> Unit = {
        folderPickerLauncher.launch(null)
    }

    val lrcPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val playing = playbackState.currentTrack
        if (uri != null && playing != null) {
            viewModel.importLrcFileForTrack(playing, uri)
        }
    }
    val launchLrcPicker: () -> Unit = {
        lrcPickerLauncher.launch(arrayOf("*/*"))
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onWritePermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingWritePermissionRequest) {
        val sender = pendingWritePermissionRequest
        if (sender != null) {
            runCatching {
                writePermissionLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }.onFailure {
                viewModel.onWritePermissionResult(false)
            }
        }
    }

    val deletePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDeletePermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingDeletePermissionRequest) {
        val sender = pendingDeletePermissionRequest
        if (sender != null) {
            runCatching {
                deletePermissionLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }.onFailure {
                viewModel.onDeletePermissionResult(false)
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { imageUri ->
        val target = coverArtTargetTrack
        val inputs = pendingPickInputs
        pendingPickInputs = null
        if (imageUri != null && target != null) {
            viewModel.embedPickedImageToTrack(
                track = target,
                imageUri = imageUri,
                title = inputs?.first ?: target.title,
                artist = inputs?.second ?: target.artist,
                album = inputs?.third ?: target.album
            )
        }
    }

    val openTrackCoverArt: (Track) -> Unit = { track ->
        viewModel.resetTrackCoverArtState()
        coverArtTargetTrack = track
    }

    val openBatchCoverArt: () -> Unit = {
        showBatchCoverArtSheet = true
        viewModel.scanMissingMp3CoverArt()
    }

    val handlePinWidget: () -> Unit = {
        val requested = RoadTunesWidgetProvider.requestPinWidget(context)
        coroutineScope.launch {
            snackbarHostState.showSnackbar(
                if (requested) {
                    "Confirm on your home screen to place the RoadTunes widget."
                } else {
                    "Long-press your home screen → Widgets → RoadTunes Player to add the widget."
                }
            )
        }
    }

    val navigateToTab: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    if (showQueueSheet) {
        QueueBottomSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentIndex,
            onDismiss = { showQueueSheet = false },
            onJumpToIndex = { viewModel.playbackController.jumpToQueueIndex(it) },
            onMoveItem = { from, to -> viewModel.playbackController.moveQueueItem(from, to) },
            onRemoveItem = { viewModel.playbackController.removeFromQueue(it) },
            onClearQueue = { viewModel.playbackController.clearQueue() }
        )
    }

    if (showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingMs = playbackState.sleepTimerRemainingMs,
            isEndOfTrack = playbackState.sleepTimerEndOfTrack,
            onSelectMinutes = { viewModel.playbackController.setSleepTimerMinutes(it) },
            onExtendMinutes = { viewModel.playbackController.extendSleepTimerMinutes(it) },
            onSelectEndOfTrack = { viewModel.playbackController.setSleepTimerEndOfTrack() },
            onCancelTimer = { viewModel.playbackController.cancelSleepTimer() },
            onDismiss = { showSleepTimerSheet = false }
        )
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            state = playbackState.equalizerState,
            onUpdateState = { viewModel.playbackController.updateEqualizer(it) },
            onDismiss = { showEqualizerSheet = false }
        )
    }

    if (showLyricsSheet) {
        playbackState.currentTrack?.let { playingTrack ->
            LyricsBottomSheet(
                track = playingTrack,
                playbackState = playbackState,
                positionMsFlow = viewModel.playbackPositionMs,
                lyricsState = lyricsState,
                onSeekTo = { viewModel.playbackController.seekTo(it) },
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onPrevious = { viewModel.playbackController.previous() },
                onNext = { viewModel.playbackController.next() },
                onRescanLocal = { viewModel.rescanLocalLyrics(playingTrack) },
                onFetchOnline = { viewModel.fetchOnlineLyrics(playingTrack) },
                onImportLrc = launchLrcPicker,
                onAdjustOffset = { viewModel.adjustLyricsOffset(it) },
                onResetOffset = { viewModel.resetLyricsOffset() },
                onClearLyrics = { viewModel.clearLyricsForTrack(playingTrack) },
                onDismiss = { showLyricsSheet = false }
            )
        } ?: run {
            showLyricsSheet = false
        }
    }

    if (showSafSourcesSheet) {
        SafSourcesBottomSheet(
            sources = safSources,
            onAddFolder = {
                showSafSourcesSheet = false
                launchFolderPicker()
            },
            onAddFiles = {
                showSafSourcesSheet = false
                launchFilePicker()
            },
            onRemoveSource = { viewModel.removeSafSource(it) },
            onDismiss = { showSafSourcesSheet = false }
        )
    }

    addToPlaylistTrack?.let { targetTrack ->
        AddToPlaylistBottomSheet(
            playlists = playlists,
            targetTrack = targetTrack,
            onSelectPlaylist = { playlistId ->
                viewModel.addTracksToPlaylist(playlistId, listOf(targetTrack.uriString))
            },
            onCreateNewPlaylist = { name ->
                viewModel.createPlaylist(
                    name = name,
                    initialTrackUris = listOf(targetTrack.uriString)
                )
            },
            onDismiss = { addToPlaylistTrack = null }
        )
    }

    coverArtTargetTrack?.let { initialTarget ->
        val latestTrack = allTracks.firstOrNull { it.uriString == initialTarget.uriString } ?: initialTarget
        TrackCoverArtBottomSheet(
            track = latestTrack,
            state = trackCoverArtState,
            isMp3 = viewModel.isMp3Track(latestTrack),
            onSearchCandidates = { title, artist, album ->
                viewModel.searchCoverArtCandidates(latestTrack, title, artist, album)
            },
            onAutoFetchAndEmbed = { title, artist, album ->
                viewModel.autoFetchAndEmbedCoverArt(latestTrack, title, artist, album)
            },
            onEmbedCandidate = { candidate, title, artist, album ->
                viewModel.embedCandidateToTrack(latestTrack, candidate, title, artist, album)
            },
            onPickImageFromPhotos = { title, artist, album ->
                pendingPickInputs = Triple(title, artist, album)
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = {
                coverArtTargetTrack = null
                viewModel.resetTrackCoverArtState()
            }
        )
    }

    if (showBatchCoverArtSheet) {
        AutoCoverArtBatchSheet(
            state = batchCoverArtState,
            onScanMissing = { viewModel.scanMissingMp3CoverArt() },
            onRunAutoTagMissing = { viewModel.startBatchAutoTagMissing() },
            onDismiss = { showBatchCoverArtSheet = false }
        )
    }

    deleteTargetTrack?.let { target ->
        DeleteTrackConfirmDialog(
            track = target,
            onConfirm = {
                deleteTargetTrack = null
                viewModel.deleteTrack(target)
            },
            onDismiss = { deleteTargetTrack = null }
        )
    }

    excludeFolderTarget?.let { (folderName, folderPath) ->
        val affectedCount = remember(folderPath, allTracks) {
            viewModel.countAffectedTracksInFolder(folderPath)
        }
        ExcludeFolderConfirmDialog(
            folderName = folderName,
            folderPath = folderPath,
            affectedFileCount = affectedCount,
            onConfirm = {
                excludeFolderTarget = null
                viewModel.excludeFolder(folderPath = folderPath, folderName = folderName)
            },
            onDismiss = { excludeFolderTarget = null }
        )
    }

    val currentTrack = playbackState.currentTrack
    val isCurrentFavorite = currentTrack != null &&
        trackStatsMap[currentTrack.uriString]?.isFavorite == true

    if (isDrivingMode) {
        DrivingModeScreen(
            playbackState = playbackState,
            positionMsFlow = viewModel.playbackPositionMs,
            allTracks = allTracks,
            isFavorite = isCurrentFavorite,
            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
            onNext = { viewModel.playbackController.next() },
            onPrevious = { viewModel.playbackController.previous() },
            onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
            onToggleFavorite = {
                currentTrack?.let { viewModel.toggleFavorite(it.uriString) }
            },
            onShuffleAll = { tracks -> viewModel.playbackController.shuffleAll(tracks) },
            onOpenSleepTimer = { showSleepTimerSheet = true },
            onExit = { viewModel.setDrivingMode(false) }
        )
        return
    }

    val isNowPlayingRoute = currentDestination?.hasRoute<NowPlayingRoute>() == true
    val showMiniPlayer = currentTrack != null && !isNowPlayingRoute

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                NavigationRail(
                    containerColor = CharcoalSurface,
                    contentColor = TextPrimary,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    NavigationRailItem(
                        selected = currentDestination?.hasRoute<LibraryRoute>() == true,
                        onClick = { navigateToTab(LibraryRoute) },
                        icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_library)) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = ObsidianBlack,
                            selectedTextColor = BrightOrange,
                            indicatorColor = BrightOrange,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("nav_library")
                    )
                    NavigationRailItem(
                        selected = currentDestination?.hasRoute<PlaylistsRoute>() == true,
                        onClick = { navigateToTab(PlaylistsRoute) },
                        icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_playlists)) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = ObsidianBlack,
                            selectedTextColor = BrightOrange,
                            indicatorColor = BrightOrange,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("nav_playlists")
                    )
                    NavigationRailItem(
                        selected = isNowPlayingRoute,
                        onClick = { navigateToTab(NowPlayingRoute) },
                        icon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_now_playing)) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = ObsidianBlack,
                            selectedTextColor = BrightOrange,
                            indicatorColor = BrightOrange,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("nav_now_playing")
                    )
                    NavigationRailItem(
                        selected = currentDestination?.hasRoute<SettingsRoute>() == true,
                        onClick = { navigateToTab(SettingsRoute) },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text(stringResource(R.string.tab_settings)) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = ObsidianBlack,
                            selectedTextColor = BrightOrange,
                            indicatorColor = BrightOrange,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        ),
                        modifier = Modifier.testTag("nav_settings")
                    )
                    NavigationRailItem(
                        selected = false,
                        onClick = { viewModel.setDrivingMode(true) },
                        icon = { Icon(Icons.Filled.DirectionsCar, contentDescription = null) },
                        label = { Text("Drive") },
                        colors = NavigationRailItemDefaults.colors(
                            unselectedIconColor = BrightOrange,
                            unselectedTextColor = BrightOrange
                        ),
                        modifier = Modifier.testTag("nav_drive_rail")
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .navigationBarsPadding()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        RoadTunesNavHost(
                            navController = navController,
                            viewModel = viewModel,
                            playbackState = playbackState,
                            lyricsState = lyricsState,
                            allTracks = allTracks,
                            filteredTracks = filteredTracks,
                            albums = albums,
                            artists = artists,
                            genres = genres,
                            folders = folders,
                            trackStatsMap = trackStatsMap,
                            favoriteTracks = favoriteTracks,
                            recentlyPlayedTracks = recentlyPlayedTracks,
                            mostPlayedTracks = mostPlayedTracks,
                            playlists = playlists,
                            safSourceCount = safSources.size,
                            exclusionSummary = exclusionSummary,
                            discoverableFolders = discoverableFolders,
                            isScanning = isScanning,
                            hasAudioPermission = hasAudioPermission,
                            searchQuery = searchQuery,
                            selectedCategory = selectedCategory,
                            drillDown = drillDown,
                            selectedPlaylistTarget = selectedPlaylistTarget,
                            isCurrentFavorite = isCurrentFavorite,
                            bottomContentPadding = if (showMiniPlayer) 96.dp else 20.dp,
                            onRequestPermission = { audioPermissionLauncher.launch(audioPermission) },
                            onAddFolder = launchFolderPicker,
                            onAddFiles = launchFilePicker,
                            onManageSources = { showSafSourcesSheet = true },
                            onOpenQueue = { showQueueSheet = true },
                            onOpenSleepTimer = { showSleepTimerSheet = true },
                            onOpenEqualizer = { showEqualizerSheet = true },
                            onOpenLyrics = { showLyricsSheet = true },
                            onAddToPlaylist = { addToPlaylistTrack = it },
                            onOpenBatchCoverArt = openBatchCoverArt,
                            onPinWidget = handlePinWidget,
                            onUpdateTrackCoverArt = openTrackCoverArt,
                            onExcludeTrack = { viewModel.excludeTrack(it) },
                            onRequestExcludeFolder = { name, path -> excludeFolderTarget = name to path },
                            onDeleteTrack = { deleteTargetTrack = it },
                            onNavigateToLibrary = { navigateToTab(LibraryRoute) }
                        )
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = CharcoalCard,
                                contentColor = TextPrimary,
                                actionColor = BrightOrange
                            )
                        }
                    }
                    if (showMiniPlayer && currentTrack != null) {
                        MiniPlayer(
                            track = currentTrack,
                            isPlaying = playbackState.isPlaying,
                            isFavorite = isCurrentFavorite,
                            positionMsFlow = viewModel.playbackPositionMs,
                            durationMs = playbackState.durationMs,
                            onOpenNowPlaying = { navigateToTab(NowPlayingRoute) },
                            onToggleFavorite = { viewModel.toggleFavorite(currentTrack.uriString) },
                            onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                            onNext = { viewModel.playbackController.next() },
                            sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                            sleepTimerEndOfTrack = playbackState.sleepTimerEndOfTrack,
                            onOpenSleepTimer = { showSleepTimerSheet = true }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = ObsidianBlack,
                contentWindowInsets = WindowInsets.statusBars,
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = CharcoalCard,
                            contentColor = TextPrimary,
                            actionColor = BrightOrange
                        )
                    }
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ObsidianBlack)
                    ) {
                        if (showMiniPlayer && currentTrack != null) {
                            MiniPlayer(
                                track = currentTrack,
                                isPlaying = playbackState.isPlaying,
                                isFavorite = isCurrentFavorite,
                                positionMsFlow = viewModel.playbackPositionMs,
                                durationMs = playbackState.durationMs,
                                onOpenNowPlaying = { navigateToTab(NowPlayingRoute) },
                                onToggleFavorite = { viewModel.toggleFavorite(currentTrack.uriString) },
                                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                onNext = { viewModel.playbackController.next() },
                                sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                                sleepTimerEndOfTrack = playbackState.sleepTimerEndOfTrack,
                                onOpenSleepTimer = { showSleepTimerSheet = true }
                            )
                        }

                        NavigationBar(
                            containerColor = CharcoalSurface,
                            contentColor = TextPrimary
                        ) {
                            NavigationBarItem(
                                selected = currentDestination?.hasRoute<LibraryRoute>() == true,
                                onClick = { navigateToTab(LibraryRoute) },
                                icon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_library)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBlack,
                                    selectedTextColor = BrightOrange,
                                    indicatorColor = BrightOrange,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_library")
                            )
                            NavigationBarItem(
                                selected = currentDestination?.hasRoute<PlaylistsRoute>() == true,
                                onClick = { navigateToTab(PlaylistsRoute) },
                                icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_playlists)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBlack,
                                    selectedTextColor = BrightOrange,
                                    indicatorColor = BrightOrange,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_playlists")
                            )
                            NavigationBarItem(
                                selected = isNowPlayingRoute,
                                onClick = { navigateToTab(NowPlayingRoute) },
                                icon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_now_playing)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBlack,
                                    selectedTextColor = BrightOrange,
                                    indicatorColor = BrightOrange,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_now_playing")
                            )
                            NavigationBarItem(
                                selected = currentDestination?.hasRoute<SettingsRoute>() == true,
                                onClick = { navigateToTab(SettingsRoute) },
                                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_settings)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ObsidianBlack,
                                    selectedTextColor = BrightOrange,
                                    indicatorColor = BrightOrange,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_settings")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                RoadTunesNavHost(
                    navController = navController,
                    viewModel = viewModel,
                    playbackState = playbackState,
                    lyricsState = lyricsState,
                    allTracks = allTracks,
                    filteredTracks = filteredTracks,
                    albums = albums,
                    artists = artists,
                    genres = genres,
                    folders = folders,
                    trackStatsMap = trackStatsMap,
                    favoriteTracks = favoriteTracks,
                    recentlyPlayedTracks = recentlyPlayedTracks,
                    mostPlayedTracks = mostPlayedTracks,
                    playlists = playlists,
                    safSourceCount = safSources.size,
                    exclusionSummary = exclusionSummary,
                    discoverableFolders = discoverableFolders,
                    isScanning = isScanning,
                    hasAudioPermission = hasAudioPermission,
                    searchQuery = searchQuery,
                    selectedCategory = selectedCategory,
                    drillDown = drillDown,
                    selectedPlaylistTarget = selectedPlaylistTarget,
                    isCurrentFavorite = isCurrentFavorite,
                    bottomContentPadding = innerPadding.calculateBottomPadding() + 16.dp,
                    onRequestPermission = { audioPermissionLauncher.launch(audioPermission) },
                    onAddFolder = launchFolderPicker,
                    onAddFiles = launchFilePicker,
                    onManageSources = { showSafSourcesSheet = true },
                    onOpenQueue = { showQueueSheet = true },
                    onOpenSleepTimer = { showSleepTimerSheet = true },
                    onOpenEqualizer = { showEqualizerSheet = true },
                    onOpenLyrics = { showLyricsSheet = true },
                    onAddToPlaylist = { addToPlaylistTrack = it },
                    onOpenBatchCoverArt = openBatchCoverArt,
                    onPinWidget = handlePinWidget,
                    onUpdateTrackCoverArt = openTrackCoverArt,
                    onExcludeTrack = { viewModel.excludeTrack(it) },
                    onRequestExcludeFolder = { name, path -> excludeFolderTarget = name to path },
                    onDeleteTrack = { deleteTargetTrack = it },
                    onNavigateToLibrary = { navigateToTab(LibraryRoute) },
                    modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
                )
            }
        }
    }
}

@Composable
private fun RoadTunesNavHost(
    navController: androidx.navigation.NavHostController,
    viewModel: RoadTunesViewModel,
    playbackState: com.example.playback.PlaybackUiState,
    lyricsState: com.example.model.LyricsUiState,
    allTracks: List<Track>,
    filteredTracks: List<Track>,
    albums: List<com.example.model.AlbumGroup>,
    artists: List<com.example.model.ArtistGroup>,
    genres: List<com.example.model.GenreGroup>,
    folders: List<com.example.model.FolderGroup>,
    trackStatsMap: Map<String, com.example.model.TrackStats>,
    favoriteTracks: List<Track>,
    recentlyPlayedTracks: List<Track>,
    mostPlayedTracks: List<Track>,
    playlists: List<com.example.model.PlaylistUiModel>,
    safSourceCount: Int,
    exclusionSummary: com.example.model.ExclusionSummary,
    discoverableFolders: List<com.example.model.FolderExclusionCandidate>,
    isScanning: Boolean,
    hasAudioPermission: Boolean,
    searchQuery: String,
    selectedCategory: com.example.model.LibraryCategory,
    drillDown: LibraryDrillDown?,
    selectedPlaylistTarget: PlaylistDetailTarget?,
    isCurrentFavorite: Boolean,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onRequestPermission: () -> Unit,
    onAddFolder: () -> Unit,
    onAddFiles: () -> Unit,
    onManageSources: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onOpenBatchCoverArt: () -> Unit,
    onPinWidget: () -> Unit,
    onUpdateTrackCoverArt: (Track) -> Unit,
    onExcludeTrack: (Track) -> Unit,
    onRequestExcludeFolder: (folderName: String, folderPath: String) -> Unit,
    onDeleteTrack: (Track) -> Unit,
    onNavigateToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = LibraryRoute,
        modifier = modifier.fillMaxSize()
    ) {
        composable<LibraryRoute> {
            LibraryScreen(
                allTracks = allTracks,
                filteredTracks = filteredTracks,
                albums = albums,
                artists = artists,
                genres = genres,
                folders = folders,
                trackStatsMap = trackStatsMap,
                currentTrackUri = playbackState.currentTrack?.uriString,
                isPlaying = playbackState.isPlaying,
                hasAudioPermission = hasAudioPermission,
                isScanning = isScanning,
                searchQuery = searchQuery,
                selectedCategory = selectedCategory,
                drillDown = drillDown,
                safSourceCount = safSourceCount,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onSelectCategory = viewModel::onCategorySelected,
                onOpenDrillDown = viewModel::openDrillDown,
                onCloseDrillDown = viewModel::closeDrillDown,
                onPlayTracks = { tracks, index, shuffle ->
                    viewModel.playbackController.playTracks(tracks, index, shuffle)
                },
                onShuffleAll = { tracks ->
                    viewModel.playbackController.shuffleAll(tracks)
                },
                onToggleFavorite = viewModel::toggleFavorite,
                onPlayNext = { viewModel.playbackController.playNext(it) },
                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                onAddToPlaylist = onAddToPlaylist,
                onRequestPermission = onRequestPermission,
                onAddFolder = onAddFolder,
                onAddFiles = onAddFiles,
                onManageSources = onManageSources,
                onRescan = viewModel::refreshLibrary,
                onOpenDrivingMode = { viewModel.setDrivingMode(true) },
                onOpenEqualizer = onOpenEqualizer,
                isEqualizerEnabled = playbackState.equalizerState.enabled,
                onOpenBatchCoverArt = onOpenBatchCoverArt,
                onPinWidget = onPinWidget,
                onUpdateTrackCoverArt = onUpdateTrackCoverArt,
                onExcludeTrack = onExcludeTrack,
                onExcludeFolder = onRequestExcludeFolder,
                onDeleteTrack = onDeleteTrack,
                bottomContentPadding = bottomContentPadding
            )
        }

        composable<PlaylistsRoute> {
            PlaylistsScreen(
                allTracks = allTracks,
                favoriteTracks = favoriteTracks,
                recentlyPlayedTracks = recentlyPlayedTracks,
                mostPlayedTracks = mostPlayedTracks,
                playlists = playlists,
                trackStatsMap = trackStatsMap,
                currentTrackUri = playbackState.currentTrack?.uriString,
                isPlaying = playbackState.isPlaying,
                selectedTarget = selectedPlaylistTarget,
                onOpenTarget = viewModel::openPlaylistDetail,
                onCloseTarget = viewModel::closePlaylistDetail,
                onCreatePlaylist = { name, description ->
                    viewModel.createPlaylist(
                        name = name,
                        description = description,
                        openAfterCreate = true
                    )
                },
                onRenamePlaylist = { playlistId, newName, description ->
                    viewModel.renamePlaylist(playlistId, newName, description)
                },
                onDeletePlaylist = viewModel::deletePlaylist,
                onAddTracksToPlaylist = viewModel::addTracksToPlaylist,
                onRemoveTrackFromPlaylist = viewModel::removeTrackFromPlaylist,
                onMovePlaylistTrack = viewModel::movePlaylistTrack,
                onPlayTracks = { tracks, index, shuffle ->
                    viewModel.playbackController.playTracks(tracks, index, shuffle)
                },
                onToggleFavorite = viewModel::toggleFavorite,
                onPlayNext = { viewModel.playbackController.playNext(it) },
                onAddToQueue = { viewModel.playbackController.addToQueue(it) },
                onAddTrackToPlaylist = onAddToPlaylist,
                onUpdateTrackCoverArt = onUpdateTrackCoverArt,
                onExcludeTrack = onExcludeTrack,
                onExcludeFolder = onRequestExcludeFolder,
                onDeleteTrack = onDeleteTrack,
                bottomContentPadding = bottomContentPadding
            )
        }

        composable<NowPlayingRoute> {
            NowPlayingScreen(
                playbackState = playbackState,
                positionMsFlow = viewModel.playbackPositionMs,
                lyricsState = lyricsState,
                isFavorite = isCurrentFavorite,
                onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                onNext = { viewModel.playbackController.next() },
                onPrevious = { viewModel.playbackController.previous() },
                onSeekTo = { viewModel.playbackController.seekTo(it) },
                onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                onCycleRepeat = { viewModel.playbackController.cycleRepeat() },
                onToggleFavorite = {
                    playbackState.currentTrack?.let { viewModel.toggleFavorite(it.uriString) }
                },
                onOpenQueue = onOpenQueue,
                onOpenSleepTimer = onOpenSleepTimer,
                onOpenEqualizer = onOpenEqualizer,
                onOpenLyrics = onOpenLyrics,
                onAddToPlaylist = onAddToPlaylist,
                onUpdateCoverArt = onUpdateTrackCoverArt,
                onExcludeTrack = onExcludeTrack,
                onDeleteTrack = onDeleteTrack,
                onOpenDrivingMode = { viewModel.setDrivingMode(true) },
                onBrowseLibrary = onNavigateToLibrary,
                modifier = Modifier.padding(bottom = bottomContentPadding)
            )
        }

        composable<SettingsRoute> {
            SettingsScreen(
                exclusionSummary = exclusionSummary,
                discoverableFolders = discoverableFolders,
                isScanning = isScanning,
                safSourceCount = safSourceCount,
                isEqualizerEnabled = playbackState.equalizerState.enabled,
                onUpdateExclusionSettings = viewModel::updateExclusionSettings,
                onRequestExcludeFolder = onRequestExcludeFolder,
                onRestoreExcludedTrack = viewModel::restoreExcludedTrack,
                onRestoreExcludedFolder = viewModel::restoreExcludedFolder,
                onRestoreAllExclusions = viewModel::restoreAllExclusions,
                onRescanLibrary = viewModel::refreshLibrary,
                onOpenEqualizer = onOpenEqualizer,
                onOpenSleepTimer = onOpenSleepTimer,
                onManageSources = onManageSources,
                onOpenBatchCoverArt = onOpenBatchCoverArt,
                onPinWidget = onPinWidget,
                bottomContentPadding = bottomContentPadding
            )
        }
    }
}
