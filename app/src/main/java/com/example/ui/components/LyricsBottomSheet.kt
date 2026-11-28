package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.lyrics.LrcParser
import com.example.model.LyricLine
import com.example.model.LyricsUiState
import com.example.model.Track
import com.example.playback.PlaybackUiState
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
import com.example.ui.theme.WarmAmber
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsBottomSheet(
    track: Track,
    playbackState: PlaybackUiState,
    positionMsFlow: StateFlow<Long>,
    lyricsState: LyricsUiState,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRescanLocal: () -> Unit,
    onFetchOnline: () -> Unit,
    onImportLrc: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onClearLyrics: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    val positionMs by positionMsFlow.collectAsStateWithLifecycle()
    val trackLyrics = lyricsState.lyrics?.takeIf { it.trackUri == track.uriString }
    val activeLineIndex by remember(trackLyrics, positionMs, lyricsState.syncOffsetMs) {
        derivedStateOf {
            if (trackLyrics != null && trackLyrics.isSynced) {
                LrcParser.findActiveLineIndex(
                    lines = trackLyrics.lines,
                    positionMs = positionMs,
                    offsetMs = lyricsState.syncOffsetMs
                )
            } else {
                -1
            }
        }
    }

    var autoScrollEnabled by remember(track.uriString, trackLyrics) { mutableStateOf(true) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    // Pause auto-scroll when the user manually drags the lyric list
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isProgrammaticScroll) {
            autoScrollEnabled = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianBlack,
        contentColor = TextPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CharcoalBorder)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .testTag("lyrics_bottom_sheet")
        ) {
            // Header: Track info + source badge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TrackArtwork(
                    track = track,
                    showFormatBadge = false,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(50.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (trackLyrics != null) {
                    Surface(
                        color = if (trackLyrics.isSynced) {
                            BrightOrange.copy(alpha = 0.18f)
                        } else {
                            CharcoalElevated
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(
                            1.dp,
                            if (trackLyrics.isSynced) BrightOrange.copy(alpha = 0.55f) else CharcoalBorder,
                            RoundedCornerShape(10.dp)
                        )
                    ) {
                        Text(
                            text = trackLyrics.source.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (trackLyrics.isSynced) BrightOrange else TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    IconButton(
                        onClick = onClearLyrics,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("lyrics_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Clear cached lyrics",
                            tint = TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Action strip: Scan Local .lrc / Fetch Online / Import .lrc
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LyricsActionChip(
                    icon = Icons.Filled.FolderOpen,
                    label = "Scan .lrc",
                    highlighted = false,
                    onClick = onRescanLocal,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lyrics_scan_local_button")
                )
                LyricsActionChip(
                    icon = Icons.Filled.CloudDownload,
                    label = "Fetch Online",
                    highlighted = trackLyrics == null,
                    onClick = onFetchOnline,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lyrics_fetch_online_button")
                )
                LyricsActionChip(
                    icon = Icons.Filled.UploadFile,
                    label = "Import .lrc",
                    highlighted = false,
                    onClick = onImportLrc,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lyrics_import_lrc_button")
                )
            }

            // Timing sync calibration bar when synced lyrics are loaded
            if (trackLyrics != null && trackLyrics.isSynced) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = trackLyrics.sourceDetail?.let { "Tap a line to seek · $it" }
                            ?: "Tap any line to seek",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(CharcoalSurface)
                            .border(1.dp, CharcoalBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        IconButton(
                            onClick = { onAdjustOffset(-500L) },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("lyrics_offset_minus")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = "Delay lyrics by 0.5 seconds",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        val offsetSeconds = lyricsState.syncOffsetMs / 1000.0
                        val offsetLabel = if (lyricsState.syncOffsetMs == 0L) {
                            "0.0s"
                        } else {
                            String.format(Locale.US, "%+.1fs", offsetSeconds)
                        }
                        Text(
                            text = offsetLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (lyricsState.syncOffsetMs != 0L) BrightOrange else TextSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onResetOffset)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("lyrics_offset_reset")
                        )
                        IconButton(
                            onClick = { onAdjustOffset(500L) },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("lyrics_offset_plus")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Advance lyrics by 0.5 seconds",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            } else if (trackLyrics != null && !trackLyrics.isSynced) {
                Text(
                    text = "Plain lyrics (unsynced) · Import a local .lrc file for timed sync",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmAmber,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider(
                color = CharcoalBorder,
                thickness = 1.dp,
                modifier = Modifier.padding(top = 6.dp)
            )

            // Main lyrics content area
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val anchorOffsetPx = with(LocalDensity.current) {
                    (maxHeight * 0.34f).roundToPx()
                }

                // Auto-scroll smoothly when active line changes
                LaunchedEffect(activeLineIndex, autoScrollEnabled, trackLyrics) {
                    if (autoScrollEnabled && trackLyrics != null && trackLyrics.isSynced && activeLineIndex >= 0) {
                        isProgrammaticScroll = true
                        try {
                            listState.animateScrollToItem(
                                index = activeLineIndex,
                                scrollOffset = -anchorOffsetPx
                            )
                        } finally {
                            isProgrammaticScroll = false
                        }
                    }
                }

                when {
                    lyricsState.isLoading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = BrightOrange,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Scanning local .lrc files & metadata…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    trackLyrics != null -> {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                top = 28.dp,
                                bottom = 96.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("lyrics_list")
                        ) {
                            itemsIndexed(
                                items = trackLyrics.lines,
                                key = { index, line -> "${line.timestampMs}_$index" }
                            ) { index, line ->
                                LyricLineRow(
                                    line = line,
                                    isSynced = trackLyrics.isSynced,
                                    isActive = index == activeLineIndex,
                                    isPast = trackLyrics.isSynced && activeLineIndex >= 0 && index < activeLineIndex,
                                    onClick = {
                                        if (trackLyrics.isSynced && line.timestampMs >= 0L) {
                                            val seekTarget = (line.timestampMs - lyricsState.syncOffsetMs)
                                                .coerceAtLeast(0L)
                                            autoScrollEnabled = true
                                            onSeekTo(seekTarget)
                                        }
                                    }
                                )
                            }
                        }

                        // Subtle top & bottom fade edges
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(ObsidianBlack, Color.Transparent)
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, ObsidianBlack)
                                    )
                                )
                        )

                        // Floating "Resume Sync" button if user scrolled manually
                        if (trackLyrics.isSynced && !autoScrollEnabled && activeLineIndex >= 0) {
                            Surface(
                                color = BrightOrange,
                                shape = RoundedCornerShape(24.dp),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(16.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable {
                                        autoScrollEnabled = true
                                        coroutineScope.launch {
                                            isProgrammaticScroll = true
                                            try {
                                                listState.animateScrollToItem(
                                                    index = activeLineIndex,
                                                    scrollOffset = -anchorOffsetPx
                                                )
                                            } finally {
                                                isProgrammaticScroll = false
                                            }
                                        }
                                    }
                                    .testTag("lyrics_recenter_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MyLocation,
                                        contentDescription = "Resume lyric auto-scroll",
                                        tint = ObsidianBlack,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Sync",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ObsidianBlack,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        LyricsEmptyState(
                            track = track,
                            statusMessage = lyricsState.statusMessage,
                            isError = lyricsState.isError,
                            onRescanLocal = onRescanLocal,
                            onFetchOnline = onFetchOnline,
                            onImportLrc = onImportLrc
                        )
                    }
                }
            }

            // Compact bottom playback bar so user can play/pause/skip while viewing lyrics
            LyricsMiniTransportBar(
                playbackState = playbackState,
                positionMs = positionMs,
                onTogglePlayPause = onTogglePlayPause,
                onPrevious = onPrevious,
                onNext = onNext
            )
        }
    }
}

@Composable
private fun LyricLineRow(
    line: LyricLine,
    isSynced: Boolean,
    isActive: Boolean,
    isPast: Boolean,
    onClick: () -> Unit
) {
    val textColor by animateColorAsState(
        targetValue = when {
            !isSynced -> TextPrimary.copy(alpha = 0.90f)
            isActive -> BrightOrange
            isPast -> TextMuted
            else -> TextPrimary.copy(alpha = 0.84f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "lyric_line_color"
    )

    val containerColor by animateColorAsState(
        targetValue = if (isActive) BrightOrange.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(durationMillis = 220),
        label = "lyric_container_color"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor)
            .then(
                if (isActive) {
                    Modifier.border(
                        1.dp,
                        BrightOrange.copy(alpha = 0.35f),
                        RoundedCornerShape(14.dp)
                    )
                } else {
                    Modifier
                }
            )
            .then(
                if (isSynced && line.timestampMs >= 0L) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 14.dp, vertical = if (isActive) 12.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isSynced && line.timestampMs >= 0L) {
            Text(
                text = formatDuration(line.timestampMs),
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) BrightOrange else TextMuted.copy(alpha = 0.7f),
                modifier = Modifier.width(42.dp)
            )
        }

        Text(
            text = line.text,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = if (isActive) 21.sp else if (isSynced) 17.sp else 18.sp,
                lineHeight = if (isActive) 29.sp else 26.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
            ),
            color = textColor,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun LyricsEmptyState(
    track: Track,
    statusMessage: String?,
    isError: Boolean,
    onRescanLocal: () -> Unit,
    onFetchOnline: () -> Unit,
    onImportLrc: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(BrightOrange.copy(alpha = 0.14f))
                .border(1.dp, BrightOrange.copy(alpha = 0.35f), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lyrics,
                contentDescription = null,
                tint = BrightOrange,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "No Lyrics Loaded Yet",
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = statusMessage
                ?: "Place a matching .lrc file beside \"${track.title}\" in your music folder, import an .lrc file, or fetch synchronized lyrics online using track metadata.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) ErrorRed else TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(22.dp))

        Button(
            onClick = onFetchOnline,
            colors = ButtonDefaults.buttonColors(
                containerColor = BrightOrange,
                contentColor = ObsidianBlack
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CloudDownload,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Fetch Lyrics Online",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRescanLocal,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Scan .lrc", color = TextPrimary)
            }
            OutlinedButton(
                onClick = onImportLrc,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.UploadFile,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Import .lrc", color = BrightOrange)
            }
        }
    }
}

@Composable
private fun LyricsActionChip(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (highlighted) BrightOrange.copy(alpha = 0.16f) else CharcoalCard,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(
                1.dp,
                if (highlighted) BrightOrange.copy(alpha = 0.6f) else CharcoalBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) BrightOrange else TextSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) BrightOrange else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LyricsMiniTransportBar(
    playbackState: PlaybackUiState,
    positionMs: Long,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val progress = (positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CharcoalSurface)
    ) {
        LinearProgressIndicator(
            progress = { progress },
            color = BrightOrange,
            trackColor = CharcoalCard,
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.width(54.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipPrevious,
                        contentDescription = stringResource(R.string.cd_previous),
                        tint = TextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(BrightOrange)
                        .testTag("lyrics_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (playbackState.isPlaying) R.string.cd_pause else R.string.cd_play
                        ),
                        tint = ObsidianBlack,
                        modifier = Modifier.size(30.dp)
                    )
                }

                IconButton(
                    onClick = onNext,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.cd_next),
                        tint = TextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Text(
                text = formatDuration(duration),
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted,
                textAlign = TextAlign.End,
                modifier = Modifier.width(54.dp)
            )
        }
    }
}
