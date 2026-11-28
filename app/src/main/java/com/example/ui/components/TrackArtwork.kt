package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.Track
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.WarmAmber

@Composable
fun TrackArtwork(
    track: Track?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    showFormatBadge: Boolean = false,
    enableCrossfade: Boolean = false
) {
    val context = LocalContext.current
    val imageModel = remember(
        context,
        track?.uriString,
        track?.albumArtUriString,
        track?.artworkVersion,
        enableCrossfade
    ) {
        if (track != null) {
            ImageRequest.Builder(context)
                .data(track)
                .crossfade(enableCrossfade)
                .build()
        } else {
            R.drawable.img_default_album_art
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(CharcoalCard)
            .border(1.dp, CharcoalBorder.copy(alpha = 0.7f), shape)
    ) {
        AsyncImage(
            model = imageModel,
            placeholder = painterResource(R.drawable.img_default_album_art),
            error = painterResource(R.drawable.img_default_album_art),
            fallback = painterResource(R.drawable.img_default_album_art),
            contentDescription = track?.let { "${it.album} ${stringResource(R.string.cd_album_art)}" }
                ?: stringResource(R.string.cd_album_art),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (showFormatBadge && track != null && track.formatLabel.isNotBlank()) {
            Surface(
                color = ObsidianBlack.copy(alpha = 0.82f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .border(1.dp, WarmAmber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            ) {
                Text(
                    text = track.formatLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmAmber,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%d:%02d", minutes, seconds)
    }
}
