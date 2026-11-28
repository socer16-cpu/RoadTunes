package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import com.example.model.EqualizerBandSpec
import com.example.model.EqualizerPreset
import com.example.model.EqualizerState
import com.example.playback.EqualizerAudioProcessor
import com.example.ui.theme.BrightOrange
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalCard
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmAmber
import kotlin.math.ln
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerBottomSheet(
    state: EqualizerState,
    onUpdateState: (EqualizerState) -> Unit,
    onDismiss: () -> Unit
) {
    val safeState = remember(state) { state.normalized() }
    val presets = remember {
        listOf(
            EqualizerPreset.ROAD_CABIN,
            EqualizerPreset.BASS_BOOST,
            EqualizerPreset.ROCK,
            EqualizerPreset.POP,
            EqualizerPreset.JAZZ,
            EqualizerPreset.CLASSICAL,
            EqualizerPreset.VOCAL_SPEECH,
            EqualizerPreset.FLAT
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header with Master Enable Switch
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
                        imageVector = Icons.Filled.Equalizer,
                        contentDescription = null,
                        tint = BrightOrange
                    )
                    Column {
                        Text(
                            text = "Audio Equalizer",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        val profileNote = if (safeState.enabled && safeState.activePreset.isSpeechProfile) {
                            "Speech AudioAttributes · 5-band DSP"
                        } else if (safeState.enabled) {
                            "Active · ${safeState.activePreset.label}"
                        } else {
                            "Off · Bit-exact pass-through"
                        }
                        Text(
                            text = profileNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (safeState.enabled) WarmAmber else TextSecondary
                        )
                    }
                }
                Switch(
                    checked = safeState.enabled,
                    onCheckedChange = { enabled ->
                        onUpdateState(safeState.copy(enabled = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ObsidianBlack,
                        checkedTrackColor = BrightOrange,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = CharcoalElevated,
                        uncheckedBorderColor = CharcoalBorder
                    ),
                    modifier = Modifier.testTag("equalizer_switch")
                )
            }

            // Live Frequency Response Curve Card
            Surface(
                color = CharcoalCard,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .border(
                        1.dp,
                        if (safeState.enabled) BrightOrange.copy(alpha = 0.45f) else CharcoalBorder,
                        RoundedCornerShape(16.dp)
                    )
            ) {
                EqualizerResponseCurve(
                    bandGainsDb = safeState.bandGainsDb,
                    preampDb = safeState.preampDb,
                    enabled = safeState.enabled,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            // Preset Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val selected = safeState.presetId == preset.id
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateState(
                                safeState.copy(
                                    enabled = true,
                                    presetId = preset.id,
                                    bandGainsDb = preset.bandGainsDb,
                                    preampDb = preset.preampDb
                                )
                            )
                        },
                        label = { Text(preset.label) },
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
                        modifier = Modifier.testTag("eq_preset_${preset.id}")
                    )
                }
                if (safeState.presetId == EqualizerPreset.CUSTOM.id) {
                    FilterChip(
                        selected = true,
                        onClick = {},
                        label = { Text("Custom") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BrightOrange,
                            selectedLabelColor = ObsidianBlack
                        )
                    )
                }
            }

            // 5-Band Vertical Graphic Equalizer Deck
            Surface(
                color = CharcoalCard,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CharcoalBorder, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EqualizerState.BAND_SPECS.forEach { spec ->
                        val gain = safeState.bandGainsDb.getOrElse(spec.index) { 0f }
                        VerticalBandFader(
                            spec = spec,
                            gainDb = gain,
                            enabled = safeState.enabled,
                            onGainChange = { updatedGain ->
                                val snapped = (updatedGain * 2f).roundToInt() / 2f
                                val updatedBands = safeState.bandGainsDb.toMutableList()
                                updatedBands[spec.index] = snapped.coerceIn(
                                    EqualizerState.MIN_GAIN_DB,
                                    EqualizerState.MAX_GAIN_DB
                                )
                                onUpdateState(
                                    safeState.copy(
                                        enabled = true,
                                        presetId = EqualizerPreset.CUSTOM.id,
                                        bandGainsDb = updatedBands
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("eq_band_slider_${spec.index}")
                        )
                    }
                }
            }

            // Preamp / Output Gain + Reset Row
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PREAMP GAIN",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = formatDb(safeState.preampDb),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (safeState.enabled) BrightOrange else TextMuted
                    )
                }
                Slider(
                    value = safeState.preampDb,
                    onValueChange = { value ->
                        val snapped = (value * 2f).roundToInt() / 2f
                        onUpdateState(
                            safeState.copy(
                                enabled = true,
                                preampDb = snapped.coerceIn(
                                    EqualizerState.MIN_PREAMP_DB,
                                    EqualizerState.MAX_PREAMP_DB
                                )
                            )
                        )
                    },
                    valueRange = EqualizerState.MIN_PREAMP_DB..EqualizerState.MAX_PREAMP_DB,
                    colors = SliderDefaults.colors(
                        thumbColor = if (safeState.enabled) BrightOrange else TextSecondary,
                        activeTrackColor = if (safeState.enabled) BrightOrange else TextMuted,
                        inactiveTrackColor = CharcoalElevated
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("equalizer_preamp_slider")
                )
            }

            OutlinedButton(
                onClick = {
                    onUpdateState(
                        EqualizerState(
                            enabled = safeState.enabled,
                            presetId = EqualizerPreset.FLAT.id,
                            bandGainsDb = EqualizerPreset.FLAT.bandGainsDb,
                            preampDb = 0f
                        )
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("equalizer_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    tint = BrightOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Reset to Flat (0 dB)", color = TextPrimary)
            }
        }
    }
}

