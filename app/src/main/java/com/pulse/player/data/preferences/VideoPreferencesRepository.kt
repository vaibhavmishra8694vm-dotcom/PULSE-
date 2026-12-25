package com.pulse.player.data.preferences

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pulse.player.domain.model.DEFAULT_LONG_PRESS_SPEED
import com.pulse.player.domain.model.MAX_DOUBLE_TAP_SEEK_SECONDS
import com.pulse.player.domain.model.MIN_DOUBLE_TAP_SEEK_SECONDS
import com.pulse.player.domain.model.SubtitleBackgroundOption
import com.pulse.player.domain.model.SubtitleColorOption
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoSortDirection
import com.pulse.player.domain.model.VideoSortField
import com.pulse.player.domain.model.VideoSortPreference
import com.pulse.player.domain.model.sanitizeLongPressSpeed
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.Locale

private val Context.videoPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pulse_video_preferences"
)

@Immutable
data class VideoPreferences(
    val sortPreference: VideoSortPreference = VideoSortPreference(),
    val hiddenFolderKeys: Set<String> = emptySet(),
    val seenVideoIds: Set<Long> = emptySet(),
    val decoderMode: VideoDecoderMode = VideoDecoderMode.HW,
    val aspectRatioMode: VideoAspectRatioMode = VideoAspectRatioMode.FIT,
    val orientationMode: VideoOrientationMode = VideoOrientationMode.AUTO,
    val repeatMode: VideoRepeatMode = VideoRepeatMode.ORDER,
    val autoPlayNext: Boolean = true,
    val nightModeEnabled: Boolean = false,
    val nightModeStrength: Float = 0.45f,
    val rememberBrightness: Boolean = true,
    val savedBrightness: Float = 0.5f,
    val doubleTapSeekSeconds: Int = 10,
    val backgroundPlayEnabled: Boolean = true,
    val subtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings(),
    val longPressSpeed: Float = DEFAULT_LONG_PRESS_SPEED,
    val longPressRampUp: Boolean = false,
    val enginePreference: VideoEnginePreference = VideoEnginePreference.AUTO,
    val rememberPlaybackPosition: Boolean = true,
    val deleteDirectlySkipTrash: Boolean = false,
    val showNewBadgeOnFolders: Boolean = true,
    val allowInsecureStreams: Boolean = false,
    val recordPlaybackLog: Boolean = true
)

interface VideoPreferencesRepository {
    val videoPreferences: Flow<VideoPreferences>
    suspend fun setSortPreference(preference: VideoSortPreference)
    suspend fun hideFolder(folderKey: String)
    suspend fun unhideFolder(folderKey: String)
    suspend fun markVideosSeen(videoIds: Collection<Long>)
    suspend fun setDecoderMode(mode: VideoDecoderMode) = Unit
    suspend fun setAspectRatioMode(mode: VideoAspectRatioMode) = Unit
    suspend fun setOrientationMode(mode: VideoOrientationMode) = Unit
    suspend fun setRepeatMode(mode: VideoRepeatMode) = Unit
    suspend fun setAutoPlayNext(enabled: Boolean) = Unit
    suspend fun setNightModeEnabled(enabled: Boolean) = Unit
    suspend fun setNightModeStrength(strength: Float) = Unit
    suspend fun setRememberBrightness(enabled: Boolean) = Unit
    suspend fun setSavedBrightness(brightness: Float) = Unit
    suspend fun setDoubleTapSeekSeconds(seconds: Int) = Unit
    suspend fun setBackgroundPlayEnabled(enabled: Boolean) = Unit
    suspend fun setSubtitleStyle(style: SubtitleStyleSettings) = Unit
    suspend fun setLongPressSpeed(speed: Float) = Unit
    suspend fun setLongPressRampUp(enabled: Boolean) = Unit
    suspend fun setEnginePreference(preference: VideoEnginePreference) = Unit
    suspend fun setRememberPlaybackPosition(enabled: Boolean) = Unit
    suspend fun setDeleteDirectlySkipTrash(enabled: Boolean) = Unit
    suspend fun setShowNewBadgeOnFolders(enabled: Boolean) = Unit
    suspend fun setAllowInsecureStreams(enabled: Boolean) = Unit
    suspend fun setRecordPlaybackLog(enabled: Boolean) = Unit
    suspend fun resetAllToDefaults() = Unit
}

