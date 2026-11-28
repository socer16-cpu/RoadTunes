package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.lyrics.LrcParser
import com.example.model.LyricsUiState
import com.example.model.RepeatOption
import com.example.model.Track
import com.example.playback.PlaybackUiState
import kotlinx.coroutines.flow.StateFlow
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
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
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    isFavorite: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onUpdateCoverArt: (Track) -> Unit,
    onExcludeTrack: (Track) -> Unit = {},
    onDeleteTrack: (Track) -> Unit = {},
    onOpenDrivingMode: () -> Unit,
    onBrowseLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = playbackState.currentTrack

    if (track == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(BrightOrange.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.LibraryMusic,
                        contentDescription = null,
                        tint = BrightOrange,
                        modifier = Modifier.size(42.dp)
                    )
                }
                Text(
                    text = "Nothing Playing Yet",
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Pick any local song, album, or playlist to start offline hi-fi playback.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Button(
                    onClick = onBrowseLibrary,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrightOrange,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Browse Library")
                }
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        BrightOrange.copy(alpha = 0.18f),
                        ObsidianBlack
                    ),
                    radius = 1100f
                )
            )
    ) {
        val isWideLandscape = maxWidth > maxHeight && maxWidth >= 600.dp

        if (isWideLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    TrackArtwork(
                        track = track,
                        showFormatBadge = true,
                        enableCrossfade = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .widthIn(max = 320.dp)
                            .aspectRatio(1f)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(0.55f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    NowPlayingControlsBlock(
                        track = track,
                        playbackState = playbackState,
                        positionMsFlow = positionMsFlow,
                        lyricsState = lyricsState,
                        isFavorite = isFavorite,
                        onTogglePlayPause = onTogglePlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onSeekTo = onSeekTo,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleFavorite = onToggleFavorite,
                        onOpenQueue = onOpenQueue,
                        onOpenSleepTimer = onOpenSleepTimer,
                        onOpenEqualizer = onOpenEqualizer,
                        onOpenLyrics = onOpenLyrics,
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onUpdateCoverArt = { onUpdateCoverArt(track) },
                        onExcludeTrack = { onExcludeTrack(track) },
                        onDeleteTrack = { onDeleteTrack(track) },
                        onOpenDrivingMode = onOpenDrivingMode
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar with Driving Mode & Sleep Timer badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "NOW PLAYING",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrightOrange
                        )
                        Text(
                            text = track.folderName,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { onExcludeTrack(track) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("now_playing_exclude_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VisibilityOff,
                                contentDescription = stringResource(R.string.cd_exclude_from_library),
                                tint = WarmAmber,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteTrack(track) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("now_playing_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_song),
                                tint = ErrorRed.copy(alpha = 0.85f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Surface(
                            color = BrightOrange.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, BrightOrange.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .clickable(onClick = onOpenDrivingMode)
                                .testTag("now_playing_driving_mode")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                                    text = "Driving Mode",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = BrightOrange
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                TrackArtwork(
                    track = track,
                    showFormatBadge = true,
                    enableCrossfade = true,
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 360.dp)
                        .aspectRatio(1f)
                )

                Spacer(Modifier.height(20.dp))

                NowPlayingControlsBlock(
                    track = track,
                    playbackState = playbackState,
                    positionMsFlow = positionMsFlow,
                    lyricsState = lyricsState,
                    isFavorite = isFavorite,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSeekTo = onSeekTo,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onToggleFavorite = onToggleFavorite,
                    onOpenQueue = onOpenQueue,
                    onOpenSleepTimer = onOpenSleepTimer,
                    onOpenEqualizer = onOpenEqualizer,
                    onOpenLyrics = onOpenLyrics,
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onUpdateCoverArt = { onUpdateCoverArt(track) },
                    onExcludeTrack = { onExcludeTrack(track) },
                    onDeleteTrack = { onDeleteTrack(track) },
                    onOpenDrivingMode = onOpenDrivingMode,
                    showDrivingModeChipInUtilityRow = false
                )
            }
        }
    }
}

@Composable
private fun NowPlayingControlsBlock(
    track: Track,
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    isFavorite: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onUpdateCoverArt: () -> Unit,
    onExcludeTrack: () -> Unit,
    onDeleteTrack: () -> Unit,
    onOpenDrivingMode: () -> Unit,
    showDrivingModeChipInUtilityRow: Boolean = true
) {
    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableFloatStateOf(0f) }

    val displayedPositionMs = if (isDragging) {
        dragPositionMs.toLong()
    } else {
        positionMs.coerceIn(0L, duration)
    }

    val sleepActive = playbackState.sleepTimerRemainingMs > 0L || playbackState.sleepTimerEndOfTrack
    val sleepLabel = when {
        playbackState.sleepTimerEndOfTrack -> "End Track"
        playbackState.sleepTimerRemainingMs > 0L -> formatDuration(playbackState.sleepTimerRemainingMs)
        else -> "Sleep"
    }

    val trackLyrics = lyricsState.lyrics?.takeIf { it.trackUri == track.uriString }
    val activeLyricText = remember(trackLyrics, displayedPositionMs, lyricsState.syncOffsetMs) {
        if (trackLyrics != null && trackLyrics.isSynced) {
            val idx = LrcParser.findActiveLineIndex(
                lines = trackLyrics.lines,
                positionMs = displayedPositionMs,
                offsetMs = lyricsState.syncOffsetMs
            )
            if (idx >= 0) trackLyrics.lines[idx].text else trackLyrics.lines.firstOrNull()?.text
        } else {
            null
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${track.artist} · ${track.album}",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenSleepTimer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("now_playing_sleep_timer_toggle")
                ) {
                    Icon(
                        imageVector = if (sleepActive) Icons.Filled.Bedtime else Icons.Outlined.Bedtime,
                        contentDescription = stringResource(R.string.cd_sleep_timer),
                        tint = if (sleepActive) BrightOrange else TextSecondary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                IconButton(
                    onClick = onUpdateCoverArt,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("now_playing_cover_art_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = stringResource(R.string.action_update_id3_art),
                        tint = BrightOrange,
                        modifier = Modifier.size(26.dp)
                    )
                }
                IconButton(
                    onClick = onAddToPlaylist,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = TextSecondary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("now_playing_favorite")
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = if (isFavorite) HeartActive else TextSecondary,
                        modifier = Modifier.size(28.dp)
                    )
                }
                if (showDrivingModeChipInUtilityRow) {
                    IconButton(
                        onClick = onExcludeTrack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_exclude_button_landscape")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VisibilityOff,
                            contentDescription = stringResource(R.string.cd_exclude_from_library),
                            tint = WarmAmber,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteTrack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("now_playing_delete_button_landscape")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_song),
                            tint = ErrorRed.copy(alpha = 0.85f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Live Synchronized Lyric Preview Pill (tappable to open full synced lyrics sheet)
        if (!activeLyricText.isNullOrBlank()) {
            Surface(
                color = BrightOrange.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, BrightOrange.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenLyrics)
                    .testTag("now_playing_lyric_preview")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lyrics,
                        contentDescription = stringResource(R.string.cd_lyrics),
                        tint = BrightOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = activeLyricText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // SeekBar
        Slider(
            value = displayedPositionMs.toFloat(),
            onValueChange = { value ->
                isDragging = true
                dragPositionMs = value
            },
            onValueChangeFinished = {
                onSeekTo(dragPositionMs.toLong())
                isDragging = false
            },
            valueRange = 0f..duration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = BrightOrange,
                activeTrackColor = BrightOrange,
                inactiveTrackColor = CharcoalCard
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("now_playing_seekbar")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(displayedPositionMs),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Text(
                text = formatDuration(duration),
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted
            )
        }

        Spacer(Modifier.height(14.dp))

        // Primary Transport Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("now_playing_shuffle")
            ) {
                Icon(
                    imageVector = Icons.Filled.Shuffle,
                    contentDescription = stringResource(R.string.cd_shuffle),
                    tint = if (playbackState.shuffleEnabled) BrightOrange else TextSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }

            IconButton(
                onClick = onPrevious,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CharcoalElevated)
                    .testTag("now_playing_previous")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = TextPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(BrightOrange)
                    .testTag("now_playing_play_pause")
            ) {
                Icon(
                    imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (playbackState.isPlaying) R.string.cd_pause else R.string.cd_play
                    ),
                    tint = ObsidianBlack,
                    modifier = Modifier.size(42.dp)
                )
            }

            IconButton(
                onClick = onNext,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CharcoalElevated)
                    .testTag("now_playing_next")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = TextPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }

            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("now_playing_repeat")
            ) {
                val repeatIcon = when (playbackState.repeatOption) {
                    RepeatOption.ONE -> Icons.Filled.RepeatOne
                    else -> Icons.Filled.Repeat
                }
                val repeatTint = if (playbackState.repeatOption == RepeatOption.OFF) {
                    TextSecondary
                } else {
                    BrightOrange
                }
                Icon(
                    imageVector = repeatIcon,
                    contentDescription = stringResource(R.string.cd_repeat),
                    tint = repeatTint,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Utility Strip (Lyrics, Queue, EQ, Sleep Timer, optional Driving Mode)
        val eqEnabled = playbackState.equalizerState.enabled
        val hasLyrics = trackLyrics != null
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UtilityActionChip(
                icon = Icons.Filled.Lyrics,
                label = stringResource(R.string.action_lyrics),
                highlighted = hasLyrics,
                onClick = onOpenLyrics,
                modifier = Modifier
                    .weight(1f)
                    .testTag("open_lyrics_button")
            )
            UtilityActionChip(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                label = "Queue (${playbackState.queue.size})",
                highlighted = false,
                onClick = onOpenQueue,
                modifier = Modifier
                    .weight(1.1f)
                    .testTag("open_queue_button")
            )
            UtilityActionChip(
                icon = Icons.Filled.Equalizer,
                label = if (eqEnabled) "EQ On" else "EQ",
                highlighted = eqEnabled,
                onClick = onOpenEqualizer,
                modifier = Modifier
                    .weight(0.85f)
                    .testTag("open_equalizer_button")
            )
            UtilityActionChip(
                icon = Icons.Filled.Bedtime,
                label = sleepLabel,
                highlighted = sleepActive,
                onClick = onOpenSleepTimer,
                modifier = Modifier
                    .weight(0.95f)
                    .testTag("open_sleep_timer_button")
            )
            if (showDrivingModeChipInUtilityRow) {
                UtilityActionChip(
                    icon = Icons.Filled.DirectionsCar,
                    label = "Drive",
                    highlighted = true,
                    onClick = onOpenDrivingMode,
                    modifier = Modifier.weight(0.85f)
                )
            }
        }
    }
}

@Composable
private fun UtilityActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (highlighted) BrightOrange.copy(alpha = 0.16f) else CharcoalCard,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .border(
                1.dp,
                if (highlighted) BrightOrange.copy(alpha = 0.6f) else CharcoalBorder,
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) BrightOrange else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) BrightOrange else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
