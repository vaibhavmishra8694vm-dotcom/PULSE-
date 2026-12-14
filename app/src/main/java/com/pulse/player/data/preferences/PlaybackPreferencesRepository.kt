package com.pulse.player.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pulse.player.domain.model.RepeatMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

data class PlaybackPreferences(
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF
)

interface PlaybackPreferencesRepository {
    val playbackPreferences: Flow<PlaybackPreferences>
    suspend fun getPlaybackPreferences(): PlaybackPreferences
    suspend fun setShuffleEnabled(enabled: Boolean)
    suspend fun setRepeatMode(repeatMode: RepeatMode)
}

class DataStorePlaybackPreferencesRepository(
    private val context: Context
) : PlaybackPreferencesRepository {

    private object Keys {
        val SHUFFLE_ENABLED = booleanPreferencesKey("playback_shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("playback_repeat_mode")
    }

    override val playbackPreferences: Flow<PlaybackPreferences> = context.pulseDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            val shuffle = preferences[Keys.SHUFFLE_ENABLED] ?: false
            val repeatRaw = preferences[Keys.REPEAT_MODE]
            val repeat = RepeatMode.entries.firstOrNull { it.name == repeatRaw } ?: RepeatMode.OFF
            PlaybackPreferences(
                shuffleEnabled = shuffle,
                repeatMode = repeat
            )
        }

    override suspend fun getPlaybackPreferences(): PlaybackPreferences {
        return playbackPreferences.first()
    }

    override suspend fun setShuffleEnabled(enabled: Boolean) {
        context.pulseDataStore.edit { preferences ->
            preferences[Keys.SHUFFLE_ENABLED] = enabled
        }
    }

    override suspend fun setRepeatMode(repeatMode: RepeatMode) {
        context.pulseDataStore.edit { preferences ->
            preferences[Keys.REPEAT_MODE] = repeatMode.name
        }
    }
}
