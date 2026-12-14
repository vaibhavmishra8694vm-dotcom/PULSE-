package com.pulse.player.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.AppThemeMode
import com.pulse.player.domain.model.BlurIntensity
import com.pulse.player.domain.model.EqualizerPresetOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

interface SettingsPreferencesRepository {
    val settings: Flow<AppSettings>
    suspend fun getSettings(): AppSettings
    suspend fun setDisplayName(name: String)
    suspend fun setAvatarAccentIndex(index: Int)
    suspend fun setGaplessPlayback(enabled: Boolean)
    suspend fun setCrossfadeSeconds(seconds: Int)
    suspend fun setAutoplaySimilarTracks(enabled: Boolean)
    suspend fun setAudioFocusAndHeadset(enabled: Boolean)
    suspend fun setPlaybackSpeed(speed: Float)
    suspend fun setMinTrackDurationSeconds(seconds: Int)
    suspend fun setExcludedFolders(folders: Set<String>)
    suspend fun toggleExcludedFolder(folderPath: String)
    suspend fun setThemeMode(mode: AppThemeMode) {}
    suspend fun setDynamicSystemColors(enabled: Boolean) {}
    suspend fun setBlurIntensity(intensity: BlurIntensity)
    suspend fun setDynamicAlbumArtColors(enabled: Boolean)
    suspend fun setKeepScreenOnNowPlaying(enabled: Boolean)
    suspend fun setPrivateSession(enabled: Boolean)
    suspend fun setEqualizerEnabled(enabled: Boolean)
    suspend fun setEqualizerPreset(preset: EqualizerPresetOption)
    suspend fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int)
    suspend fun setBassBoostStrength(strength: Int)
    suspend fun resetAllToDefaults() {}
}