@Composable
private fun VerticalBandFader(
    spec: EqualizerBandSpec,
    gainDb: Float,
    enabled: Boolean,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (enabled) BrightOrange else TextMuted
    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = formatDbShort(gainDb),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (enabled && gainDb != 0f) BrightOrange else TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Box(
            modifier = Modifier
                .width(48.dp)
                .height(176.dp)
                .pointerInput(spec.index) {
                    detectTapGestures { offset ->
                        val fraction = (1f - (offset.y / size.height.toFloat())).coerceIn(0f, 1f)
                        val db = EqualizerState.MIN_GAIN_DB +
                            fraction * (EqualizerState.MAX_GAIN_DB - EqualizerState.MIN_GAIN_DB)
                        onGainChange(db)
                    }
                }
                .pointerInput(spec.index) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val fraction = (1f - (change.position.y / size.height.toFloat())).coerceIn(0f, 1f)
                        val db = EqualizerState.MIN_GAIN_DB +
                            fraction * (EqualizerState.MAX_GAIN_DB - EqualizerState.MIN_GAIN_DB)
                        onGainChange(db)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackWidth = 6.dp.toPx()
                val thumbRadius = 11.dp.toPx()
                val topPad = thumbRadius + 2.dp.toPx()
                val bottomPad = thumbRadius + 2.dp.toPx()
                val usableHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val centerX = size.width / 2f
                val midY = topPad + usableHeight / 2f

                val normalized = ((gainDb - EqualizerState.MIN_GAIN_DB) /
                    (EqualizerState.MAX_GAIN_DB - EqualizerState.MIN_GAIN_DB)).coerceIn(0f, 1f)
                val thumbY = topPad + (1f - normalized) * usableHeight

                // Background rail
                drawRoundRect(
                    color = CharcoalElevated,
                    topLeft = Offset(centerX - trackWidth / 2f, topPad),
                    size = Size(trackWidth, usableHeight),
                    cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                )

                // Center 0 dB tick mark
                drawLine(
                    color = CharcoalBorder,
                    start = Offset(centerX - 11.dp.toPx(), midY),
                    end = Offset(centerX + 11.dp.toPx(), midY),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Active orange segment from 0 dB center to thumb
                val segTop = minOf(midY, thumbY)
                val segHeight = kotlin.math.abs(midY - thumbY)
                if (segHeight > 0.5f) {
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(centerX - trackWidth / 2f, segTop),
                        size = Size(trackWidth, segHeight),
                        cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                    )
                }

                // Thumb glow + tactile knob
                if (enabled) {
                    drawCircle(
                        color = BrightOrange.copy(alpha = 0.24f),
                        radius = thumbRadius + 4.dp.toPx(),
                        center = Offset(centerX, thumbY)
                    )
                }
                drawCircle(
                    color = if (enabled) BrightOrange else TextSecondary,
                    radius = thumbRadius,
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = ObsidianBlack,
                    radius = thumbRadius * 0.42f,
                    center = Offset(centerX, thumbY)
                )
            }
        }

        Text(
            text = spec.shortLabel,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun EqualizerResponseCurve(
    bandGainsDb: List<Float>,
    preampDb: Float,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val curvePoints = remember(bandGainsDb, preampDb, enabled) {
        if (enabled) {
            EqualizerAudioProcessor.computeFrequencyResponseCurve(
                bandGainsDb = bandGainsDb,
                preampDb = preampDb,
                pointCount = 60
            )
        } else {
            EqualizerAudioProcessor.computeFrequencyResponseCurve(
                bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f),
                preampDb = 0f,
                pointCount = 32
            )
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val maxVisualDb = 15f

        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        // +6 dB, 0 dB, -6 dB guide lines
        listOf(-6f, 0f, 6f).forEach { dbLine ->
            val y = midY - (dbLine / maxVisualDb) * (h * 0.44f)
            drawLine(
                color = if (dbLine == 0f) CharcoalBorder else CharcoalBorder.copy(alpha = 0.45f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = if (dbLine == 0f) 1.5.dp.toPx() else 1.dp.toPx(),
                pathEffect = if (dbLine == 0f) null else dash
            )
        }

        if (curvePoints.isEmpty()) return@Canvas

        val strokePath = Path()
        val fillPath = Path()
        curvePoints.forEachIndexed { idx, (xNorm, db) ->
            val x = xNorm * w
            val y = (midY - (db / maxVisualDb) * (h * 0.44f)).coerceIn(4f, h - 4f)
            if (idx == 0) {
                strokePath.moveTo(x, y)
                fillPath.moveTo(x, midY)
                fillPath.lineTo(x, y)
            } else {
                strokePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, midY)
        fillPath.close()

        val curveColor = if (enabled) BrightOrange else TextMuted
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    curveColor.copy(alpha = if (enabled) 0.28f else 0.10f),
                    Color.Transparent
                )
            )
        )

        drawPath(
            path = strokePath,
            color = curveColor,
            style = Stroke(
                width = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        // Highlight dots at each of the 5 band center frequencies
        val minLog = ln(30.0)
        val maxLog = ln(18_000.0)
        EqualizerState.BAND_SPECS.forEach { spec ->
            val xNorm = ((ln(spec.centerFrequencyHz.toDouble()) - minLog) / (maxLog - minLog))
                .toFloat()
                .coerceIn(0f, 1f)
            val gain = if (enabled) bandGainsDb.getOrElse(spec.index) { 0f } + preampDb else 0f
            val x = xNorm * w
            val y = (midY - (gain / maxVisualDb) * (h * 0.44f)).coerceIn(6f, h - 6f)
            drawCircle(
                color = curveColor,
                radius = 4.dp.toPx(),
                center = Offset(x, y)
            )
        }
    }
}

private fun formatDb(db: Float): String {
    val sign = if (db > 0.05f) "+" else ""
    return String.format("%s%.1f dB", sign, db)
}

private fun formatDbShort(db: Float): String {
    val sign = if (db > 0.05f) "+" else ""
    return String.format("%s%.1f", sign, db)
}
