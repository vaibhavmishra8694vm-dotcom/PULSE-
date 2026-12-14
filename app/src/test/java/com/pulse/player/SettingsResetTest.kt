package com.pulse.player

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.pulse.player.data.local.LikedSongEntity
import com.pulse.player.data.local.PlaybackSnapshotEntity
import com.pulse.player.data.local.PlaylistEntity
import com.pulse.player.data.local.SongEntity
import com.pulse.player.data.local.PulseDatabase
import com.pulse.player.data.local.VideoEntity
import com.pulse.player.data.local.VideoFavoriteEntity
import com.pulse.player.data.local.VideoHistoryEntity
import com.pulse.player.data.local.toQueueEntity
import com.pulse.player.data.preferences.DataStorePlaybackPreferencesRepository
import com.pulse.player.data.preferences.DataStoreSettingsPreferencesRepository
import com.pulse.player.data.preferences.DataStoreSortPreferencesRepository
import com.pulse.player.data.preferences.DataStoreVideoPreferencesRepository
import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.AppSettings
import com.pulse.player.domain.model.AppThemeMode
import com.pulse.player.domain.model.BlurIntensity
import com.pulse.player.domain.model.EqualizerPresetOption
import com.pulse.player.domain.model.RepeatMode
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption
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
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsResetTest {

    private lateinit var context: Context
    private lateinit var database: PulseDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, PulseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `resetting all settings restores defaults for music sort and video preferences while preserving user data`() = runTest {
        val settingsRepo = DataStoreSettingsPreferencesRepository(context)
        val sortRepo = DataStoreSortPreferencesRepository(context)
        val videoPrefsRepo = DataStoreVideoPreferencesRepository(context)
        val playbackPrefsRepo = DataStorePlaybackPreferencesRepository(context)

        // 1. Customize every settings category (music, theme, EQ, sort, video)
        settingsRepo.setDisplayName("Custom Listener")
        settingsRepo.setAvatarAccentIndex(3)
        settingsRepo.setGaplessPlayback(false)
        settingsRepo.setCrossfadeSeconds(7)
        settingsRepo.setAutoplaySimilarTracks(false)
        settingsRepo.setAudioFocusAndHeadset(false)
        settingsRepo.setPlaybackSpeed(1.5f)
        settingsRepo.setMinTrackDurationSeconds(45)
        settingsRepo.setExcludedFolders(setOf("/storage/emulated/0/Recordings"))
        settingsRepo.setThemeMode(AppThemeMode.DARK)
        settingsRepo.setDynamicSystemColors(true)
        settingsRepo.setBlurIntensity(BlurIntensity.HIGH)
        settingsRepo.setDynamicAlbumArtColors(false)
        settingsRepo.setKeepScreenOnNowPlaying(true)
        settingsRepo.setPrivateSession(true)
        settingsRepo.setEqualizerEnabled(true)
        settingsRepo.setEqualizerPreset(EqualizerPresetOption.BASS_BOOST)
        settingsRepo.setEqualizerBandLevel(0, 600)
        settingsRepo.setBassBoostStrength(750)

        sortRepo.setSortOption(SortOption.DURATION)

        videoPrefsRepo.setSortPreference(
            VideoSortPreference(
                field = VideoSortField.SIZE,
                direction = VideoSortDirection.ASC
            )
        )
        videoPrefsRepo.hideFolder("/storage/emulated/0/WhatsApp Video")
        videoPrefsRepo.markVideosSeen(listOf(9001L, 9002L))
        videoPrefsRepo.setDecoderMode(VideoDecoderMode.SW)
        videoPrefsRepo.setAspectRatioMode(VideoAspectRatioMode.FILL)
        videoPrefsRepo.setOrientationMode(VideoOrientationMode.LANDSCAPE)
        videoPrefsRepo.setRepeatMode(VideoRepeatMode.REPEAT_ONE)
        videoPrefsRepo.setAutoPlayNext(false)
        videoPrefsRepo.setNightModeEnabled(true)
        videoPrefsRepo.setNightModeStrength(0.7f)
        videoPrefsRepo.setRememberBrightness(false)
        videoPrefsRepo.setSavedBrightness(0.8f)
        videoPrefsRepo.setDoubleTapSeekSeconds(20)
        videoPrefsRepo.setBackgroundPlayEnabled(false)
        videoPrefsRepo.setSubtitleStyle(
            SubtitleStyleSettings(
                textSizeSp = 24f,
                textColor = SubtitleColorOption.YELLOW,
                background = SubtitleBackgroundOption.SOLID_BLACK,
                bottomPaddingDp = 48
            )
        )
        videoPrefsRepo.setLongPressSpeed(3.0f)
        videoPrefsRepo.setLongPressRampUp(true)
        videoPrefsRepo.setEnginePreference(VideoEnginePreference.VLC)
        videoPrefsRepo.setRememberPlaybackPosition(false)
        videoPrefsRepo.setDeleteDirectlySkipTrash(true)
        videoPrefsRepo.setShowNewBadgeOnFolders(false)
        videoPrefsRepo.setAllowInsecureHttpStreams(true)

        // Active playback shuffle/repeat (separate from settings reset)
        playbackPrefsRepo.setShuffleEnabled(true)
        playbackPrefsRepo.setRepeatMode(RepeatMode.ALL)

        // 2. Seed durable user data in Room: library, favorites, playlists, history, videos, saved queue
        val songEntity = SongEntity(
            id = 501L,
            title = "Dire Dire Docks",
            artist = "Koji Kondo",
            album = "Super Mario 64",
            durationMs = 185_000L,
            albumArtUri = null,
            contentUri = "content://media/external/audio/media/501",
            dateAddedSeconds = 1_700_000_000L,
            sizeBytes = 5_000_000L
        )
        val song = Song(
            id = 501L,
            title = "Dire Dire Docks",
            artist = "Koji Kondo",
            album = "Super Mario 64",
            durationMs = 185_000L,
            albumArtUri = null,
            contentUri = "content://media/external/audio/media/501",
            dateAddedSeconds = 1_700_000_000L,
            sizeBytes = 5_000_000L
        )
        database.songDao().insertSongs(listOf(songEntity))
        database.songDao().likeSong(LikedSongEntity(songId = 501L, likedAt = 1234L))
        val playlistId = database.playlistDao().insertPlaylist(PlaylistEntity(name = "Chill Pulse", createdAt = 1000L))
        database.playlistDao().addSongToPlaylist(playlistId, 501L)
        database.historyDao().recordTrackStart(song, timestampMs = 5_000L)
        database.queueDao().saveQueueState(
            items = listOf(song.toQueueEntity(0)),
            snapshot = PlaybackSnapshotEntity(currentIndex = 0, positionMs = 45_000L, playbackSource = "Playlist: Chill Pulse")
        )
        database.videoDao().insertVideos(
            listOf(
                VideoEntity(
                    id = 9001L,
                    title = "Speedrun Highlight",
                    displayName = "speedrun.mp4",
                    durationMs = 60_000L,
                    sizeBytes = 12_000_000L,
                    width = 1920,
                    height = 1080,
                    folderName = "Movies",
                    folderPath = "Movies",
                    dateAddedSeconds = 1_700_000_000L,
                    contentUri = "content://media/external/video/media/9001"
                )
            )
        )
        database.videoDao().insertFavoriteVideo(VideoFavoriteEntity(videoId = 9001L, favoritedAtMs = 6_000L))
        database.videoDao().upsertVideoHistory(VideoHistoryEntity(videoId = 9001L, lastPlayedAt = 7_000L))

        // 3. Execute settings reset (same operations triggered by Settings > Reset all settings to default)
        settingsRepo.resetAllToDefaults()
        sortRepo.resetToDefault()
        videoPrefsRepo.resetAllToDefaults()

        // 4. Verify all preference repositories returned to defaults immediately
        assertEquals(AppSettings(), settingsRepo.getSettings())
        assertEquals(SortOption.TITLE_ASC, sortRepo.sortOption.first())

        val resetVideoPrefs = videoPrefsRepo.videoPreferences.first()
        val expectedVideoDefaults = VideoPreferences(seenVideoIds = setOf(9001L, 9002L))
        assertEquals(expectedVideoDefaults, resetVideoPrefs)

        // 5. Verify playback shuffle/repeat and ALL Room user data remain completely intact
        val playbackPrefs = playbackPrefsRepo.getPlaybackPreferences()
        assertTrue(playbackPrefs.shuffleEnabled)
        assertEquals(RepeatMode.ALL, playbackPrefs.repeatMode)

        assertEquals(listOf(501L), database.songDao().observeAllSongs().first().map { it.id })
        assertTrue(database.songDao().isSongLiked(501L))
        assertEquals(1, database.playlistDao().observeAllPlaylists().first().size)
        assertEquals(listOf(501L), database.playlistDao().getSongsForPlaylist(playlistId).map { it.songId })
        assertEquals(1, database.historyDao().observeRecentPlays().first().size)
        assertEquals(1, database.historyDao().getSongStat(501L)?.playCount)
        assertEquals(listOf(501L), database.queueDao().getSavedQueueItems().map { it.songId })
        assertEquals(45_000L, database.queueDao().getSnapshot()?.positionMs)
        assertEquals(listOf(9001L), database.videoDao().observeAllVideos().first().map { it.id })
        assertTrue(database.videoDao().isFavoriteVideo(9001L))
        assertEquals(listOf(9001L), database.videoDao().observeVideoHistory().first().map { it.videoId })
    }
}