class DataStoreSettingsPreferencesRepository(
    private val context: Context
) : SettingsPreferencesRepository {

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("settings_display_name")
        val AVATAR_ACCENT_INDEX = intPreferencesKey("settings_avatar_accent_index")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("settings_gapless_playback")
        val CROSSFADE_SECONDS = intPreferencesKey("settings_crossfade_seconds")
        val AUTOPLAY_SIMILAR = booleanPreferencesKey("settings_autoplay_similar")
        val AUDIO_FOCUS_HEADSET = booleanPreferencesKey("settings_audio_focus_headset")
        val PLAYBACK_SPEED = floatPreferencesKey("settings_playback_speed")
        val MIN_TRACK_DURATION_SEC = intPreferencesKey("settings_min_track_duration_sec")
        val EXCLUDED_FOLDERS = stringSetPreferencesKey("settings_excluded_folders")
        val THEME_MODE = stringPreferencesKey("settings_theme_mode")
        val DYNAMIC_SYSTEM_COLORS = booleanPreferencesKey("settings_dynamic_system_colors")
        val BLUR_INTENSITY = stringPreferencesKey("settings_blur_intensity")
        val DYNAMIC_ALBUM_COLORS = booleanPreferencesKey("settings_dynamic_album_colors")
        val KEEP_SCREEN_ON_NOW_PLAYING = booleanPreferencesKey("settings_keep_screen_on_now_playing")
        val PRIVATE_SESSION = booleanPreferencesKey("settings_private_session")
        val EQ_ENABLED = booleanPreferencesKey("settings_eq_enabled")
        val EQ_PRESET = stringPreferencesKey("settings_eq_preset")
        val EQ_BANDS_MB = stringPreferencesKey("settings_eq_bands_mb")
        val BASS_BOOST_STRENGTH = intPreferencesKey("settings_bass_boost_strength")
    }

    override val settings: Flow<AppSettings> = context.pulseDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val themeRaw = prefs[Keys.THEME_MODE]
            val themeMode = AppThemeMode.entries.firstOrNull { it.name == themeRaw }
                ?: AppThemeMode.SYSTEM

            val blurRaw = prefs[Keys.BLUR_INTENSITY]
            val blur = BlurIntensity.entries.firstOrNull { it.name == blurRaw } ?: BlurIntensity.MEDIUM

            val eqPresetRaw = prefs[Keys.EQ_PRESET]
            val eqPreset = EqualizerPresetOption.entries.firstOrNull { it.name == eqPresetRaw }
                ?: EqualizerPresetOption.FLAT

            val parsedBands = prefs[Keys.EQ_BANDS_MB]
                ?.split(',')
                ?.mapNotNull { it.trim().toIntOrNull()?.coerceIn(-1500, 1500) }
                ?.takeIf { it.size == 5 }
                ?: eqPreset.bandLevelsMb

            val rawSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f
            val clampedSpeed = rawSpeed.coerceIn(0.5f, 2.0f)

            val rawDuration = prefs[Keys.MIN_TRACK_DURATION_SEC] ?: AppSettings.DEFAULT_MIN_DURATION_SECONDS
            val validDuration = rawDuration.coerceIn(0, 300)

            AppSettings(
                displayName = prefs[Keys.DISPLAY_NAME]?.takeIf { it.isNotBlank() }
                    ?: AppSettings.DEFAULT_DISPLAY_NAME,
                avatarAccentIndex = (prefs[Keys.AVATAR_ACCENT_INDEX] ?: 0).coerceAtLeast(0),
                gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
                crossfadeSeconds = (prefs[Keys.CROSSFADE_SECONDS] ?: 0).coerceIn(0, 12),
                autoplaySimilarTracks = prefs[Keys.AUTOPLAY_SIMILAR] ?: true,
                audioFocusAndHeadset = prefs[Keys.AUDIO_FOCUS_HEADSET] ?: true,
                playbackSpeed = clampedSpeed,
                minTrackDurationSeconds = validDuration,
                excludedFolders = prefs[Keys.EXCLUDED_FOLDERS] ?: emptySet(),
                themeMode = themeMode,
                dynamicSystemColors = prefs[Keys.DYNAMIC_SYSTEM_COLORS] ?: false,
                blurIntensity = blur,
                dynamicAlbumArtColors = prefs[Keys.DYNAMIC_ALBUM_COLORS] ?: true,
                keepScreenOnNowPlaying = prefs[Keys.KEEP_SCREEN_ON_NOW_PLAYING] ?: false,
                privateSession = prefs[Keys.PRIVATE_SESSION] ?: false,
                equalizerEnabled = prefs[Keys.EQ_ENABLED] ?: false,
                equalizerPreset = eqPreset,
                equalizerBandsMb = parsedBands,
                bassBoostStrength = (prefs[Keys.BASS_BOOST_STRENGTH] ?: 0).coerceIn(0, 1000)
            )
        }

    override suspend fun getSettings(): AppSettings = settings.first()

    override suspend fun setDisplayName(name: String) {
        val cleaned = name.trim().ifBlank { AppSettings.DEFAULT_DISPLAY_NAME }.take(32)
        context.pulseDataStore.edit { it[Keys.DISPLAY_NAME] = cleaned }
    }

    override suspend fun setAvatarAccentIndex(index: Int) {
        context.pulseDataStore.edit { it[Keys.AVATAR_ACCENT_INDEX] = index.coerceAtLeast(0) }
    }

    override suspend fun setGaplessPlayback(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.GAPLESS_PLAYBACK] = enabled }
    }

    override suspend fun setCrossfadeSeconds(seconds: Int) {
        context.pulseDataStore.edit { it[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 12) }
    }

    override suspend fun setAutoplaySimilarTracks(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.AUTOPLAY_SIMILAR] = enabled }
    }

    override suspend fun setAudioFocusAndHeadset(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.AUDIO_FOCUS_HEADSET] = enabled }
    }

    override suspend fun setPlaybackSpeed(speed: Float) {
        context.pulseDataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    override suspend fun setMinTrackDurationSeconds(seconds: Int) {
        context.pulseDataStore.edit { it[Keys.MIN_TRACK_DURATION_SEC] = seconds.coerceIn(0, 300) }
    }

    override suspend fun setExcludedFolders(folders: Set<String>) {
        context.pulseDataStore.edit { it[Keys.EXCLUDED_FOLDERS] = folders }
    }

    override suspend fun toggleExcludedFolder(folderPath: String) {
        context.pulseDataStore.edit { prefs ->
            val current = prefs[Keys.EXCLUDED_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(folderPath)) {
                current.remove(folderPath)
            }
            prefs[Keys.EXCLUDED_FOLDERS] = current
        }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        context.pulseDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setDynamicSystemColors(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.DYNAMIC_SYSTEM_COLORS] = enabled }
    }

    override suspend fun setBlurIntensity(intensity: BlurIntensity) {
        context.pulseDataStore.edit { it[Keys.BLUR_INTENSITY] = intensity.name }
    }

    override suspend fun setDynamicAlbumArtColors(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.DYNAMIC_ALBUM_COLORS] = enabled }
    }

    override suspend fun setKeepScreenOnNowPlaying(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.KEEP_SCREEN_ON_NOW_PLAYING] = enabled }
    }

    override suspend fun setPrivateSession(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.PRIVATE_SESSION] = enabled }
    }

    override suspend fun setEqualizerEnabled(enabled: Boolean) {
        context.pulseDataStore.edit { it[Keys.EQ_ENABLED] = enabled }
    }

    override suspend fun setEqualizerPreset(preset: EqualizerPresetOption) {
        context.pulseDataStore.edit { prefs ->
            prefs[Keys.EQ_PRESET] = preset.name
            if (preset != EqualizerPresetOption.CUSTOM) {
                prefs[Keys.EQ_BANDS_MB] = preset.bandLevelsMb.joinToString(",")
            }
        }
    }

    override suspend fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) {
        if (bandIndex !in 0 until 5) return
        context.pulseDataStore.edit { prefs ->
            val currentRaw = prefs[Keys.EQ_BANDS_MB]
                ?.split(',')
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.takeIf { it.size == 5 }
                ?: EqualizerPresetOption.FLAT.bandLevelsMb
            val updated = currentRaw.toMutableList()
            updated[bandIndex] = levelMb.coerceIn(-1500, 1500)
            prefs[Keys.EQ_BANDS_MB] = updated.joinToString(",")
            prefs[Keys.EQ_PRESET] = EqualizerPresetOption.CUSTOM.name
        }
    }

    override suspend fun setBassBoostStrength(strength: Int) {
        context.pulseDataStore.edit { it[Keys.BASS_BOOST_STRENGTH] = strength.coerceIn(0, 1000) }
    }

    override suspend fun resetAllToDefaults() {
        context.pulseDataStore.edit { prefs ->
            prefs.remove(Keys.DISPLAY_NAME)
            prefs.remove(Keys.AVATAR_ACCENT_INDEX)
            prefs.remove(Keys.GAPLESS_PLAYBACK)
            prefs.remove(Keys.CROSSFADE_SECONDS)
            prefs.remove(Keys.AUTOPLAY_SIMILAR)
            prefs.remove(Keys.AUDIO_FOCUS_HEADSET)
            prefs.remove(Keys.PLAYBACK_SPEED)
            prefs.remove(Keys.MIN_TRACK_DURATION_SEC)
            prefs.remove(Keys.EXCLUDED_FOLDERS)
            prefs.remove(Keys.THEME_MODE)
            prefs.remove(Keys.DYNAMIC_SYSTEM_COLORS)
            prefs.remove(Keys.BLUR_INTENSITY)
            prefs.remove(Keys.DYNAMIC_ALBUM_COLORS)
            prefs.remove(Keys.KEEP_SCREEN_ON_NOW_PLAYING)
            prefs.remove(Keys.PRIVATE_SESSION)
            prefs.remove(Keys.EQ_ENABLED)
            prefs.remove(Keys.EQ_PRESET)
            prefs.remove(Keys.EQ_BANDS_MB)
            prefs.remove(Keys.BASS_BOOST_STRENGTH)
        }
    }
}