class DataStoreVideoPreferencesRepository(
    private val context: Context
) : VideoPreferencesRepository {

    private object Keys {
        val SORT_FIELD = stringPreferencesKey("video_sort_field")
        val SORT_DIRECTION = stringPreferencesKey("video_sort_direction")
        val HIDDEN_FOLDERS = stringSetPreferencesKey("video_hidden_folders")
        val SEEN_VIDEO_IDS = stringSetPreferencesKey("video_seen_ids")
        val DECODER_MODE = stringPreferencesKey("video_decoder_mode")
        val ASPECT_RATIO_MODE = stringPreferencesKey("video_aspect_ratio_mode")
        val ORIENTATION_MODE = stringPreferencesKey("video_orientation_mode")
        val REPEAT_MODE = stringPreferencesKey("video_repeat_mode")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("video_auto_play_next")
        val NIGHT_MODE_ENABLED = booleanPreferencesKey("video_night_mode_enabled")
        val NIGHT_MODE_STRENGTH = floatPreferencesKey("video_night_mode_strength")
        val REMEMBER_BRIGHTNESS = booleanPreferencesKey("video_remember_brightness")
        val SAVED_BRIGHTNESS = floatPreferencesKey("video_saved_brightness")
        val DOUBLE_TAP_SEEK_SECONDS = intPreferencesKey("video_double_tap_seek_seconds")
        val BACKGROUND_PLAY_ENABLED = booleanPreferencesKey("video_background_play_enabled")
        val SUBTITLE_TEXT_SIZE_SP = floatPreferencesKey("video_subtitle_text_size_sp")
        val SUBTITLE_TEXT_COLOR = stringPreferencesKey("video_subtitle_text_color")
        val SUBTITLE_BACKGROUND = stringPreferencesKey("video_subtitle_background")
        val SUBTITLE_BOTTOM_PADDING_DP = intPreferencesKey("video_subtitle_bottom_padding_dp")
        val LONG_PRESS_SPEED = floatPreferencesKey("video_long_press_speed")
        val LONG_PRESS_RAMP_UP = booleanPreferencesKey("video_long_press_ramp_up")
        val ENGINE_PREFERENCE = stringPreferencesKey("video_engine_preference")
        val REMEMBER_PLAYBACK_POSITION = booleanPreferencesKey("video_remember_playback_position")
        val DELETE_DIRECTLY_SKIP_TRASH = booleanPreferencesKey("video_delete_directly_skip_trash")
        val SHOW_NEW_BADGE_ON_FOLDERS = booleanPreferencesKey("video_show_new_badge_on_folders")
        val ALLOW_INSECURE_STREAMS = booleanPreferencesKey("video_allow_insecure_streams")
        val RECORD_PLAYBACK_LOG = booleanPreferencesKey("video_record_playback_log")
    }

    override val videoPreferences: Flow<VideoPreferences> = context.videoPreferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            VideoPreferences(
                sortPreference = VideoSortPreference(
                    field = VideoSortField.fromKey(prefs[Keys.SORT_FIELD]),
                    direction = VideoSortDirection.fromKey(prefs[Keys.SORT_DIRECTION])
                ),
                hiddenFolderKeys = prefs[Keys.HIDDEN_FOLDERS] ?: emptySet(),
                seenVideoIds = (prefs[Keys.SEEN_VIDEO_IDS] ?: emptySet())
                    .mapNotNull { it.toLongOrNull() }
                    .toSet(),
                decoderMode = VideoDecoderMode.fromKey(prefs[Keys.DECODER_MODE]),
                aspectRatioMode = VideoAspectRatioMode.fromKey(prefs[Keys.ASPECT_RATIO_MODE]),
                orientationMode = VideoOrientationMode.fromKey(prefs[Keys.ORIENTATION_MODE]),
                repeatMode = VideoRepeatMode.fromKey(prefs[Keys.REPEAT_MODE]),
                autoPlayNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true,
                nightModeEnabled = prefs[Keys.NIGHT_MODE_ENABLED] ?: false,
                nightModeStrength = (prefs[Keys.NIGHT_MODE_STRENGTH] ?: 0.45f).coerceIn(0.1f, 0.85f),
                rememberBrightness = prefs[Keys.REMEMBER_BRIGHTNESS] ?: true,
                savedBrightness = (prefs[Keys.SAVED_BRIGHTNESS] ?: 0.5f).coerceIn(0.01f, 1.0f),
                doubleTapSeekSeconds = (prefs[Keys.DOUBLE_TAP_SEEK_SECONDS] ?: 10)
                    .coerceIn(MIN_DOUBLE_TAP_SEEK_SECONDS, MAX_DOUBLE_TAP_SEEK_SECONDS),
                backgroundPlayEnabled = prefs[Keys.BACKGROUND_PLAY_ENABLED] ?: true,
                subtitleStyle = SubtitleStyleSettings(
                    textSizeSp = (prefs[Keys.SUBTITLE_TEXT_SIZE_SP] ?: 18f).coerceIn(12f, 36f),
                    textColor = SubtitleColorOption.fromKey(prefs[Keys.SUBTITLE_TEXT_COLOR]),
                    background = SubtitleBackgroundOption.fromKey(prefs[Keys.SUBTITLE_BACKGROUND]),
                    bottomPaddingDp = (prefs[Keys.SUBTITLE_BOTTOM_PADDING_DP] ?: 28).coerceIn(8, 120)
                ),
                longPressSpeed = sanitizeLongPressSpeed(prefs[Keys.LONG_PRESS_SPEED] ?: DEFAULT_LONG_PRESS_SPEED),
                longPressRampUp = prefs[Keys.LONG_PRESS_RAMP_UP] ?: false,
                enginePreference = VideoEnginePreference.fromKey(prefs[Keys.ENGINE_PREFERENCE]),
                rememberPlaybackPosition = prefs[Keys.REMEMBER_PLAYBACK_POSITION] ?: true,
                deleteDirectlySkipTrash = prefs[Keys.DELETE_DIRECTLY_SKIP_TRASH] ?: false,
                showNewBadgeOnFolders = prefs[Keys.SHOW_NEW_BADGE_ON_FOLDERS] ?: true,
                allowInsecureStreams = prefs[Keys.ALLOW_INSECURE_STREAMS] ?: false,
                recordPlaybackLog = prefs[Keys.RECORD_PLAYBACK_LOG] ?: true
            )
        }

    override suspend fun setSortPreference(preference: VideoSortPreference) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.SORT_FIELD] = preference.field.key
            prefs[Keys.SORT_DIRECTION] = preference.direction.key
        }
    }

    override suspend fun hideFolder(folderKey: String) {
        val normalized = folderKey.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return
        context.videoPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_FOLDERS] ?: emptySet()
            prefs[Keys.HIDDEN_FOLDERS] = current + normalized
        }
    }

    override suspend fun unhideFolder(folderKey: String) {
        val normalized = folderKey.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return
        context.videoPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_FOLDERS] ?: emptySet()
            prefs[Keys.HIDDEN_FOLDERS] = current - normalized
        }
    }

    override suspend fun markVideosSeen(videoIds: Collection<Long>) {
        if (videoIds.isEmpty()) return
        context.videoPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.SEEN_VIDEO_IDS] ?: emptySet()
            val updated = current + videoIds.map { it.toString() }
            prefs[Keys.SEEN_VIDEO_IDS] = updated
        }
    }

    override suspend fun setDecoderMode(mode: VideoDecoderMode) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.DECODER_MODE] = mode.key
        }
    }

    override suspend fun setAspectRatioMode(mode: VideoAspectRatioMode) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.ASPECT_RATIO_MODE] = mode.key
        }
    }

    override suspend fun setOrientationMode(mode: VideoOrientationMode) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.ORIENTATION_MODE] = mode.key
        }
    }

    override suspend fun setRepeatMode(mode: VideoRepeatMode) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.REPEAT_MODE] = mode.key
        }
    }

    override suspend fun setAutoPlayNext(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.AUTO_PLAY_NEXT] = enabled
        }
    }

    override suspend fun setNightModeEnabled(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.NIGHT_MODE_ENABLED] = enabled
        }
    }

    override suspend fun setNightModeStrength(strength: Float) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.NIGHT_MODE_STRENGTH] = strength.coerceIn(0.1f, 0.85f)
        }
    }

    override suspend fun setRememberBrightness(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_BRIGHTNESS] = enabled
        }
    }

    override suspend fun setSavedBrightness(brightness: Float) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.SAVED_BRIGHTNESS] = brightness.coerceIn(0.01f, 1.0f)
        }
    }

    override suspend fun setDoubleTapSeekSeconds(seconds: Int) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.DOUBLE_TAP_SEEK_SECONDS] =
                seconds.coerceIn(MIN_DOUBLE_TAP_SEEK_SECONDS, MAX_DOUBLE_TAP_SEEK_SECONDS)
        }
    }

    override suspend fun setBackgroundPlayEnabled(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_PLAY_ENABLED] = enabled
        }
    }

    override suspend fun setSubtitleStyle(style: SubtitleStyleSettings) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.SUBTITLE_TEXT_SIZE_SP] = style.textSizeSp.coerceIn(12f, 36f)
            prefs[Keys.SUBTITLE_TEXT_COLOR] = style.textColor.key
            prefs[Keys.SUBTITLE_BACKGROUND] = style.background.key
            prefs[Keys.SUBTITLE_BOTTOM_PADDING_DP] = style.bottomPaddingDp.coerceIn(8, 120)
        }
    }

    override suspend fun setLongPressSpeed(speed: Float) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.LONG_PRESS_SPEED] = sanitizeLongPressSpeed(speed)
        }
    }

    override suspend fun setLongPressRampUp(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.LONG_PRESS_RAMP_UP] = enabled
        }
    }

    override suspend fun setEnginePreference(preference: VideoEnginePreference) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.ENGINE_PREFERENCE] = preference.key
        }
    }

    override suspend fun setRememberPlaybackPosition(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.REMEMBER_PLAYBACK_POSITION] = enabled
        }
    }

    override suspend fun setDeleteDirectlySkipTrash(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.DELETE_DIRECTLY_SKIP_TRASH] = enabled
        }
    }

    override suspend fun setShowNewBadgeOnFolders(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.SHOW_NEW_BADGE_ON_FOLDERS] = enabled
        }
    }

    override suspend fun setAllowInsecureStreams(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.ALLOW_INSECURE_STREAMS] = enabled
        }
    }

    override suspend fun setRecordPlaybackLog(enabled: Boolean) {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs[Keys.RECORD_PLAYBACK_LOG] = enabled
        }
    }

    override suspend fun resetAllToDefaults() {
        context.videoPreferencesDataStore.edit { prefs ->
            prefs.remove(Keys.SORT_FIELD)
            prefs.remove(Keys.SORT_DIRECTION)
            prefs.remove(Keys.HIDDEN_FOLDERS)
            prefs.remove(Keys.DECODER_MODE)
            prefs.remove(Keys.ASPECT_RATIO_MODE)
            prefs.remove(Keys.ORIENTATION_MODE)
            prefs.remove(Keys.REPEAT_MODE)
            prefs.remove(Keys.AUTO_PLAY_NEXT)
            prefs.remove(Keys.NIGHT_MODE_ENABLED)
            prefs.remove(Keys.NIGHT_MODE_STRENGTH)
            prefs.remove(Keys.REMEMBER_BRIGHTNESS)
            prefs.remove(Keys.SAVED_BRIGHTNESS)
            prefs.remove(Keys.DOUBLE_TAP_SEEK_SECONDS)
            prefs.remove(Keys.BACKGROUND_PLAY_ENABLED)
            prefs.remove(Keys.SUBTITLE_TEXT_SIZE_SP)
            prefs.remove(Keys.SUBTITLE_TEXT_COLOR)
            prefs.remove(Keys.SUBTITLE_BACKGROUND)
            prefs.remove(Keys.SUBTITLE_BOTTOM_PADDING_DP)
            prefs.remove(Keys.LONG_PRESS_SPEED)
            prefs.remove(Keys.LONG_PRESS_RAMP_UP)
            prefs.remove(Keys.ENGINE_PREFERENCE)
            prefs.remove(Keys.REMEMBER_PLAYBACK_POSITION)
            prefs.remove(Keys.DELETE_DIRECTLY_SKIP_TRASH)
            prefs.remove(Keys.SHOW_NEW_BADGE_ON_FOLDERS)
            prefs.remove(Keys.ALLOW_INSECURE_STREAMS)
            prefs.remove(Keys.RECORD_PLAYBACK_LOG)
        }
    }
}
