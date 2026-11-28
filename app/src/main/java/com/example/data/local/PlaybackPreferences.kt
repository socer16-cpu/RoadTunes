package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioExclusionSettings
import com.example.model.EqualizerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.roadTunesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "roadtunes_playback_prefs"
)

@Serializable
data class SavedPlaybackState(
    val queueUris: List<String> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val lastTitle: String = "",
    val lastArtist: String = "",
    val lastAlbumArtUri: String = ""
)

class PlaybackPreferences(private val context: Context) {

    private object Keys {
        val QUEUE_URIS_JSON = stringPreferencesKey("queue_uris_json")
        val CURRENT_INDEX = intPreferencesKey("current_index")
        val POSITION_MS = longPreferencesKey("position_ms")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val LAST_TITLE = stringPreferencesKey("last_title")
        val LAST_ARTIST = stringPreferencesKey("last_artist")
        val LAST_ALBUM_ART_URI = stringPreferencesKey("last_album_art_uri")
        val EQUALIZER_JSON = stringPreferencesKey("equalizer_json")
        val EXCLUSION_SETTINGS_JSON = stringPreferencesKey("exclusion_settings_json")
    }

    private val json = Json { ignoreUnknownKeys = true }

    val playbackStateFlow: Flow<SavedPlaybackState> = context.roadTunesDataStore.data.map { prefs ->
        val rawQueue = prefs[Keys.QUEUE_URIS_JSON]
        val queue = if (rawQueue.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<String>>(rawQueue) }.getOrDefault(emptyList())
        }
        SavedPlaybackState(
            queueUris = queue,
            currentIndex = prefs[Keys.CURRENT_INDEX] ?: 0,
            positionMs = prefs[Keys.POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE] ?: 0,
            lastTitle = prefs[Keys.LAST_TITLE] ?: "",
            lastArtist = prefs[Keys.LAST_ARTIST] ?: "",
            lastAlbumArtUri = prefs[Keys.LAST_ALBUM_ART_URI] ?: ""
        )
    }

    suspend fun getSavedPlaybackState(): SavedPlaybackState = playbackStateFlow.first()

    suspend fun savePlaybackState(
        queueUris: List<String>,
        currentIndex: Int,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int,
        lastTitle: String = "",
        lastArtist: String = "",
        lastAlbumArtUri: String = ""
    ) {
        context.roadTunesDataStore.edit { prefs ->
            prefs[Keys.QUEUE_URIS_JSON] = json.encodeToString(queueUris)
            prefs[Keys.CURRENT_INDEX] = currentIndex
            prefs[Keys.POSITION_MS] = positionMs.coerceAtLeast(0L)
            prefs[Keys.SHUFFLE_ENABLED] = shuffleEnabled
            prefs[Keys.REPEAT_MODE] = repeatMode
            if (lastTitle.isNotBlank()) prefs[Keys.LAST_TITLE] = lastTitle
            if (lastArtist.isNotBlank()) prefs[Keys.LAST_ARTIST] = lastArtist
            prefs[Keys.LAST_ALBUM_ART_URI] = lastAlbumArtUri
        }
    }

    suspend fun updatePosition(positionMs: Long, currentIndex: Int) {
        context.roadTunesDataStore.edit { prefs ->
            prefs[Keys.POSITION_MS] = positionMs.coerceAtLeast(0L)
            prefs[Keys.CURRENT_INDEX] = currentIndex
        }
    }

    suspend fun updateModes(shuffleEnabled: Boolean, repeatMode: Int) {
        context.roadTunesDataStore.edit { prefs ->
            prefs[Keys.SHUFFLE_ENABLED] = shuffleEnabled
            prefs[Keys.REPEAT_MODE] = repeatMode
        }
    }

    val equalizerStateFlow: Flow<EqualizerState> = context.roadTunesDataStore.data.map { prefs ->
        val raw = prefs[Keys.EQUALIZER_JSON]
        if (raw.isNullOrBlank()) {
            EqualizerState()
        } else {
            runCatching { json.decodeFromString<EqualizerState>(raw).normalized() }
                .getOrDefault(EqualizerState())
        }
    }

    suspend fun getSavedEqualizerState(): EqualizerState = equalizerStateFlow.first()

    suspend fun saveEqualizerState(state: EqualizerState) {
        val safe = state.normalized()
        context.roadTunesDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_JSON] = json.encodeToString(safe)
        }
    }

    val audioExclusionSettingsFlow: Flow<AudioExclusionSettings> = context.roadTunesDataStore.data.map { prefs ->
        val raw = prefs[Keys.EXCLUSION_SETTINGS_JSON]
        if (raw.isNullOrBlank()) {
            AudioExclusionSettings()
        } else {
            runCatching { json.decodeFromString<AudioExclusionSettings>(raw).normalized() }
                .getOrDefault(AudioExclusionSettings())
        }
    }

    suspend fun getAudioExclusionSettings(): AudioExclusionSettings = audioExclusionSettingsFlow.first()

    suspend fun saveAudioExclusionSettings(settings: AudioExclusionSettings) {
        val safe = settings.normalized()
        context.roadTunesDataStore.edit { prefs ->
            prefs[Keys.EXCLUSION_SETTINGS_JSON] = json.encodeToString(safe)
        }
    }
}
