package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.id3.CoverArtCandidate
import com.example.model.Track
import com.example.ui.BatchCoverArtState
import com.example.ui.TrackCoverArtState
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackCoverArtBottomSheet(
    track: Track,
    state: TrackCoverArtState,
    isMp3: Boolean,
    onSearchCandidates: (title: String, artist: String, album: String) -> Unit,
    onAutoFetchAndEmbed: (title: String, artist: String, album: String) -> Unit,
    onEmbedCandidate: (CoverArtCandidate, title: String, artist: String, album: String) -> Unit,
    onPickImageFromPhotos: (title: String, artist: String, album: String) -> Unit,
    onDismiss: () -> Unit
) {
    var titleInput by remember(track.uriString) { mutableStateOf(track.title) }
    var artistInput by remember(track.uriString) { mutableStateOf(track.artist) }
    var albumInput by remember(track.uriString) { mutableStateOf(track.album) }

    LaunchedEffect(track.uriString) {
        if (isMp3 && state.candidates.isEmpty() && !state.isSearching) {
            onSearchCandidates(track.title, track.artist, track.album)
        }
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Image,
                    contentDescription = null,
                    tint = BrightOrange
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ID3 Tag Cover Art",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Automatically find & embed artwork into MP3 ID3v2.3 tags",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // Current track preview
            Surface(
                color = CharcoalCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CharcoalBorder, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TrackArtwork(
                        track = track,
                        showFormatBadge = true,
                        modifier = Modifier.size(68.dp),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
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
                            text = if (isMp3) "MP3 · ID3v2.3 APIC supported"
                            else "${track.formatLabel} · ID3 embedding is MP3-only",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isMp3) WarmAmber else ErrorRed
                        )
                    }
                }
            }

            if (!isMp3) {
                Surface(
                    color = ErrorRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = ErrorRed)
                        Text(
                            text = "This file is ${track.formatLabel}. ID3v2 cover art embedding is supported for MP3 audio files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            } else {
                // Editable tags used both for cover art lookup & saving in ID3
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    label = { Text("Song Title (TIT2)") },
                    singleLine = true,
                    colors = id3FieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("id3_title_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = artistInput,
                        onValueChange = { artistInput = it },
                        label = { Text("Artist (TPE1)") },
                        singleLine = true,
                        colors = id3FieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("id3_artist_input")
                    )
                    OutlinedTextField(
                        value = albumInput,
                        onValueChange = { albumInput = it },
                        label = { Text("Album (TALB)") },
                        singleLine = true,
                        colors = id3FieldColors(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("id3_album_input")
                    )
                }

                // Primary Auto-Find & Embed CTA
                Button(
                    onClick = { onAutoFetchAndEmbed(titleInput, artistInput, albumInput) },
                    enabled = !state.isEmbedding && !state.isSearching,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrightOrange,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("id3_auto_embed_button")
                ) {
                    if (state.isEmbedding) {
                        CircularProgressIndicator(
                            color = ObsidianBlack,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Embedding ID3 Cover Art…")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Auto-Find & Embed Cover Art")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSearchCandidates(titleInput, artistInput, albumInput) },
                        enabled = !state.isSearching && !state.isEmbedding,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("id3_search_art_button")
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = BrightOrange, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Search Covers", color = TextPrimary)
                    }
                    OutlinedButton(
                        onClick = { onPickImageFromPhotos(titleInput, artistInput, albumInput) },
                        enabled = !state.isEmbedding,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("id3_pick_photo_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = BrightOrange, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photo", color = TextPrimary)
                    }
                }

                // Status feedback banner
                state.statusMessage?.let { msg ->
                    val tint = if (state.isError) ErrorRed else SuccessGreen
                    Surface(
                        color = tint.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (state.isError) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // Cover Art Candidates carousel
                if (state.isSearching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = BrightOrange,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Searching matching album artwork…", color = TextSecondary)
                    }
                } else if (state.candidates.isNotEmpty()) {
                    Text(
                        text = "FOUND COVERS — TAP TO EMBED INTO MP3",
                        style = MaterialTheme.typography.labelSmall,
                        color = BrightOrange
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(state.candidates, key = { it.id }) { candidate ->
                            CoverArtCandidateCard(
                                candidate = candidate,
                                enabled = !state.isEmbedding,
                                onClick = {
                                    onEmbedCandidate(candidate, titleInput, artistInput, albumInput)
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
private fun CoverArtCandidateCard(
    candidate: CoverArtCandidate,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, CharcoalBorder, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CharcoalElevated)
            ) {
                val localBytes = candidate.localBytes
                if (localBytes != null) {
                    val bitmap = remember(candidate.id) {
                        BitmapFactory.decodeByteArray(localBytes, 0, localBytes.size)
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = candidate.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (candidate.imageUrl != null) {
                    AsyncImage(
                        model = candidate.imageUrl,
                        contentDescription = candidate.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = candidate.title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = candidate.artist,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = candidate.sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = WarmAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoCoverArtBatchSheet(
    state: BatchCoverArtState,
    onScanMissing: () -> Unit,
    onRunAutoTagMissing: () -> Unit,
    onDismiss: () -> Unit
) {
    LaunchedEffect(Unit) {
        if (!state.isScanningMissing && !state.isRunning && state.totalMp3Count == 0) {
            onScanMissing()
        }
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = BrightOrange)
                Column {
                    Text(
                        text = "Auto-Add ID3 Cover Art",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Automatically find & embed cover art into MP3 ID3v2.3 tags",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Surface(
                color = CharcoalCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CharcoalBorder, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.isScanningMissing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = BrightOrange,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("Checking MP3 library for missing ID3 artwork…", color = TextSecondary)
                        }
                    } else {
                        Text(
                            text = "${state.missingArtTracks.size} of ${state.totalMp3Count} MP3 tracks missing cover art",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "RoadTunes checks local album matches first, then searches public cover art catalogs and embeds a 600×600 JPEG APIC tag directly into each MP3 without touching audio frames.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            if (state.isRunning) {
                val progress = if (state.totalToProcess > 0) {
                    (state.processedCount.toFloat() / state.totalToProcess.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = BrightOrange,
                        trackColor = CharcoalElevated
                    )
                    Text(
                        text = "Tagging ${state.processedCount}/${state.totalToProcess}: ${state.currentTrackTitle}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            state.summaryMessage?.let { summary ->
                Surface(
                    color = BrightOrange.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRunAutoTagMissing,
                    enabled = !state.isRunning && !state.isScanningMissing && state.missingArtTracks.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrightOrange,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("batch_auto_embed_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Auto-Tag Missing (${state.missingArtTracks.size})")
                }

                OutlinedButton(
                    onClick = onScanMissing,
                    enabled = !state.isRunning && !state.isScanningMissing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text("Rescan", color = TextPrimary)
                }
            }
        }
    }
}

@Composable
private fun id3FieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = CharcoalElevated,
    unfocusedContainerColor = CharcoalElevated,
    focusedBorderColor = BrightOrange,
    unfocusedBorderColor = CharcoalBorder,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = BrightOrange,
    unfocusedLabelColor = TextMuted
)
