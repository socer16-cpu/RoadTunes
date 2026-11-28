package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.Track
import com.example.playback.PlaybackUiState
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.HeartActive
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PureDrivingBlack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.flow.StateFlow

@Composable
fun DrivingModeScreen(
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    allTracks: List<Track>,
    isFavorite: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShuffleAll: (List<Track>) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onExit)

    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val track = playbackState.currentTrack
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = if (track != null) {
        (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else 0f

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(PureDrivingBlack)
            .systemBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        val isLandscape = maxWidth > maxHeight

        if (isLandscape) {
            Column(modifier = Modifier.fillMaxSize()) {
                DrivingTopBar(
                    sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                    sleepEndOfTrack = playbackState.sleepTimerEndOfTrack,
                    onOpenSleepTimer = onOpenSleepTimer,
                    onExit = onExit
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        TrackArtwork(
                            track = track,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .size(164.dp)
                                .aspectRatio(1f)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = track?.title ?: "Ready to Drive",
                                style = MaterialTheme.typography.displayMedium,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track?.artist ?: "Tap Shuffle All or Play",
                                style = MaterialTheme.typography.headlineMedium,
                                color = BrightOrange,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (track != null) {
                                Text(
                                    text = "${formatDuration(positionMs)} / ${formatDuration(duration)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = BrightOrange,
                                    trackColor = CharcoalCard
                                )
                            }
                        }
                    }

                    DrivingTransportDeck(
                        hasTrack = track != null,
                        isPlaying = playbackState.isPlaying,
                        isFavorite = isFavorite,
                        shuffleEnabled = playbackState.shuffleEnabled,
                        hasLibraryTracks = allTracks.isNotEmpty(),
                        onTogglePlayPause = {
                            if (track == null && allTracks.isNotEmpty()) {
                                onShuffleAll(allTracks)
                            } else {
                                onTogglePlayPause()
                            }
                        },
                        onPrevious = onPrevious,
                        onNext = onNext,
                        onToggleShuffle = onToggleShuffle,
                        onToggleFavorite = onToggleFavorite,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                DrivingTopBar(
                    sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                    sleepEndOfTrack = playbackState.sleepTimerEndOfTrack,
                    onOpenSleepTimer = onOpenSleepTimer,
                    onExit = onExit
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    TrackArtwork(
                        track = track,
                        showFormatBadge = true,
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier.size(210.dp)
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = track?.title ?: "Ready to Drive",
                            style = MaterialTheme.typography.displayMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track?.artist ?: "Tap Play to Shuffle Your Library",
                            style = MaterialTheme.typography.headlineMedium,
                            color = BrightOrange,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (track != null) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = BrightOrange,
                                trackColor = CharcoalCard
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDuration(positionMs),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextSecondary
                                )
                                Text(
                                    text = formatDuration(duration),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                DrivingTransportDeck(
                    hasTrack = track != null,
                    isPlaying = playbackState.isPlaying,
                    isFavorite = isFavorite,
                    shuffleEnabled = playbackState.shuffleEnabled,
                    hasLibraryTracks = allTracks.isNotEmpty(),
                    onTogglePlayPause = {
                        if (track == null && allTracks.isNotEmpty()) {
                            onShuffleAll(allTracks)
                        } else {
                            onTogglePlayPause()
                        }
                    },
                    onPrevious = onPrevious,
                    onNext = onNext,
                    onToggleShuffle = onToggleShuffle,
                    onToggleFavorite = onToggleFavorite,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DrivingTopBar(
    sleepTimerRemainingMs: Long,
    sleepEndOfTrack: Boolean,
    onOpenSleepTimer: () -> Unit,
    onExit: () -> Unit
) {
    val sleepActive = sleepEndOfTrack || sleepTimerRemainingMs > 0L
    val sleepLabel = when {
        sleepEndOfTrack -> "Track End"
        sleepTimerRemainingMs > 0L -> formatDuration(sleepTimerRemainingMs)
        else -> "Sleep"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.DirectionsCar,
                contentDescription = null,
                tint = BrightOrange,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = "DRIVING MODE",
                style = MaterialTheme.typography.titleLarge,
                color = BrightOrange
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                color = if (sleepActive) BrightOrange.copy(alpha = 0.2f) else CharcoalElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        1.dp,
                        if (sleepActive) BrightOrange else CharcoalBorder,
                        RoundedCornerShape(16.dp)
                    )
                    .clickable(onClick = onOpenSleepTimer)
                    .testTag("driving_sleep_timer_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (sleepActive) Icons.Filled.Bedtime else Icons.Outlined.Bedtime,
                        contentDescription = stringResource(R.string.cd_sleep_timer),
                        tint = if (sleepActive) BrightOrange else TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = sleepLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (sleepActive) BrightOrange else TextPrimary
                    )
                }
            }

            Surface(
                color = CharcoalElevated,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, CharcoalBorder, RoundedCornerShape(16.dp))
                    .clickable(onClick = onExit)
                    .testTag("exit_driving_mode_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = TextPrimary)
                    Text(
                        text = "Exit",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun DrivingTransportDeck(
    hasTrack: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    shuffleEnabled: Boolean,
    hasLibraryTracks: Boolean,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Oversized Primary Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = hasTrack,
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(CharcoalElevated)
                    .border(2.dp, CharcoalBorder, CircleShape)
                    .testTag("driving_previous_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipPrevious,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = TextPrimary,
                    modifier = Modifier.size(48.dp)
                )
            }

            IconButton(
                onClick = onTogglePlayPause,
                enabled = hasTrack || hasLibraryTracks,
                modifier = Modifier
                    .size(108.dp)
                    .clip(CircleShape)
                    .background(BrightOrange)
                    .testTag("driving_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.cd_pause else R.string.cd_play
                    ),
                    tint = ObsidianBlack,
                    modifier = Modifier.size(60.dp)
                )
            }

            IconButton(
                onClick = onNext,
                enabled = hasTrack,
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(CharcoalElevated)
                    .border(2.dp, CharcoalBorder, CircleShape)
                    .testTag("driving_next_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = TextPrimary,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        // Large Secondary Driving Toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = if (shuffleEnabled) BrightOrange.copy(alpha = 0.2f) else CharcoalElevated,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        1.5.dp,
                        if (shuffleEnabled) BrightOrange else CharcoalBorder,
                        RoundedCornerShape(18.dp)
                    )
                    .clickable(onClick = onToggleShuffle)
                    .testTag("driving_shuffle_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shuffle,
                        contentDescription = stringResource(R.string.cd_shuffle),
                        tint = if (shuffleEnabled) BrightOrange else TextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (shuffleEnabled) "Shuffle On" else "Shuffle Off",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (shuffleEnabled) BrightOrange else TextPrimary
                    )
                }
            }

            Surface(
                color = if (isFavorite) HeartActive.copy(alpha = 0.2f) else CharcoalElevated,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        1.5.dp,
                        if (isFavorite) HeartActive else CharcoalBorder,
                        RoundedCornerShape(18.dp)
                    )
                    .clickable(enabled = hasTrack, onClick = onToggleFavorite)
                    .testTag("driving_favorite_button")
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = if (isFavorite) HeartActive else TextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (isFavorite) "Favorited" else "Favorite",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isFavorite) HeartActive else TextPrimary
                    )
                }
            }
        }
    }
}
