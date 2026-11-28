package com.example.model

import kotlinx.serialization.Serializable

data class EqualizerBandSpec(
    val index: Int,
    val centerFrequencyHz: Float,
    val shortLabel: String
)

enum class EqualizerPreset(
    val id: String,
    val label: String,
    val bandGainsDb: List<Float>,
    val preampDb: Float = 0f,
    val isSpeechProfile: Boolean = false
) {
    FLAT(
        id = "flat",
        label = "Flat",
        bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f)
    ),
    ROAD_CABIN(
        id = "road_cabin",
        label = "Road Cabin",
        bandGainsDb = listOf(4.5f, 1.5f, 1.0f, 2.5f, 3.5f),
        preampDb = -1.0f
    ),
    BASS_BOOST(
        id = "bass_boost",
        label = "Bass Boost",
        bandGainsDb = listOf(7.5f, 4.0f, 0.5f, 0f, 1.0f),
        preampDb = -2.0f
    ),
    ROCK(
        id = "rock",
        label = "Rock",
        bandGainsDb = listOf(4.5f, 2.0f, -1.0f, 3.0f, 5.0f),
        preampDb = -1.0f
    ),
    POP(
        id = "pop",
        label = "Pop",
        bandGainsDb = listOf(-1.0f, 2.5f, 4.0f, 2.0f, -1.0f)
    ),
    JAZZ(
        id = "jazz",
        label = "Jazz",
        bandGainsDb = listOf(3.0f, 1.5f, -1.0f, 2.0f, 4.0f)
    ),
    CLASSICAL(
        id = "classical",
        label = "Classical",
        bandGainsDb = listOf(4.0f, 2.0f, -1.5f, 2.5f, 4.5f)
    ),
    VOCAL_SPEECH(
        id = "vocal",
        label = "Vocal / Speech",
        bandGainsDb = listOf(-2.5f, 1.0f, 5.5f, 4.0f, 0.5f),
        isSpeechProfile = true
    ),
    CUSTOM(
        id = "custom",
        label = "Custom",
        bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f)
    );

    companion object {
        fun fromId(id: String?): EqualizerPreset {
            return entries.firstOrNull { it.id == id } ?: FLAT
        }
    }
}

@Serializable
data class EqualizerState(
    val enabled: Boolean = false,
    val presetId: String = EqualizerPreset.FLAT.id,
    val bandGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val preampDb: Float = 0f
) {
    val activePreset: EqualizerPreset
        get() = EqualizerPreset.fromId(presetId)

    fun normalized(): EqualizerState {
        val safeBands = List(BAND_SPECS.size) { index ->
            bandGainsDb.getOrElse(index) { 0f }.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }
        return copy(
            bandGainsDb = safeBands,
            preampDb = preampDb.coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB)
        )
    }

    companion object {
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 12f
        const val MIN_PREAMP_DB = -6f
        const val MAX_PREAMP_DB = 6f

        val BAND_SPECS: List<EqualizerBandSpec> = listOf(
            EqualizerBandSpec(0, 60f, "60Hz"),
            EqualizerBandSpec(1, 230f, "230Hz"),
            EqualizerBandSpec(2, 910f, "910Hz"),
            EqualizerBandSpec(3, 3600f, "3.6k"),
            EqualizerBandSpec(4, 14000f, "14k")
        )
    }
}
