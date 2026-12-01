package com.vgm.player

import android.media.AudioDeviceInfo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.vgm.player.data.local.PlaybackSnapshotEntity
import com.vgm.player.data.local.QueueDao
import com.vgm.player.data.local.QueueItemEntity
import com.vgm.player.data.local.toEntity
import com.vgm.player.data.lyrics.LocalLyricsLoader
import com.vgm.player.data.lyrics.LrcParser
import com.vgm.player.data.preferences.SettingsPreferencesRepository
import com.vgm.player.data.preferences.SortPreferencesRepository
import com.vgm.player.data.repository.ListeningHistoryRepository
import com.vgm.player.data.scanner.MediaStoreAudioScanner
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.AppThemeMode
import com.vgm.player.domain.model.BlurIntensity
import com.vgm.player.domain.model.EqualizerPresetOption
import com.vgm.player.domain.model.ListeningStats
import com.vgm.player.domain.model.MostPlayedSongStat
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.Playlist
import com.vgm.player.domain.model.RecentPlayRecord
import com.vgm.player.domain.model.RemovedQueueItem
import com.vgm.player.domain.model.RepeatMode
import com.vgm.player.domain.model.SleepTimerMode
import com.vgm.player.domain.model.SleepTimerState
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.domain.model.SortOption
import com.vgm.player.domain.repository.SongRepository
import com.vgm.player.player.AudioOutputCategory
import com.vgm.player.player.AudioOutputHelper
import com.vgm.player.player.ExplicitShuffleOrder
import com.vgm.player.player.PlaybackQueueManager
import com.vgm.player.player.PlayerController
import com.vgm.player.ui.components.buildAlphabetIndexMap
import com.vgm.player.ui.library.LibraryViewModel
import com.vgm.player.ui.library.PermissionState
import com.vgm.player.ui.library.buildQuickAccessSongs
import com.vgm.player.data.preferences.VideoPreferences
import com.vgm.player.data.preferences.VideoPreferencesRepository
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.LONG_PRESS_REWIND_STEP_INTERVAL_MS
import com.vgm.player.domain.model.MIN_AB_REPEAT_SPAN_MS
import com.vgm.player.domain.model.SubtitleDelayShifter
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.VideoSortDirection
import com.vgm.player.domain.model.VideoSortField
import com.vgm.player.domain.model.VideoSortPreference
import com.vgm.player.domain.model.calculateRewindStepPositionMs
import com.vgm.player.domain.model.computePositionToPersistMs
import com.vgm.player.domain.model.formatVideoSpeed
import com.vgm.player.domain.model.formatVideoTimestamp
import com.vgm.player.domain.model.nextAbRepeatState
import com.vgm.player.domain.model.resolveAbRepeatJumpTargetMs
import com.vgm.player.domain.model.resolveLongPressSpeed
import com.vgm.player.domain.model.resolveResumePositionMs
import com.vgm.player.domain.model.sanitizeLongPressSpeed
import com.vgm.player.domain.model.selectNextVideoIndex
import com.vgm.player.domain.model.selectPreviousVideoIndex
import com.vgm.player.domain.repository.VideoRepository
import com.vgm.player.ui.player.MiniPlayerFallbackColor
import com.vgm.player.ui.player.calculateContrastingOnColor
import com.vgm.player.ui.player.deriveMiniPlayerColor
import com.vgm.player.ui.player.deriveNowPlayingPalette
import com.vgm.player.ui.player.ensureReadableAccent
import com.vgm.player.ui.videos.VideoPermissionState
import com.vgm.player.ui.videos.VideosViewModel
import com.vgm.player.ui.videos.buildVideoFolders
import com.vgm.player.data.scanner.hasSupportedExtraVideoExtension
import com.vgm.player.data.scanner.mergeScannedVideos
import com.vgm.player.ui.videos.player.engine.EngineFallbackReason
import com.vgm.player.ui.videos.player.engine.EngineType
import com.vgm.player.ui.videos.player.engine.VLC_PREFERRED_EXTENSIONS
import com.vgm.player.ui.videos.player.engine.VideoEngineFactory
import com.vgm.player.ui.videos.player.engine.VideoEnginePreference
import com.vgm.player.ui.videos.player.engine.classifyExoPlaybackError
import com.vgm.player.ui.videos.player.engine.decideFallbackEngine
import com.vgm.player.ui.videos.player.engine.extractVideoExtension
import com.vgm.player.ui.videos.player.engine.resolveInitialEngineForVideo
import com.vgm.player.ui.videos.player.engine.resolveVideoEngineType
import com.vgm.player.ui.videos.filterRecentVideos
import com.vgm.player.ui.videos.sortVideos
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExampleUnitTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private class FakeSortPreferencesRepository(
        initialSort: SortOption = SortOption.TITLE_ASC
    ) : SortPreferencesRepository {
        private val flow = MutableStateFlow(initialSort)
        override val sortOption: Flow<SortOption> = flow
        override suspend fun setSortOption(sortOption: SortOption) {
            flow.value = sortOption
        }
    }

    private class FakePlayerController : PlayerController {
        private val _playerState = MutableStateFlow(PlayerState())
        override val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

        private val _playbackPositionMs = MutableStateFlow(0L)
        override val playbackPositionMs: StateFlow<Long> = _playbackPositionMs.asStateFlow()

        var connected = false
        val reconciledSongIdSets = mutableListOf<Set<Long>>()
        val permanentlyRemovedSongIds = mutableListOf<Long>()

        override fun connect() {
            connected = true
        }

        override fun play(song: Song, queue: List<Song>, playbackSource: String) {
            _playbackPositionMs.value = 0L
            _playerState.update { current ->
                current.copy(
                    currentSong = song,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = song.durationMs,
                    isBuffering = false,
                    queue = queue,
                    playbackSource = playbackSource
                )
            }
        }

        override fun playNext(song: Song) {
            val state = _playerState.value
            if (state.currentSong == null || state.queue.isEmpty()) {
                play(song, listOf(song))
                return
            }
            val currentIdx = state.queue.indexOfFirst { it.id == state.currentSong.id }.coerceAtLeast(0)
            val updated = state.queue.toMutableList().apply {
                add((currentIdx + 1).coerceAtMost(size), song)
            }
            _playerState.update { it.copy(queue = updated) }
        }

        override fun addToQueue(song: Song) {
            val state = _playerState.value
            if (state.currentSong == null || state.queue.isEmpty()) {
                play(song, listOf(song))
                return
            }
            _playerState.update { it.copy(queue = it.queue + song) }
        }

        override fun pause() {
            _playerState.update { it.copy(isPlaying = false) }
        }

        override fun resume() {
            _playerState.update { it.copy(isPlaying = true) }
        }

        override fun togglePlayPause() {
            _playerState.update { it.copy(isPlaying = !it.isPlaying) }
        }

        override fun next() {
            val state = _playerState.value
            val currentIdx = state.queue.indexOfFirst { it.id == state.currentSong?.id }
            if (currentIdx in 0 until state.queue.lastIndex) {
                val nextSong = state.queue[currentIdx + 1]
                _playerState.update {
                    it.copy(currentSong = nextSong, positionMs = 0L, durationMs = nextSong.durationMs)
                }
            }
        }

        override fun previous() {
            val state = _playerState.value
            val currentIdx = state.queue.indexOfFirst { it.id == state.currentSong?.id }
            if (currentIdx > 0) {
                val prevSong = state.queue[currentIdx - 1]
                _playerState.update {
                    it.copy(currentSong = prevSong, positionMs = 0L, durationMs = prevSong.durationMs)
                }
            }
        }

        override fun seekTo(positionMs: Long) {
            _playbackPositionMs.value = positionMs
            _playerState.update { it.copy(positionMs = positionMs) }
        }

        override fun toggleShuffle() {
            _playerState.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
        }

        override fun cycleRepeatMode() {
            _playerState.update { it.copy(repeatMode = it.repeatMode.next()) }
        }

        override fun playQueueItem(queueId: Long) {
            val song = _playerState.value.queue.firstOrNull { it.id == queueId } ?: return
            _playerState.update { it.copy(currentSong = song, positionMs = 0L, isPlaying = true) }
        }

        override fun moveQueueItem(fromOrderedIndex: Int, toOrderedIndex: Int) {
            val mutable = _playerState.value.queue.toMutableList()
            if (fromOrderedIndex !in mutable.indices || toOrderedIndex !in mutable.indices) return
            val moved = mutable.removeAt(fromOrderedIndex)
            mutable.add(toOrderedIndex, moved)
            _playerState.update { it.copy(queue = mutable) }
        }

        override fun removeQueueItem(queueId: Long): RemovedQueueItem? {
            val current = _playerState.value
            val idx = current.queue.indexOfFirst { it.id == queueId }
            if (idx !in current.queue.indices) return null
            val song = current.queue[idx]
            val wasCurrent = current.currentSong?.id == song.id
            val updated = current.queue.toMutableList().apply { removeAt(idx) }
            if (updated.isEmpty()) {
                stop()
            } else {
                val nextSong = if (wasCurrent) updated[idx.coerceAtMost(updated.lastIndex)] else current.currentSong
                _playerState.update { it.copy(queue = updated, currentSong = nextSong) }
            }
            return RemovedQueueItem(song, idx, wasCurrent, current.positionMs)
        }

        override fun restoreQueueItem(removed: RemovedQueueItem) {
            val updated = _playerState.value.queue.toMutableList().apply {
                add(removed.orderedIndex.coerceIn(0, size), removed.song)
            }
            _playerState.update {
                it.copy(
                    queue = updated,
                    currentSong = it.currentSong ?: removed.song
                )
            }
        }

        override fun clearQueue() = stop()

        override fun setSleepTimerMinutes(minutes: Int) {
            val totalMs = minutes * 60_000L
            _playerState.update {
                it.copy(
                    sleepTimer = SleepTimerState(
                        mode = SleepTimerMode.DURATION,
                        remainingMs = totalMs,
                        totalDurationMs = totalMs
                    )
                )
            }
        }

        override fun setSleepTimerEndOfTrack() {
            _playerState.update {
                it.copy(sleepTimer = SleepTimerState(mode = SleepTimerMode.END_OF_TRACK))
            }
        }

        override fun cancelSleepTimer() {
            _playerState.update { it.copy(sleepTimer = SleepTimerState()) }
        }

        override fun setAudioOutputDevice(deviceId: Int?) {
            _playerState.update { it.copy(activeAudioDeviceId = deviceId) }
        }

        override fun persistCurrentState() = Unit

        override fun stop() {
            _playerState.update {
                PlayerState(
                    shuffleEnabled = it.shuffleEnabled,
                    repeatMode = it.repeatMode,
                    activeAudioDeviceId = it.activeAudioDeviceId
                )
            }
        }

        override fun refreshPosition() = Unit

        override fun clearError() {
            _playerState.update { it.copy(errorMessage = null) }
        }

        override fun reconcileLibrarySongs(validSongIds: Set<Long>) {
            reconciledSongIdSets.add(validSongIds)
        }

        override fun removeSongFromQueuePermanently(songId: Long) {
            permanentlyRemovedSongIds.add(songId)
            val remaining = _playerState.value.queue.filterNot { it.id == songId }
            if (remaining.isEmpty()) {
                stop()
            } else {
                val nextCurrent = if (_playerState.value.currentSong?.id == songId) {
                    remaining.first()
                } else {
                    _playerState.value.currentSong
                }
                _playerState.update { it.copy(queue = remaining, currentSong = nextCurrent) }
            }
        }

        override fun release() = Unit
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun songDurationAndFileMetadataFormatting_areAccurate() {
        assertEquals("03:45", Song.formatDuration(225_000L))
        assertEquals("00:10", Song.formatDuration(10_000L))
        assertEquals("1:02:05", Song.formatDuration(3_725_000L))
        assertEquals("5.0 MB", Song.formatFileSize(5L * 1024L * 1024L))
        assertEquals("FLAC", Song.formatAudioType("audio/flac", "/Music/track.flac"))
    }

    @Test
    fun songEntityMapping_roundTripsAllFields() {
        val song = Song(
            id = 42L,
            title = "Dire, Dire Docks",
            artist = "Koji Kondo",
            album = "Super Mario 64 OST",
            durationMs = 186_000L,
            albumArtUri = "content://media/external/audio/albumart/7",
            contentUri = "content://media/external/audio/media/42",
            dateAddedSeconds = 1700000000L,
            sizeBytes = 4_200_000L,
            mimeType = "audio/mpeg",
            bitrateBps = 320_000,
            filePath = "/storage/emulated/0/Music/dire.mp3"
        )
        val entity = song.toEntity(scanTimestamp = 123456789L)
        val roundTripped = entity.toDomain()
        assertEquals(song, roundTripped)
    }

    @Test
    fun alphabetIndexMap_mapsFirstOccurrenceOfLettersAndSymbols() {
        val songs = listOf(
            Song(1L, "1999", "A", "Alb", 15_000L, null, "u1"),
            Song(2L, "Aquatic Ambience", "B", "Alb", 15_000L, null, "u2"),
            Song(3L, "Bob-omb Battlefield", "C", "Alb", 15_000L, null, "u3"),
            Song(4L, "Bridge Zone", "C", "Alb", 15_000L, null, "u4")
        )
        val indexMap = buildAlphabetIndexMap(songs)
        assertEquals(0, indexMap['#'])
        assertEquals(1, indexMap['A'])
        assertEquals(2, indexMap['B'])
    }

    @Test
    fun libraryViewModel_supportsSortingAlbumsArtistsDebouncedSearchAndQueueActions() = runTest {
        val sampleSongs = listOf(
            Song(
                id = 1L,
                title = "Zelda Lullaby",
                artist = "Koji Kondo",
                album = "Ocarina of Time",
                durationMs = 120_000L,
                albumArtUri = null,
                contentUri = "content://media/external/audio/media/1",
                dateAddedSeconds = 100L
            ),
            Song(
                id = 2L,
                title = "Aquatic Ambience",
                artist = "David Wise",
                album = "Donkey Kong Country",
                durationMs = 210_000L,
                albumArtUri = "content://media/external/audio/albumart/2",
                contentUri = "content://media/external/audio/media/2",
                dateAddedSeconds = 300L
            ),
            Song(
                id = 3L,
                title = "Gerudo Valley",
                artist = "Koji Kondo",
                album = "Ocarina of Time",
                durationMs = 180_000L,
                albumArtUri = "content://media/external/audio/albumart/1",
                contentUri = "content://media/external/audio/media/3",
                dateAddedSeconds = 200L
            )
        )

        val fakeRepo = object : SongRepository {
            private val flow = MutableStateFlow<List<Song>>(emptyList())
            private val likedFlow = MutableStateFlow<Set<Long>>(emptySet())
            override fun observeSongs(): Flow<List<Song>> = flow
            override fun observeLikedSongIds(): Flow<Set<Long>> = likedFlow
            override suspend fun getCachedSongCount(): Int = flow.value.size
            override suspend fun rescanDeviceAudio(): Result<Int> {
                flow.value = sampleSongs
                return Result.success(sampleSongs.size)
            }
            override suspend fun toggleLikeSong(songId: Long): Boolean {
                val updated = likedFlow.value.toMutableSet()
                val nowLiked = if (updated.remove(songId)) false else {
                    updated.add(songId)
                    true
                }
                likedFlow.value = updated
                return nowLiked
            }
        }

        val fakePlayer = FakePlayerController()
        val fakePrefs = FakeSortPreferencesRepository()

        val viewModel = LibraryViewModel(
            songRepository = fakeRepo,
            sortPreferencesRepository = fakePrefs,
            playerController = fakePlayer,
            initialPermissionGranted = false
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        assertEquals(PermissionState.RATIONALE, viewModel.uiState.value.permissionState)

        viewModel.onPermissionResult(false)
        assertEquals(PermissionState.DENIED, viewModel.uiState.value.permissionState)

        viewModel.onPermissionResult(true)
        assertEquals(PermissionState.GRANTED, viewModel.uiState.value.permissionState)
        assertTrue(fakePlayer.connected)
        assertEquals(3, viewModel.uiState.value.songs.size)

        // Default Title A-Z
        assertEquals("Aquatic Ambience", viewModel.uiState.value.songs.first().title)

        // Albums & Artists grouping
        assertEquals(2, viewModel.uiState.value.albums.size)
        assertEquals(2, viewModel.uiState.value.artists.size)
        val koji = viewModel.uiState.value.artists.first { it.name == "Koji Kondo" }
        assertEquals(2, koji.songCount)
        assertEquals(1, koji.albumCount)

        // Sort options persisted in SortPreferencesRepository
        viewModel.onSortOptionChange(SortOption.TITLE_DESC)
        assertEquals("Zelda Lullaby", viewModel.uiState.value.songs.first().title)

        viewModel.onSortOptionChange(SortOption.DATE_ADDED)
        assertEquals("Aquatic Ambience", viewModel.uiState.value.songs.first().title)

        viewModel.onSortOptionChange(SortOption.DURATION)
        assertEquals("Aquatic Ambience", viewModel.uiState.value.songs.first().title)

        // Play, Play Next, Add to Queue
        val firstSong = viewModel.uiState.value.songs[0]
        val thirdSong = viewModel.uiState.value.songs[2]
        viewModel.onSongClick(firstSong, listOf(firstSong))
        viewModel.onAddToQueue(thirdSong)
        assertEquals(2, viewModel.playerState.value.queue.size)
        assertEquals(thirdSong.id, viewModel.playerState.value.queue[1].id)

        val secondSong = viewModel.uiState.value.songs[1]
        viewModel.onPlayNext(secondSong)
        assertEquals(3, viewModel.playerState.value.queue.size)
        assertEquals(secondSong.id, viewModel.playerState.value.queue[1].id)

        // Shuffle All plays all library songs
        viewModel.onShuffleAll()
        assertEquals(3, viewModel.playerState.value.queue.size)

        // Search with 200ms debounce
        viewModel.onSearchQueryChange("Zelda")
        advanceTimeBy(250L)
        assertEquals(1, viewModel.uiState.value.songs.size)
        assertTrue(viewModel.uiState.value.songs.first().title.contains("Zelda"))

        viewModel.onCloseSearch()
        assertEquals(3, viewModel.uiState.value.songs.size)

        // Previous track and seekTo delegate cleanly to PlayerController
        viewModel.onPlayAll(sampleSongs)
        viewModel.onNextTrack()
        val secondId = viewModel.playerState.value.currentSong?.id
        viewModel.onSeekTo(45_000L)
        assertEquals(45_000L, viewModel.playerState.value.positionMs)
        viewModel.onPreviousTrack()
        assertEquals(sampleSongs.first().id, viewModel.playerState.value.currentSong?.id)
        assertTrue(secondId != viewModel.playerState.value.currentSong?.id)

        // Shuffle & Repeat cycling via ViewModel
        viewModel.onToggleShuffle()
        assertTrue(viewModel.playerState.value.shuffleEnabled)
        viewModel.onCycleRepeatMode()
        assertEquals(RepeatMode.ALL, viewModel.playerState.value.repeatMode)
        viewModel.onCycleRepeatMode()
        assertEquals(RepeatMode.ONE, viewModel.playerState.value.repeatMode)
        viewModel.onCycleRepeatMode()
        assertEquals(RepeatMode.OFF, viewModel.playerState.value.repeatMode)

        // Move, remove, and restore queue items
        viewModel.onPlayAll(sampleSongs)
        viewModel.onMoveQueueItem(0, 2)
        assertEquals(sampleSongs[0].id, viewModel.playerState.value.queue[2].id)
        val removed = viewModel.onRemoveQueueItem(sampleSongs[1].id)
        assertEquals(2, viewModel.playerState.value.queue.size)
        if (removed != null) {
            viewModel.onRestoreQueueItem(removed)
        }
        assertEquals(3, viewModel.playerState.value.queue.size)

        // Favorites toggling, filtering, playbackSource, sleep timer, and audio output
        var likedResult = false
        viewModel.onToggleFavorite(sampleSongs[1]) { likedResult = it }
        assertTrue(likedResult)
        assertEquals(1, viewModel.uiState.value.likedCount)
        assertTrue(sampleSongs[1].id in viewModel.uiState.value.likedSongIds)

        viewModel.onToggleFavoritesFilter(true)
        assertEquals(1, viewModel.uiState.value.songs.size)
        assertEquals(sampleSongs[1].id, viewModel.uiState.value.songs.first().id)

        viewModel.onSongClick(sampleSongs[1])
        assertEquals("Favorites", viewModel.playerState.value.playbackSource)

        viewModel.onToggleFavoritesFilter(false)
        viewModel.onPlayAll(sampleSongs, "Ocarina of Time")
        assertEquals("Ocarina of Time", viewModel.playerState.value.playbackSource)

        viewModel.onSetSleepTimerMinutes(15)
        assertEquals(SleepTimerMode.DURATION, viewModel.playerState.value.sleepTimer.mode)
        assertEquals(15 * 60_000L, viewModel.playerState.value.sleepTimer.remainingMs)
        viewModel.onSetSleepTimerEndOfTrack()
        assertEquals(SleepTimerMode.END_OF_TRACK, viewModel.playerState.value.sleepTimer.mode)
        viewModel.onCancelSleepTimer()
        assertEquals(SleepTimerMode.OFF, viewModel.playerState.value.sleepTimer.mode)

        viewModel.onSelectAudioOutputDevice(42)
        assertEquals(42, viewModel.playerState.value.activeAudioDeviceId)

        viewModel.onClearQueue()
        assertNull(viewModel.playerState.value.currentSong)
        assertTrue(viewModel.playerState.value.shuffleEnabled)

        collectJob.cancel()
    }

    @Test
    fun queueSummaryAndRepeatModeAndExplicitShuffleOrder_workAccurately() {
        assertEquals(RepeatMode.ALL, RepeatMode.OFF.next())
        assertEquals(RepeatMode.ONE, RepeatMode.ALL.next())
        assertEquals(RepeatMode.OFF, RepeatMode.ONE.next())

        val songs = listOf(
            Song(1L, "One", "A", "Alb", 180_000L, null, "u1"),
            Song(2L, "Two", "A", "Alb", 3_600_000L, null, "u2")
        )
        assertEquals("2 songs • 1 hr 3 min", PlayerState.formatQueueSummary(songs))
        assertEquals("1 song • 3 min", PlayerState.formatQueueSummary(listOf(songs.first())))
        assertEquals("0 songs • 0 min", PlayerState.formatQueueSummary(emptyList()))

        val order = ExplicitShuffleOrder(intArrayOf(2, 0, 1))
        assertEquals(3, order.length)
        assertEquals(2, order.firstIndex)
        assertEquals(0, order.getNextIndex(2))
        assertEquals(1, order.getNextIndex(0))
        assertEquals(2, order.getPreviousIndex(0))
        assertEquals(1, order.lastIndex)

        val afterRemove = order.cloneAndRemove(1, 2)
        assertEquals(2, afterRemove.length)
        assertEquals(1, afterRemove.firstIndex)
        assertEquals(0, afterRemove.getNextIndex(1))
    }

    @Test
    fun nowPlayingPalette_fallsBackWhenMissingAndEnsuresContrast() {
        val fallbackAccent = Color(0xFF1DB954)
        val fallbackBg = Color(0xFF000000)

        val fallbackPalette = deriveNowPlayingPalette(
            extractedAccent = null,
            fallbackBackground = fallbackBg,
            fallbackAccent = fallbackAccent
        )
        assertEquals(fallbackAccent, fallbackPalette.accent)
        assertEquals(fallbackBg, fallbackPalette.backgroundTop)
        assertEquals(fallbackBg, fallbackPalette.backgroundBottom)

        // Very dark grey should fall back to readable theme accent
        val darkMuddy = Color(0xFF050608)
        assertEquals(fallbackAccent, ensureReadableAccent(darkMuddy, fallbackAccent))

        // Contrasting foreground switches cleanly between dark and light icons
        assertEquals(Color(0xFF0A0A0A), calculateContrastingOnColor(Color(0xFF1DB954)))
        assertEquals(Color(0xFFFAFAFA), calculateContrastingOnColor(Color(0xFF3A1C71)))

        // Light mode: overly bright neutral falls back and bright colors are darkened for readability
        val lightBg = Color(0xFFFFFFFF)
        val lightFallbackAccent = Color(0xFF15803D)
        val nearWhiteGrey = Color(0xFFF2F3F5)
        assertEquals(
            lightFallbackAccent,
            ensureReadableAccent(nearWhiteGrey, lightFallbackAccent, isDarkTheme = false)
        )

        val brightYellow = Color(0xFFFFEE58)
        val darkenedAccent = ensureReadableAccent(brightYellow, lightFallbackAccent, isDarkTheme = false)
        assertTrue(darkenedAccent.luminance() < brightYellow.luminance())

        val lightPalette = deriveNowPlayingPalette(
            extractedAccent = Color(0xFF1DB954),
            fallbackBackground = lightBg,
            fallbackAccent = lightFallbackAccent,
            isDarkTheme = false
        )
        assertTrue(lightPalette.backgroundTop.luminance() > 0.65f)
        assertEquals(lightBg, lightPalette.backgroundBottom)
    }

    @Test
    fun lrcParser_parsesSyncedMultiTimestampsOffsetAndFindsActiveLine() {
        val raw = """
            [ar:Koji Kondo]
            [offset:500]
            [00:05.00]First line
            [00:10.50][00:25.00]Chorus line
            [00:15.00]Middle verse
        """.trimIndent()

        val parsed = LrcParser.parse(raw, sourceLabel = ".lrc file")
        assertTrue(parsed is SongLyrics.Synced)
        val synced = parsed as SongLyrics.Synced
        assertEquals(4, synced.lines.size)
        // Offset 500ms shifts [00:05.00] -> 4500ms
        assertEquals(4_500L, synced.lines[0].timestampMs)
        assertEquals("First line", synced.lines[0].text)
        assertEquals(10_000L, synced.lines[1].timestampMs)
        assertEquals("Chorus line", synced.lines[1].text)
        assertEquals(14_500L, synced.lines[2].timestampMs)
        assertEquals("Middle verse", synced.lines[2].text)
        assertEquals(24_500L, synced.lines[3].timestampMs)
        assertEquals("Chorus line", synced.lines[3].text)

        assertEquals(-1, LrcParser.findActiveLineIndex(synced.lines, 1_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(synced.lines, 4_500L))
        assertEquals(1, LrcParser.findActiveLineIndex(synced.lines, 12_000L))
        assertEquals(3, LrcParser.findActiveLineIndex(synced.lines, 30_000L))
    }

    @Test
    fun lrcParser_fallsBackToPlainTextAndHandlesBlank() {
        val plain = LrcParser.parse("Line one\nLine two", sourceLabel = "Embedded tag")
        assertTrue(plain is SongLyrics.Plain)
        assertEquals("Line one\nLine two", (plain as SongLyrics.Plain).text)

        assertEquals(SongLyrics.None, LrcParser.parse("   \n  ", sourceLabel = ".lrc file"))
    }

    @Test
    fun localLyricsLoader_parsesId3v2FlacAndMp4EmbeddedLyrics() {
        // ID3v2.3 USLT frame
        val usltPayload = byteArrayOf(3) + // UTF-8
            "eng".toByteArray(StandardCharsets.US_ASCII) +
            byteArrayOf(0) + // empty descriptor
            "Hello from ID3".toByteArray(StandardCharsets.UTF_8)
        val id3Frame = "USLT".toByteArray(StandardCharsets.US_ASCII) +
            bigEndianBytes(usltPayload.size) +
            byteArrayOf(0, 0) +
            usltPayload
        val id3Tag = "ID3".toByteArray(StandardCharsets.US_ASCII) +
            byteArrayOf(3, 0, 0) +
            syncSafeBytes(id3Frame.size) +
            id3Frame
        assertEquals("Hello from ID3", LocalLyricsLoader.parseId3v2Lyrics(id3Tag))

        // FLAC Vorbis comment block (type 4 + isLast 0x80 => 0x84)
        val vendor = "VGM".toByteArray(StandardCharsets.US_ASCII)
        val comment = "LYRICS=Hello from FLAC".toByteArray(StandardCharsets.UTF_8)
        val vorbisBlock = ByteArrayOutputStream().apply {
            write(littleEndianBytes(vendor.size))
            write(vendor)
            write(littleEndianBytes(1))
            write(littleEndianBytes(comment.size))
            write(comment)
        }.toByteArray()
        val flacHeader = "fLaC".toByteArray(StandardCharsets.US_ASCII) +
            byteArrayOf(
                0x84.toByte(),
                ((vorbisBlock.size shr 16) and 0xFF).toByte(),
                ((vorbisBlock.size shr 8) and 0xFF).toByte(),
                (vorbisBlock.size and 0xFF).toByte()
            ) + vorbisBlock
        assertEquals("Hello from FLAC", LocalLyricsLoader.parseFlacLyrics(flacHeader))

        // MP4 ©lyr + data atom
        val lyricBytes = "Hello from MP4".toByteArray(StandardCharsets.UTF_8)
        val dataSize = 16 + lyricBytes.size
        val mp4Bytes = ByteArrayOutputStream().apply {
            write(bigEndianBytes(8 + dataSize))
            write(byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte()))
            write(bigEndianBytes(dataSize))
            write("data".toByteArray(StandardCharsets.US_ASCII))
            write(ByteArray(8))
            write(lyricBytes)
        }.toByteArray()
        assertEquals("Hello from MP4", LocalLyricsLoader.parseMp4Lyrics(mp4Bytes))
    }

    @Test
    fun sleepTimerStateAndAudioOutputHelper_behaveAccurately() {
        assertNull(SleepTimerState().formatBadge())
        assertEquals("1T", SleepTimerState(SleepTimerMode.END_OF_TRACK).formatBadge())
        assertEquals(
            "15m",
            SleepTimerState(SleepTimerMode.DURATION, remainingMs = 900_000L, totalDurationMs = 900_000L).formatBadge()
        )
        assertEquals(
            "65:00 remaining",
            SleepTimerState(SleepTimerMode.DURATION, remainingMs = 3_900_000L, totalDurationMs = 3_900_000L)
                .formatDetailedRemaining()
        )

        assertEquals(
            AudioOutputCategory.SPEAKER,
            AudioOutputHelper.categorizeDeviceType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        )
        assertEquals(
            AudioOutputCategory.WIRED,
            AudioOutputHelper.categorizeDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)
        )
        assertEquals(
            AudioOutputCategory.BLUETOOTH,
            AudioOutputHelper.categorizeDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        )
        assertNull(AudioOutputHelper.categorizeDeviceType(AudioDeviceInfo.TYPE_TELEPHONY))
    }

    @Test
    fun folderBlacklistHelpers_matchExactAndSubfolders() {
        val extracted = MediaStoreAudioScanner.extractFolderPath(
            dataPath = "/storage/emulated/0/WhatsApp/Media/WhatsApp Audio/clip.opus",
            relativePath = null
        )
        assertEquals("/storage/emulated/0/WhatsApp/Media/WhatsApp Audio", extracted)
        assertEquals("WhatsApp Audio", MediaStoreAudioScanner.formatFolderDisplayName(extracted!!))

        val excluded = setOf("/storage/emulated/0/WhatsApp/Media/WhatsApp Audio")
        assertTrue(MediaStoreAudioScanner.isFolderExcluded(extracted, excluded))
        assertTrue(
            MediaStoreAudioScanner.isFolderExcluded(
                "/storage/emulated/0/whatsapp/media/whatsapp audio/sent",
                excluded
            )
        )
        assertTrue(
            !MediaStoreAudioScanner.isFolderExcluded(
                "/storage/emulated/0/Music/OST",
                excluded
            )
        )
    }

    @Test
    fun libraryViewModel_updatesSettingsAndPlaysRecentRecord() = runTest {
        val sampleSong = Song(
            id = 88L,
            title = "Chrono Theme",
            artist = "Yasunori Mitsuda",
            album = "Chrono Trigger",
            durationMs = 195_000L,
            albumArtUri = null,
            contentUri = "content://media/external/audio/media/88"
        )
        val fakeSongRepo = object : SongRepository {
            private val flow = MutableStateFlow(listOf(sampleSong))
            override fun observeSongs(): Flow<List<Song>> = flow
            override suspend fun getCachedSongCount(): Int = 1
            override suspend fun rescanDeviceAudio(): Result<Int> = Result.success(1)
        }
        val fakePlayer = FakePlayerController()
        val fakeSort = FakeSortPreferencesRepository()

        val settingsState = MutableStateFlow(AppSettings())
        val fakeSettingsRepo = object : SettingsPreferencesRepository {
            override val settings: Flow<AppSettings> = settingsState
            override suspend fun getSettings(): AppSettings = settingsState.value
            override suspend fun setDisplayName(name: String) {
                settingsState.update { it.copy(displayName = name) }
            }
            override suspend fun setAvatarAccentIndex(index: Int) {
                settingsState.update { it.copy(avatarAccentIndex = index) }
            }
            override suspend fun setGaplessPlayback(enabled: Boolean) {
                settingsState.update { it.copy(gaplessPlayback = enabled) }
            }
            override suspend fun setCrossfadeSeconds(seconds: Int) {
                settingsState.update { it.copy(crossfadeSeconds = seconds) }
            }
            override suspend fun setAutoplaySimilarTracks(enabled: Boolean) {
                settingsState.update { it.copy(autoplaySimilarTracks = enabled) }
            }
            override suspend fun setAudioFocusAndHeadset(enabled: Boolean) {
                settingsState.update { it.copy(audioFocusAndHeadset = enabled) }
            }
            override suspend fun setPlaybackSpeed(speed: Float) {
                settingsState.update { it.copy(playbackSpeed = speed) }
            }
            override suspend fun setMinTrackDurationSeconds(seconds: Int) {
                settingsState.update { it.copy(minTrackDurationSeconds = seconds) }
            }
            override suspend fun setExcludedFolders(folders: Set<String>) {
                settingsState.update { it.copy(excludedFolders = folders) }
            }
            override suspend fun toggleExcludedFolder(folderPath: String) = Unit
            override suspend fun setBlurIntensity(intensity: BlurIntensity) {
                settingsState.update { it.copy(blurIntensity = intensity) }
            }
            override suspend fun setDynamicAlbumArtColors(enabled: Boolean) {
                settingsState.update { it.copy(dynamicAlbumArtColors = enabled) }
            }
            override suspend fun setKeepScreenOnNowPlaying(enabled: Boolean) {
                settingsState.update { it.copy(keepScreenOnNowPlaying = enabled) }
            }
            override suspend fun setPrivateSession(enabled: Boolean) {
                settingsState.update { it.copy(privateSession = enabled) }
            }
            override suspend fun setThemeMode(mode: AppThemeMode) {
                settingsState.update { it.copy(themeMode = mode) }
            }
            override suspend fun setDynamicSystemColors(enabled: Boolean) {
                settingsState.update { it.copy(dynamicSystemColors = enabled) }
            }
            override suspend fun setEqualizerEnabled(enabled: Boolean) {
                settingsState.update { it.copy(equalizerEnabled = enabled) }
            }
            override suspend fun setEqualizerPreset(preset: EqualizerPresetOption) {
                settingsState.update { it.copy(equalizerPreset = preset, equalizerBandsMb = preset.bandLevelsMb) }
            }
            override suspend fun setEqualizerBandLevel(bandIndex: Int, levelMb: Int) = Unit
            override suspend fun setBassBoostStrength(strength: Int) {
                settingsState.update { it.copy(bassBoostStrength = strength) }
            }
        }

        val recentFlow = MutableStateFlow(
            listOf(
                RecentPlayRecord(
                    historyId = 1L,
                    songId = sampleSong.id,
                    title = sampleSong.title,
                    artist = sampleSong.artist,
                    album = sampleSong.album,
                    albumArtUri = null,
                    contentUri = sampleSong.contentUri,
                    durationMs = sampleSong.durationMs,
                    playedAtMs = 5_000L
                )
            )
        )
        var cleared = false
        val fakeHistoryRepo = object : ListeningHistoryRepository {
            override fun observeRecentPlays(limit: Int): Flow<List<RecentPlayRecord>> = recentFlow
            override fun observeListeningStats(librarySongsCountFlow: Flow<Int>): Flow<ListeningStats> =
                MutableStateFlow(
                    ListeningStats(
                        totalTracksInLibrary = 1,
                        totalListeningMs = 120_000L,
                        totalPlays = 2,
                        mostPlayedSongs = listOf(
                            MostPlayedSongStat(88L, "Chrono Theme", "Yasunori Mitsuda", "Chrono Trigger", null, 2, 120_000L)
                        )
                    )
                )
            override suspend fun clearAllHistoryAndStats() {
                cleared = true
                recentFlow.value = emptyList()
            }
        }

        val viewModel = LibraryViewModel(
            songRepository = fakeSongRepo,
            sortPreferencesRepository = fakeSort,
            playerController = fakePlayer,
            settingsPreferencesRepository = fakeSettingsRepo,
            listeningHistoryRepository = fakeHistoryRepo,
            initialPermissionGranted = true
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        assertEquals(AppThemeMode.SYSTEM, viewModel.uiState.value.settings.themeMode)

        viewModel.onUpdateDisplayName("Retro Gamer")
        viewModel.onSetCrossfadeSeconds(6)
        viewModel.onSetPrivateSession(true)
        viewModel.onSetThemeMode(AppThemeMode.LIGHT)
        viewModel.onSetDynamicSystemColors(true)
        viewModel.onSetBlurIntensity(BlurIntensity.HIGH)
        viewModel.onSetEqualizerEnabled(true)
        viewModel.onSelectEqualizerPreset(EqualizerPresetOption.VGM_ARCADE)

        assertEquals("Retro Gamer", viewModel.uiState.value.settings.displayName)
        assertEquals(6, viewModel.uiState.value.settings.crossfadeSeconds)
        assertTrue(viewModel.uiState.value.settings.privateSession)
        assertEquals(AppThemeMode.LIGHT, viewModel.uiState.value.settings.themeMode)
        assertTrue(viewModel.uiState.value.settings.dynamicSystemColors)
        assertEquals(BlurIntensity.HIGH, viewModel.uiState.value.settings.blurIntensity)
        assertTrue(viewModel.uiState.value.settings.equalizerEnabled)
        assertEquals(EqualizerPresetOption.VGM_ARCADE, viewModel.uiState.value.settings.equalizerPreset)

        viewModel.onPlayRecentRecord(recentFlow.value.first())
        assertEquals(sampleSong.id, viewModel.playerState.value.currentSong?.id)
        assertEquals("Recents", viewModel.playerState.value.playbackSource)

        viewModel.onClearListeningHistoryAndStats()
        assertTrue(cleared)
        assertTrue(viewModel.uiState.value.recentPlays.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun libraryViewModel_gatesInitialLoadUntilRoomEmissionAndScanComplete() = runTest {
        val scanGate = CompletableDeferred<Unit>()
        val roomSongsFlow = MutableStateFlow<List<Song>>(emptyList())

        val slowScanRepo = object : SongRepository {
            override fun observeSongs(): Flow<List<Song>> = roomSongsFlow
            override suspend fun getCachedSongCount(): Int = roomSongsFlow.value.size
            override suspend fun rescanDeviceAudio(): Result<Int> {
                scanGate.await()
                return Result.success(roomSongsFlow.value.size)
            }
        }

        val viewModel = LibraryViewModel(
            songRepository = slowScanRepo,
            sortPreferencesRepository = FakeSortPreferencesRepository(),
            playerController = FakePlayerController(),
            initialPermissionGranted = true
        )

        // Initially false before collection / scan completion
        assertFalse(viewModel.hasCompletedInitialLoad.value)
        assertFalse(viewModel.uiState.value.hasCompletedInitialLoad)

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        // Room emitted emptyList(), but rescanDeviceAudio() has not finished yet -> MUST stay false
        assertFalse(viewModel.uiState.value.hasCompletedInitialLoad)
        assertFalse(viewModel.hasCompletedInitialLoad.value)

        // Once initial scan completes (even with 0 songs), hasCompletedInitialLoad becomes true
        scanGate.complete(Unit)
        assertTrue(viewModel.uiState.value.hasCompletedInitialLoad)
        assertTrue(viewModel.hasCompletedInitialLoad.value)
        assertTrue(viewModel.uiState.value.hasCompletedInitialScan)
        assertTrue(viewModel.uiState.value.songs.isEmpty())

        collectJob.cancel()
    }

    @Test
    fun libraryViewModel_rationaleColdStartCompletesLoadThenGatesPostPermissionScan() = runTest {
        val postPermissionScanGate = CompletableDeferred<Unit>()
        val roomSongsFlow = MutableStateFlow<List<Song>>(emptyList())

        val repo = object : SongRepository {
            override fun observeSongs(): Flow<List<Song>> = roomSongsFlow
            override suspend fun getCachedSongCount(): Int = roomSongsFlow.value.size
            override suspend fun rescanDeviceAudio(): Result<Int> {
                postPermissionScanGate.await()
                return Result.success(0)
            }
        }

        val viewModel = LibraryViewModel(
            songRepository = repo,
            sortPreferencesRepository = FakeSortPreferencesRepository(),
            playerController = FakePlayerController(),
            initialPermissionGranted = false
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        // Permission rationale cold start should not block splash once Room emits
        assertEquals(PermissionState.RATIONALE, viewModel.uiState.value.permissionState)
        assertTrue(viewModel.uiState.value.hasCompletedInitialLoad)

        // Granting permission starts initial scan -> hasCompletedInitialLoad drops to false until scan completes
        viewModel.onPermissionResult(true)
        assertEquals(PermissionState.GRANTED, viewModel.uiState.value.permissionState)
        assertFalse(viewModel.uiState.value.hasCompletedInitialLoad)

        postPermissionScanGate.complete(Unit)
        assertTrue(viewModel.uiState.value.hasCompletedInitialLoad)

        collectJob.cancel()
    }

    @Test
    fun buildQuickAccessSongs_mergesRecentsAndTopPlayedDeduplicatedUpToEight() {
        val allSongs = (1L..12L).map { id ->
            Song(
                id = id,
                title = "Track $id",
                artist = "Composer $id",
                album = "OST $id",
                durationMs = 180_000L,
                albumArtUri = null,
                contentUri = "content://audio/$id"
            )
        }

        // Empty history & stats -> empty quick access (grid hidden)
        assertTrue(buildQuickAccessSongs(emptyList(), emptyList(), allSongs).isEmpty())

        val recents = listOf(3L, 1L, 3L, 5L).mapIndexed { idx, id ->
            RecentPlayRecord(
                historyId = idx.toLong() + 1L,
                songId = id,
                title = "Track $id",
                artist = "Composer $id",
                album = "OST $id",
                albumArtUri = null,
                contentUri = "content://audio/$id",
                durationMs = 180_000L,
                playedAtMs = 10_000L - idx
            )
        }

        val topPlayed = (1L..10L).map { id ->
            MostPlayedSongStat(
                songId = id,
                title = "Track $id",
                artist = "Composer $id",
                album = "OST $id",
                albumArtUri = null,
                playCount = (20 - id).toInt(),
                totalListenedMs = 500_000L
            )
        }

        val quickAccess = buildQuickAccessSongs(recents, topPlayed, allSongs, maxItems = 8)
        assertEquals(8, quickAccess.size)
        assertEquals(listOf(3L, 1L, 5L, 2L, 4L, 6L, 7L, 8L), quickAccess.map { it.id })
    }

    @Test
    fun playbackQueueManager_handlesMoveRemoveRestoreInLinearAndShuffleModes() = runTest {
        val noOpDao = object : QueueDao {
            override suspend fun getSavedQueueItems(): List<QueueItemEntity> = emptyList()
            override suspend fun getSnapshot(): PlaybackSnapshotEntity? = null
            override suspend fun clearQueueItems() = Unit
            override suspend fun insertQueueItems(items: List<QueueItemEntity>) = Unit
            override suspend fun upsertSnapshot(snapshot: PlaybackSnapshotEntity) = Unit
            override suspend fun clearSnapshot() = Unit
        }
        val manager = PlaybackQueueManager(backgroundScope, noOpDao)
        val tracks = listOf(
            Song(1L, "Track 1", "A", "Alb", 120_000L, null, "u1"),
            Song(2L, "Track 2", "A", "Alb", 120_000L, null, "u2"),
            Song(3L, "Track 3", "A", "Alb", 120_000L, null, "u3")
        )
        manager.replaceAll(tracks)
        assertEquals(3, manager.size)

        // Linear move: move index 0 -> 2
        val movedOps = mutableListOf<Pair<Int, Int>>()
        val linearShuffleOrder = manager.moveItem(
            fromOrderedIndex = 0,
            toOrderedIndex = 2,
            preOrder = listOf(0, 1, 2),
            shuffleEnabled = false,
            onMoveMediaItem = { from, to -> movedOps.add(from to to) }
        )
        assertNull(linearShuffleOrder)
        assertEquals(listOf(0 to 2), movedOps)
        assertEquals(listOf(2L, 3L, 1L), manager.entries.map { it.song.id })

        // Shuffle remove & restore preserving order
        manager.replaceAll(tracks)
        val shufflePreOrder = listOf(2, 0, 1) // Track 3, Track 1, Track 2
        val track1QueueId = manager.entries[0].queueId
        val removalPlan = manager.removeItem(
            queueId = track1QueueId,
            preOrder = shufflePreOrder,
            currentRawIdx = 2,
            currentPositionMs = 10_000L,
            shuffleEnabled = true
        )!!
        assertEquals(1, removalPlan.removedItem.orderedIndex)
        assertFalse(removalPlan.removedItem.wasCurrent)
        assertEquals(2, manager.size)
        val afterRemoveOrder = removalPlan.updatedShuffleOrder!!.toList()
        assertEquals(listOf(3L, 2L), afterRemoveOrder.map { manager.entries[it].song.id })

        // Restore removed item back to orderedIndex = 1
        val restoredShuffleOrder = manager.restoreItem(
            removed = removalPlan.removedItem,
            preOrder = afterRemoveOrder,
            shuffleEnabled = true,
            onInsertLinearMediaItem = { _, _ -> },
            onAppendShuffledMediaItem = { _ -> }
        )!!
        assertEquals(listOf(3L, 1L, 2L), restoredShuffleOrder.map { manager.entries[it].song.id })
    }

    @Test
    fun miniPlayerColorAndSearchHistory_behaveCorrectly() = runTest {
        assertEquals(MiniPlayerFallbackColor, deriveMiniPlayerColor(null))
        val brightTint = deriveMiniPlayerColor(Color(0xFFFFFFFF))
        assertTrue(brightTint.luminance() <= 0.25f)

        val songs = listOf(
            Song(1L, "Chrono Trigger", "Mitsuda", "OST", 150_000L, null, "u1"),
            Song(2L, "Secret of the Forest", "Mitsuda", "OST", 180_000L, null, "u2")
        )
        val repo = object : SongRepository {
            private val flow = MutableStateFlow(songs)
            override fun observeSongs(): Flow<List<Song>> = flow
            override suspend fun getCachedSongCount(): Int = songs.size
            override suspend fun rescanDeviceAudio(): Result<Int> = Result.success(songs.size)
        }
        val viewModel = LibraryViewModel(
            songRepository = repo,
            sortPreferencesRepository = FakeSortPreferencesRepository(),
            playerController = FakePlayerController(),
            initialPermissionGranted = true
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        // Even with Favorites filter enabled, searchSongs still matches full library
        viewModel.onToggleFavoritesFilter(true)
        viewModel.onSearchQueryChange("Forest")
        advanceTimeBy(250L)
        assertTrue(viewModel.uiState.value.songs.isEmpty())
        assertEquals(1, viewModel.uiState.value.searchSongs.size)
        assertEquals("Secret of the Forest", viewModel.uiState.value.searchSongs.first().title)

        // Recent searches deduplicate case-insensitively and clear cleanly
        viewModel.onCommitRecentSearch("Chrono")
        viewModel.onCommitRecentSearch("Forest")
        viewModel.onCommitRecentSearch("chrono")
        assertEquals(listOf("chrono", "Forest"), viewModel.uiState.value.recentSearches)

        viewModel.onRemoveRecentSearch("Forest")
        assertEquals(listOf("chrono"), viewModel.uiState.value.recentSearches)

        viewModel.onClearRecentSearches()
        assertTrue(viewModel.uiState.value.recentSearches.isEmpty())

        job.cancel()
    }

    @Test
    fun playlistModel_computesDistinctCollageArtUrisCountAndDuration() {
        val songs = listOf(
            Song(1L, "T1", "A", "Alb1", 60_000L, "art://1", "u1"),
            Song(2L, "T2", "A", "Alb1", 65_000L, "art://1", "u2"),
            Song(3L, "T3", "A", "Alb2", 70_000L, null, "u3"),
            Song(4L, "T4", "A", "Alb3", 75_000L, "", "u4"),
            Song(5L, "T5", "A", "Alb4", 80_000L, "art://2", "u5"),
            Song(6L, "T6", "A", "Alb5", 90_000L, "art://3", "u6"),
            Song(7L, "T7", "A", "Alb6", 100_000L, "art://4", "u7"),
            Song(8L, "T8", "A", "Alb7", 110_000L, "art://5", "u8")
        )
        val playlist = Playlist(id = 9L, name = "Arcade Mix", createdAt = 1_000L, songs = songs)

        assertEquals(8, playlist.songCount)
        assertEquals(650_000L, playlist.totalDurationMs)
        assertEquals("10:50", playlist.formattedTotalDuration)
        assertEquals(listOf("art://1", "art://2", "art://3", "art://4"), playlist.collageArtUris)
    }

    @Test
    fun libraryViewModel_playlistCrudDuplicateGuardReorderRemoveRestoreAndPlayback() = runTest {
        val s1 = Song(1L, "Track 1", "Koji", "Mario", 120_000L, "art://1", "u1")
        val s2 = Song(2L, "Track 2", "David", "DKC", 180_000L, "art://2", "u2")
        val s3 = Song(3L, "Track 3", "Yasunori", "Chrono", 240_000L, "art://3", "u3")
        val songRepo = object : SongRepository {
            private val flow = MutableStateFlow(listOf(s1, s2, s3))
            override fun observeSongs(): Flow<List<Song>> = flow
            override suspend fun getCachedSongCount(): Int = 3
            override suspend fun rescanDeviceAudio(): Result<Int> = Result.success(3)
        }
        val fakePlayer = FakePlayerController()
        val viewModel = LibraryViewModel(
            songRepository = songRepo,
            sortPreferencesRepository = FakeSortPreferencesRepository(),
            playerController = fakePlayer,
            initialPermissionGranted = true
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        // Blank name ignored, valid name trimmed, duplicate names allowed
        viewModel.onCreatePlaylist("   ")
        assertTrue(viewModel.uiState.value.playlists.isEmpty())

        viewModel.onCreatePlaylist("  Boss Themes  ")
        viewModel.onCreatePlaylist("Boss Themes")
        assertEquals(2, viewModel.uiState.value.playlists.size)
        assertEquals(listOf("Boss Themes", "Boss Themes"), viewModel.uiState.value.playlists.map { it.name })

        val targetId = viewModel.uiState.value.playlists.first().id
        viewModel.onRenamePlaylist(targetId, "  Final Boss  ")
        assertEquals("Final Boss", viewModel.uiState.value.findPlaylistById(targetId)?.name)

        // Add songs & prevent duplicates with friendly message
        viewModel.onAddSongToPlaylist(targetId, s1)
        assertEquals("Added to Final Boss", viewModel.uiState.value.statusSnackbarMessage)
        viewModel.onAddSongToPlaylist(targetId, s1)
        assertEquals("Already in Final Boss", viewModel.uiState.value.statusSnackbarMessage)

        viewModel.onAddSongToPlaylist(targetId, s2)
        viewModel.onAddSongToPlaylist(targetId, s3)
        assertEquals(listOf(1L, 2L, 3L), viewModel.uiState.value.findPlaylistById(targetId)?.songs?.map { it.id })

        // Reorder songs
        viewModel.onReorderPlaylistSongs(targetId, listOf(3L, 1L, 2L))
        assertEquals(listOf(3L, 1L, 2L), viewModel.uiState.value.findPlaylistById(targetId)?.songs?.map { it.id })

        // Remove & restore at original position
        val removed = viewModel.removeSongFromPlaylist(targetId, s1)!!
        assertEquals(1, removed.originalPosition)
        assertEquals(listOf(3L, 2L), viewModel.uiState.value.findPlaylistById(targetId)?.songs?.map { it.id })
        viewModel.onRestoreSongToPlaylist(removed)
        assertEquals(listOf(3L, 1L, 2L), viewModel.uiState.value.findPlaylistById(targetId)?.songs?.map { it.id })

        // Playback sets queue and playbackSource = playlist.name
        val activePlaylist = viewModel.uiState.value.findPlaylistById(targetId)!!
        viewModel.onPlayPlaylist(activePlaylist, shuffle = false)
        assertEquals(listOf(3L, 1L, 2L), viewModel.playerState.value.queue.map { it.id })
        assertEquals("Final Boss", viewModel.playerState.value.playbackSource)

        // Create playlist & add song shortcut
        viewModel.onCreatePlaylistAndAddSong("  Quick Mix  ", s2)
        assertEquals("Added to Quick Mix", viewModel.uiState.value.statusSnackbarMessage)
        assertEquals(listOf(2L), viewModel.uiState.value.playlists.first().songs.map { it.id })

        // Delete playlist
        viewModel.onDeletePlaylist(activePlaylist)
        assertNull(viewModel.uiState.value.findPlaylistById(targetId))

        job.cancel()
    }

    @Test
    fun libraryViewModel_runtimePermissionRevocationRevertsToRationaleAndRescanReconcilesQueue() = runTest {
        val songsFlow = MutableStateFlow(
            listOf(
                Song(1L, "Track 1", "A", "Alb", 120_000L, null, "u1"),
                Song(2L, "Track 2", "B", "Alb", 180_000L, null, "u2")
            )
        )
        val songRepo = object : SongRepository {
            override fun observeSongs(): Flow<List<Song>> = songsFlow
            override suspend fun getCachedSongCount(): Int = songsFlow.value.size
            override suspend fun rescanDeviceAudio(): Result<Int> {
                songsFlow.value = listOf(songsFlow.value.first())
                return Result.success(1)
            }
        }
        val fakePlayer = FakePlayerController()
        val viewModel = LibraryViewModel(
            songRepository = songRepo,
            sortPreferencesRepository = FakeSortPreferencesRepository(),
            playerController = fakePlayer,
            initialPermissionGranted = true
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        // Initial rescan completes and reconciles valid song IDs with PlayerController
        assertEquals(PermissionState.GRANTED, viewModel.uiState.value.permissionState)
        assertTrue(fakePlayer.reconciledSongIdSets.isNotEmpty())
        assertEquals(setOf(1L), fakePlayer.reconciledSongIdSets.last())

        // Simulate user revoking audio permission in system settings
        viewModel.onSearchQueryChange("Track")
        viewModel.syncPermissionStatus(isGranted = false)
        assertEquals(PermissionState.RATIONALE, viewModel.uiState.value.permissionState)
        assertEquals("", viewModel.uiState.value.searchQuery)
        assertFalse(viewModel.uiState.value.isRefreshing)

        job.cancel()
    }

    @Test
    fun libraryViewModel_songDeleteCleansLibraryAlbumsArtistsQueueAndHandlesFailure() = runTest {
        val soloSong = Song(10L, "Solo Boss", "Unique Artist", "Unique Album", 140_000L, null, "content://audio/10")
        val keptSong = Song(20L, "Overworld", "Kept Artist", "Kept Album", 180_000L, null, "content://audio/20")
        val songsFlow = MutableStateFlow(listOf(soloSong, keptSong))
        val purgedIds = mutableListOf<Long>()

        val songRepo = object : SongRepository {
            override fun observeSongs(): Flow<List<Song>> = songsFlow
            override suspend fun getCachedSongCount(): Int = songsFlow.value.size
            override suspend fun rescanDeviceAudio(): Result<Int> = Result.success(songsFlow.value.size)
            override suspend fun purgeDeletedSong(songId: Long) {
                purgedIds.add(songId)
                songsFlow.value = songsFlow.value.filterNot { it.id == songId }
            }
        }
        val fakePlayer = FakePlayerController()
        val viewModel = LibraryViewModel(
            songRepository = songRepo,
            sortPreferencesRepository = FakeSortPreferencesRepository(),
            playerController = fakePlayer,
            initialPermissionGranted = true
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        viewModel.onSongClick(soloSong, listOf(soloSong, keptSong))
        viewModel.onShowSongInfo(soloSong)

        // Cancelled / failed delete changes nothing and shows "Could not delete"
        viewModel.onSongDeleteFailed()
        assertEquals("Could not delete", viewModel.uiState.value.statusSnackbarMessage)
        assertEquals(2, viewModel.uiState.value.songs.size)
        assertEquals(2, viewModel.uiState.value.albums.size)
        assertEquals(2, viewModel.uiState.value.artists.size)
        assertEquals(soloSong.id, viewModel.playerState.value.currentSong?.id)

        // Confirmed delete removes song from repo, queue (skipping to next), drops empty album/artist, shows "Song deleted"
        viewModel.onSongDeletedFromDevice(soloSong)
        assertEquals(listOf(10L), purgedIds)
        assertEquals(listOf(10L), fakePlayer.permanentlyRemovedSongIds)
        assertEquals(listOf(20L), viewModel.uiState.value.songs.map { it.id })
        assertEquals(listOf("Kept Album"), viewModel.uiState.value.albums.map { it.name })
        assertEquals(listOf("Kept Artist"), viewModel.uiState.value.artists.map { it.name })
        assertEquals(keptSong.id, viewModel.playerState.value.currentSong?.id)
        assertNull(viewModel.uiState.value.songForInfoDialog)
        assertEquals("Song deleted", viewModel.uiState.value.statusSnackbarMessage)

        // Deleting the last remaining song stops playback cleanly
        viewModel.onSongDeletedFromDevice(keptSong)
        assertNull(viewModel.playerState.value.currentSong)
        assertTrue(viewModel.uiState.value.songs.isEmpty())
        assertTrue(viewModel.uiState.value.albums.isEmpty())
        assertTrue(viewModel.uiState.value.artists.isEmpty())

        job.cancel()
    }

    @Test
    fun buildVideoFolders_groupsByFolderFiltersHiddenTracksNewBadgeAndSorts() {
        val v1 = Video(
            id = 1L,
            title = "Zeta Clip",
            displayName = "zeta.mp4",
            durationMs = 90_000L,
            sizeBytes = 50_000_000L,
            width = 1920,
            height = 1080,
            folderName = "Camera",
            folderPath = "DCIM/Camera",
            dateAddedSeconds = 1_700_000_100L,
            contentUri = "content://media/external/video/media/1"
        )
        val v2 = Video(
            id = 2L,
            title = "Alpha Clip",
            displayName = "alpha.mp4",
            durationMs = 30_000L,
            sizeBytes = 10_000_000L,
            width = 1280,
            height = 720,
            folderName = "Camera",
            folderPath = "DCIM/Camera",
            dateAddedSeconds = 1_700_000_500L,
            contentUri = "content://media/external/video/media/2"
        )
        val v3 = Video(
            id = 3L,
            title = "Boss Fight",
            displayName = "boss.mkv",
            durationMs = 300_000L,
            sizeBytes = 200_000_000L,
            width = 3840,
            height = 2160,
            folderName = "Downloads",
            folderPath = "Download",
            dateAddedSeconds = 1_700_000_200L,
            contentUri = "content://media/external/video/media/3"
        )
        val v4 = Video(
            id = 4L,
            title = "Secret",
            displayName = "secret.mp4",
            durationMs = 15_000L,
            sizeBytes = 5_000_000L,
            width = 640,
            height = 360,
            folderName = "HiddenDir",
            folderPath = "Movies/HiddenDir",
            dateAddedSeconds = 1_700_000_900L,
            contentUri = "content://media/external/video/media/4"
        )

        val folders = buildVideoFolders(
            videos = listOf(v1, v2, v3, v4),
            hiddenFolderKeys = setOf("movies/hiddendir"),
            seenVideoIds = setOf(3L),
            sortPreference = VideoSortPreference(VideoSortField.NAME, VideoSortDirection.ASC)
        )

        assertEquals(2, folders.size)
        assertEquals("Camera", folders[0].name)
        assertEquals(2, folders[0].videoCount)
        assertTrue(folders[0].hasNewVideos)
        assertEquals(listOf(2L, 1L), folders[0].videos.map { it.id })

        assertEquals("Downloads", folders[1].name)
        assertEquals(1, folders[1].videoCount)
        assertFalse(folders[1].hasNewVideos)

        // Verify sort by size DESC and duration ASC
        val bySizeDesc = sortVideos(
            listOf(v1, v2, v3),
            VideoSortPreference(VideoSortField.SIZE, VideoSortDirection.DESC)
        )
        assertEquals(listOf(3L, 1L, 2L), bySizeDesc.map { it.id })

        val byDurationAsc = sortVideos(
            listOf(v1, v2, v3),
            VideoSortPreference(VideoSortField.DURATION, VideoSortDirection.ASC)
        )
        assertEquals(listOf(2L, 1L, 3L), byDurationAsc.map { it.id })
    }

    @Test
    fun filterRecentVideos_includesOnlyLastSevenDaysAndHandlesBoundary() {
        val now = 1_700_700_000L
        val sevenDaysSeconds = 7L * 86_400L

        val justAdded = Video(1L, "Today", "today.mp4", 60_000L, 1000L, 1920, 1080, "Cam", "DCIM", now - 3_600L, "u1")
        val exactBoundary = Video(2L, "Boundary", "b.mp4", 60_000L, 1000L, 1920, 1080, "Cam", "DCIM", now - sevenDaysSeconds, "u2")
        val tooOld = Video(3L, "Old", "old.mp4", 60_000L, 1000L, 1920, 1080, "Cam", "DCIM", now - sevenDaysSeconds - 1L, "u3")

        val recent = filterRecentVideos(listOf(justAdded, exactBoundary, tooOld), nowEpochSeconds = now)
        assertEquals(listOf(1L, 2L), recent.map { it.id })
    }

    @Test
    fun videosViewModel_gatesInitialLoadDebouncesSearchSupportsSelectionAndDeleteRename() = runTest {
        val scanGate = CompletableDeferred<Unit>()
        val now = 1_700_700_000L
        val v1 = Video(1L, "Mario Speedrun", "mario.mp4", 120_000L, 20_000_000L, 1920, 1080, "Games", "Movies/Games", now - 100L, "u1", watchedPositionMs = 60_000L)
        val v2 = Video(2L, "Zelda Trailer", "zelda.mp4", 60_000L, 10_000_000L, 1280, 720, "Games", "Movies/Games", now - 900_000L, "u2")
        val videosFlow = MutableStateFlow<List<Video>>(emptyList())
        val prefsFlow = MutableStateFlow(VideoPreferences())

        val fakeVideoRepo = object : VideoRepository {
            override fun observeVideos(): Flow<List<Video>> = videosFlow
            override suspend fun getCachedVideoCount(): Int = videosFlow.value.size
            override suspend fun rescanDeviceVideos(): Int {
                scanGate.await()
                videosFlow.value = listOf(v1, v2)
                return 2
            }
            override suspend fun purgeDeletedVideos(videoIds: List<Long>) {
                videosFlow.value = videosFlow.value.filterNot { it.id in videoIds }
            }
            override suspend fun updateVideoName(videoId: Long, newTitle: String, newDisplayName: String) {
                videosFlow.value = videosFlow.value.map {
                    if (it.id == videoId) it.copy(title = newTitle, displayName = newDisplayName) else it
                }
            }
            override suspend fun saveWatchProgress(videoId: Long, positionMs: Long) = Unit
        }
        val fakePrefsRepo = object : VideoPreferencesRepository {
            override val videoPreferences: Flow<VideoPreferences> = prefsFlow
            override suspend fun setSortPreference(preference: VideoSortPreference) {
                prefsFlow.update { it.copy(sortPreference = preference) }
            }
            override suspend fun hideFolder(folderKey: String) {
                prefsFlow.update { it.copy(hiddenFolderKeys = it.hiddenFolderKeys + folderKey) }
            }
            override suspend fun unhideFolder(folderKey: String) {
                prefsFlow.update { it.copy(hiddenFolderKeys = it.hiddenFolderKeys - folderKey) }
            }
            override suspend fun markVideosSeen(videoIds: Collection<Long>) {
                prefsFlow.update { it.copy(seenVideoIds = it.seenVideoIds + videoIds) }
            }
        }

        val viewModel = VideosViewModel(
            videoRepository = fakeVideoRepo,
            videoPreferencesRepository = fakePrefsRepo,
            nowEpochSecondsProvider = { now }
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect()
        }

        assertEquals(VideoPermissionState.RATIONALE, viewModel.uiState.value.permissionState)
        assertFalse(viewModel.uiState.value.hasCompletedInitialLoad)

        // Opening Videos tab with permission starts scan; hasCompletedInitialLoad stays false until scan completes
        viewModel.onVideosTabOpened(hasPermission = true)
        assertEquals(VideoPermissionState.GRANTED, viewModel.uiState.value.permissionState)
        assertFalse(viewModel.uiState.value.hasCompletedInitialLoad)

        scanGate.complete(Unit)
        assertTrue(viewModel.uiState.value.hasCompletedInitialLoad)
        assertEquals(2, viewModel.uiState.value.visibleVideos.size)
        assertEquals(1, viewModel.uiState.value.recentVideos.size)
        assertEquals(1, viewModel.uiState.value.folders.size)
        assertTrue(viewModel.uiState.value.folders.first().hasNewVideos)
        assertEquals(0.5f, viewModel.uiState.value.visibleVideos.first { it.id == 1L }.watchProgressFraction, 0.01f)

        // Mark folder seen clears NEW badge
        viewModel.onMarkFolderSeen(viewModel.uiState.value.folders.first())
        assertFalse(viewModel.uiState.value.folders.first().hasNewVideos)

        // 200ms debounced title search
        viewModel.onOpenSearch()
        viewModel.onSearchQueryChange("Zelda")
        advanceTimeBy(100L)
        assertEquals(2, viewModel.uiState.value.searchResults.size)
        advanceTimeBy(150L)
        assertEquals(listOf(2L), viewModel.uiState.value.searchResults.map { it.id })
        viewModel.onCloseSearch()

        // Multi-select + rename + delete
        viewModel.onEnterSelectionMode(1L)
        assertTrue(viewModel.uiState.value.isSelectionMode)
        assertEquals(setOf(1L), viewModel.uiState.value.selectedVideoIds)
        viewModel.onSelectAllVideos(viewModel.uiState.value.visibleVideos)
        assertEquals(setOf(1L, 2L), viewModel.uiState.value.selectedVideoIds)
        viewModel.onExitSelectionMode()
        assertFalse(viewModel.uiState.value.isSelectionMode)

        viewModel.onVideoRenamedOnDevice(1L, "Mario 120 Star", "Mario 120 Star.mp4", "Video renamed")
        assertEquals("Mario 120 Star", viewModel.uiState.value.findVideoById(1L)?.title)

        viewModel.onVideosDeletedFromDevice(listOf(2L), "Video deleted")
        assertEquals(listOf(1L), viewModel.uiState.value.visibleVideos.map { it.id })

        job.cancel()
    }

    @Test
    fun videoResumePositionLogic_resumesMidVideoAndRestartsWithinLast3Seconds() {
        val duration = 120_000L

        // Zero or negative restarts from 0
        assertEquals(0L, resolveResumePositionMs(0L, duration))
        assertEquals(0L, resolveResumePositionMs(-5_000L, duration))

        // Mid-video resumes accurately
        assertEquals(42_500L, resolveResumePositionMs(42_500L, duration))

        // Just before the 3-second end threshold still resumes
        assertEquals(116_999L, resolveResumePositionMs(116_999L, duration))

        // Exactly 3 seconds remaining or less restarts from 0
        assertEquals(0L, resolveResumePositionMs(117_000L, duration))
        assertEquals(0L, resolveResumePositionMs(119_500L, duration))
        assertEquals(0L, resolveResumePositionMs(125_000L, duration))

        // Unknown duration preserves positive saved position
        assertEquals(30_000L, resolveResumePositionMs(30_000L, 0L))

        // Persist helper saves mid-video and clears to 0 near the end
        assertEquals(0L, computePositionToPersistMs(0L, duration))
        assertEquals(0L, computePositionToPersistMs(-100L, duration))
        assertEquals(65_000L, computePositionToPersistMs(65_000L, duration))
        assertEquals(0L, computePositionToPersistMs(117_000L, duration))
        assertEquals(0L, computePositionToPersistMs(120_000L, duration))
    }

    @Test
    fun videoRepeatAndNextSelectionLogic_handlesAllModesAndAutoPlayNext() {
        // ORDER mode
        assertEquals(
            1,
            selectNextVideoIndex(
                currentIndex = 0,
                queueSize = 3,
                repeatMode = VideoRepeatMode.ORDER,
                autoPlayNext = true,
                isManualNext = false
            )
        )
        assertNull(
            selectNextVideoIndex(
                currentIndex = 2,
                queueSize = 3,
                repeatMode = VideoRepeatMode.ORDER,
                autoPlayNext = true,
                isManualNext = false
            )
        )
        // ORDER respects autoPlayNext = false on completion, but still advances on manual Next
        assertNull(
            selectNextVideoIndex(
                currentIndex = 0,
                queueSize = 3,
                repeatMode = VideoRepeatMode.ORDER,
                autoPlayNext = false,
                isManualNext = false
            )
        )
        assertEquals(
            1,
            selectNextVideoIndex(
                currentIndex = 0,
                queueSize = 3,
                repeatMode = VideoRepeatMode.ORDER,
                autoPlayNext = false,
                isManualNext = true
            )
        )

        // REPEAT_ONE loops current video even if autoPlayNext is false; manual Next advances and wraps
        assertEquals(
            1,
            selectNextVideoIndex(
                currentIndex = 1,
                queueSize = 3,
                repeatMode = VideoRepeatMode.REPEAT_ONE,
                autoPlayNext = false,
                isManualNext = false
            )
        )
        assertEquals(
            0,
            selectNextVideoIndex(
                currentIndex = 2,
                queueSize = 3,
                repeatMode = VideoRepeatMode.REPEAT_ONE,
                autoPlayNext = false,
                isManualNext = true
            )
        )

        // REPEAT_ALL wraps around when autoPlayNext = true, stops when autoPlayNext = false
        assertEquals(
            0,
            selectNextVideoIndex(
                currentIndex = 2,
                queueSize = 3,
                repeatMode = VideoRepeatMode.REPEAT_ALL,
                autoPlayNext = true,
                isManualNext = false
            )
        )
        assertNull(
            selectNextVideoIndex(
                currentIndex = 1,
                queueSize = 3,
                repeatMode = VideoRepeatMode.REPEAT_ALL,
                autoPlayNext = false,
                isManualNext = false
            )
        )

        // STOP_AFTER_CURRENT never auto-advances on completion, even with autoPlayNext = true
        assertNull(
            selectNextVideoIndex(
                currentIndex = 0,
                queueSize = 3,
                repeatMode = VideoRepeatMode.STOP_AFTER_CURRENT,
                autoPlayNext = true,
                isManualNext = false
            )
        )
        assertEquals(
            1,
            selectNextVideoIndex(
                currentIndex = 0,
                queueSize = 3,
                repeatMode = VideoRepeatMode.STOP_AFTER_CURRENT,
                autoPlayNext = true,
                isManualNext = true
            )
        )

        // SHUFFLE picks a different index than currentIndex when queueSize > 1
        val shuffledFrom1 = selectNextVideoIndex(
            currentIndex = 1,
            queueSize = 3,
            repeatMode = VideoRepeatMode.SHUFFLE,
            autoPlayNext = true,
            isManualNext = false,
            randomInt = { 1 } // maps raw 1 >= currentIndex(1) -> 2
        )
        assertEquals(2, shuffledFrom1)
        val shuffledFrom1Zero = selectNextVideoIndex(
            currentIndex = 1,
            queueSize = 3,
            repeatMode = VideoRepeatMode.SHUFFLE,
            autoPlayNext = true,
            isManualNext = false,
            randomInt = { 0 } // maps raw 0 < currentIndex(1) -> 0
        )
        assertEquals(0, shuffledFrom1Zero)
        assertNull(
            selectNextVideoIndex(
                currentIndex = 0,
                queueSize = 1,
                repeatMode = VideoRepeatMode.SHUFFLE,
                autoPlayNext = true,
                isManualNext = false
            )
        )

        // Previous index logic
        assertEquals(1, selectPreviousVideoIndex(2, 3, VideoRepeatMode.ORDER))
        assertNull(selectPreviousVideoIndex(0, 3, VideoRepeatMode.ORDER))
        assertEquals(2, selectPreviousVideoIndex(0, 3, VideoRepeatMode.REPEAT_ALL))
        assertNull(selectPreviousVideoIndex(0, 0, VideoRepeatMode.REPEAT_ALL))
    }

    @Test
    fun videoPlayerOptionFormattersAndCycles_workAccurately() {
        assertEquals("00:00", formatVideoTimestamp(0L))
        assertEquals("02:05", formatVideoTimestamp(125_000L))
        assertEquals("1:01:09", formatVideoTimestamp(3_669_000L))

        assertEquals("0.25x", formatVideoSpeed(0.25f))
        assertEquals("1x", formatVideoSpeed(1.0f))
        assertEquals("1.5x", formatVideoSpeed(1.5f))
        assertEquals("8x", formatVideoSpeed(8.0f))
        assertEquals("8x", formatVideoSpeed(12.0f))

        assertEquals(VideoDecoderMode.SW, VideoDecoderMode.HW.toggled())
        assertEquals(VideoDecoderMode.HW, VideoDecoderMode.SW.toggled())
        assertEquals(VideoOrientationMode.LANDSCAPE, VideoOrientationMode.AUTO.next())
        assertEquals(VideoOrientationMode.PORTRAIT, VideoOrientationMode.LANDSCAPE.next())
        assertEquals(VideoOrientationMode.AUTO, VideoOrientationMode.PORTRAIT.next())
        assertEquals(VideoAspectRatioMode.FILL, VideoAspectRatioMode.FIT.next())
    }

    @Test
    fun abRepeatLogic_setsAAndBAutoSwapsEnforcesMinimumSpanLoopsAndClears() {
        val duration = 120_000L

        // Step 1: First tap sets point A
        val step1 = nextAbRepeatState(AbRepeatState(), currentPositionMs = 15_000L, durationMs = duration)
        assertTrue(step1.hasPointA)
        assertFalse(step1.isLooping)
        assertEquals(15_000L, step1.pointAMs)
        assertNull(step1.pointBMs)
        assertNull(resolveAbRepeatJumpTargetMs(step1, 20_000L))

        // Step 2: Second tap sets point B and activates loop
        val step2 = nextAbRepeatState(step1, currentPositionMs = 30_000L, durationMs = duration)
        assertTrue(step2.isLooping)
        assertEquals(15_000L, step2.pointAMs)
        assertEquals(30_000L, step2.pointBMs)
        assertNull(resolveAbRepeatJumpTargetMs(step2, 29_999L))
        assertEquals(15_000L, resolveAbRepeatJumpTargetMs(step2, 30_000L))
        assertEquals(15_000L, resolveAbRepeatJumpTargetMs(step2, 32_500L))

        // Step 3: Third tap clears both A and B
        val step3 = nextAbRepeatState(step2, currentPositionMs = 20_000L, durationMs = duration)
        assertFalse(step3.hasPointA)
        assertFalse(step3.isLooping)
        assertNull(step3.pointAMs)
        assertNull(step3.pointBMs)

        // Reverse order (B tapped earlier than A) auto-swaps to ordered [A, B]
        val swapped = nextAbRepeatState(
            AbRepeatState(pointAMs = 40_000L),
            currentPositionMs = 12_000L,
            durationMs = duration
        )
        assertEquals(12_000L, swapped.pointAMs)
        assertEquals(40_000L, swapped.pointBMs)

        // Too-small span is expanded to at least MIN_AB_REPEAT_SPAN_MS
        val expanded = nextAbRepeatState(
            AbRepeatState(pointAMs = 10_000L),
            currentPositionMs = 10_100L,
            durationMs = duration
        )
        assertEquals(10_000L, expanded.pointAMs)
        assertEquals(10_000L + MIN_AB_REPEAT_SPAN_MS, expanded.pointBMs)

        // At exact end of video where no valid span exists, clears safely
        val atEnd = nextAbRepeatState(
            AbRepeatState(pointAMs = duration),
            currentPositionMs = duration,
            durationMs = duration
        )
        assertFalse(atEnd.isLooping)
        assertNull(atEnd.pointAMs)
    }

    @Test
    fun subtitleDelayShifter_shiftsSrtVttAndAssTimestampsAndClampsAtZero() {
        // Zero offset returns unchanged content
        val rawSrt = """
            1
            00:00:00,400 --> 00:00:02,000
            Opening line

            2
            00:01:59,800 --> 00:02:01,500
            Second line
        """.trimIndent()
        assertEquals(rawSrt, SubtitleDelayShifter.shiftSubtitleContent(rawSrt, "srt", 0L))

        // Positive +300ms SRT shift crosses minute boundary accurately
        val srtPlus = SubtitleDelayShifter.shiftSubtitleContent(rawSrt, ".srt", 300L)
        assertTrue(srtPlus.contains("00:00:00,700 --> 00:00:02,300"))
        assertTrue(srtPlus.contains("00:02:00,100 --> 00:02:01,800"))

        // Negative -600ms SRT shift clamps first start timestamp to 00:00:00,000
        val srtMinus = SubtitleDelayShifter.shiftSubtitleContent(rawSrt, "srt", -600L)
        assertTrue(srtMinus.contains("00:00:00,000 --> 00:00:01,400"))
        assertTrue(srtMinus.contains("00:01:59,200 --> 00:02:00,900"))

        // VTT supports both MM:SS.mmm and HH:MM:SS.mmm
        val rawVtt = """
            WEBVTT

            00:01.200 --> 00:03.500
            Short form cue

            01:00:00.100 --> 01:00:02.000
            Long form cue
        """.trimIndent()
        val vttPlus = SubtitleDelayShifter.shiftSubtitleContent(rawVtt, "vtt", 500L)
        assertTrue(vttPlus.contains("00:00:01.700 --> 00:00:04.000"))
        assertTrue(vttPlus.contains("01:00:00.600 --> 01:00:02.500"))

        val vttMinus = SubtitleDelayShifter.shiftSubtitleContent(rawVtt, "vtt", -2_000L)
        assertTrue(vttMinus.contains("00:00:00.000 --> 00:00:01.500"))
        assertTrue(vttMinus.contains("00:59:58.100 --> 01:00:00.000"))

        // ASS/SSA centisecond timestamps shift while preserving metadata columns & text
        val rawAss = """
            [Events]
            Dialogue: 0,0:00:00.50,0:00:03.25,Default,,0,0,0,,Boss phase starts!
        """.trimIndent()
        val assPlus = SubtitleDelayShifter.shiftSubtitleContent(rawAss, "ass", 250L)
        assertTrue(assPlus.contains("Dialogue: 0,0:00:00.75,0:00:03.50,Default,,0,0,0,,Boss phase starts!"))

        val assMinus = SubtitleDelayShifter.shiftSubtitleContent(rawAss, "ssa", -1_000L)
        assertTrue(assMinus.contains("Dialogue: 0,0:00:00.00,0:00:02.25,Default,,0,0,0,,Boss phase starts!"))
    }

    @Test
    fun longPressRewindStepCalculation_stepsAccuratelyAndNeverDropsBelowZero() {
        // Default 200ms step interval at 2x, 4x, and 8x
        assertEquals(200L, LONG_PRESS_REWIND_STEP_INTERVAL_MS)
        assertEquals(9_600L, calculateRewindStepPositionMs(10_000L, speedMultiplier = 2f))
        assertEquals(9_200L, calculateRewindStepPositionMs(10_000L, speedMultiplier = 4f))
        assertEquals(8_400L, calculateRewindStepPositionMs(10_000L, speedMultiplier = 8f))

        // Near start of video clamps safely at 0ms (never negative)
        assertEquals(0L, calculateRewindStepPositionMs(300L, speedMultiplier = 2f))
        assertEquals(0L, calculateRewindStepPositionMs(500L, speedMultiplier = 4f))
        assertEquals(0L, calculateRewindStepPositionMs(1_599L, speedMultiplier = 8f))
        assertEquals(0L, calculateRewindStepPositionMs(0L, speedMultiplier = 8f))
        assertEquals(0L, calculateRewindStepPositionMs(-500L, speedMultiplier = 4f))

        // Repeated stepped rewind smoothly reaches 0ms and stays clamped at 0ms
        var pos = 2_000L
        pos = calculateRewindStepPositionMs(pos, speedMultiplier = 4f) // 1200ms
        assertEquals(1_200L, pos)
        pos = calculateRewindStepPositionMs(pos, speedMultiplier = 4f) // 400ms
        assertEquals(400L, pos)
        pos = calculateRewindStepPositionMs(pos, speedMultiplier = 4f) // 0ms
        assertEquals(0L, pos)
        pos = calculateRewindStepPositionMs(pos, speedMultiplier = 4f) // still 0ms
        assertEquals(0L, pos)
    }

    @Test
    fun longPressSpeedSelection_handlesConfiguredSpeedsSanitizationAndRampUp() {
        // Sanitization normalizes values to supported 2x / 4x / 8x options
        assertEquals(2f, sanitizeLongPressSpeed(0.5f), 0.001f)
        assertEquals(2f, sanitizeLongPressSpeed(2f), 0.001f)
        assertEquals(2f, sanitizeLongPressSpeed(3.9f), 0.001f)
        assertEquals(4f, sanitizeLongPressSpeed(4f), 0.001f)
        assertEquals(4f, sanitizeLongPressSpeed(7.5f), 0.001f)
        assertEquals(8f, sanitizeLongPressSpeed(8f), 0.001f)
        assertEquals(8f, sanitizeLongPressSpeed(16f), 0.001f)

        // Ramp-up OFF always returns the user's configured speed immediately
        assertEquals(2f, resolveLongPressSpeed(2f, rampUpEnabled = false, heldDurationMs = 0L), 0.001f)
        assertEquals(4f, resolveLongPressSpeed(4f, rampUpEnabled = false, heldDurationMs = 0L), 0.001f)
        assertEquals(8f, resolveLongPressSpeed(8f, rampUpEnabled = false, heldDurationMs = 0L), 0.001f)
        assertEquals(4f, resolveLongPressSpeed(4f, rampUpEnabled = false, heldDurationMs = 9_000L), 0.001f)

        // Ramp-up ON with 8x max: 2x (0-2999ms including after 1s), 4x (3s-5999ms), 8x (6s+)
        assertEquals(2f, resolveLongPressSpeed(8f, rampUpEnabled = true, heldDurationMs = 0L), 0.001f)
        assertEquals(2f, resolveLongPressSpeed(8f, rampUpEnabled = true, heldDurationMs = 1_000L), 0.001f)
        assertEquals(2f, resolveLongPressSpeed(8f, rampUpEnabled = true, heldDurationMs = 2_999L), 0.001f)
        assertEquals(4f, resolveLongPressSpeed(8f, rampUpEnabled = true, heldDurationMs = 3_000L), 0.001f)
        assertEquals(4f, resolveLongPressSpeed(8f, rampUpEnabled = true, heldDurationMs = 5_999L), 0.001f)
        assertEquals(8f, resolveLongPressSpeed(8f, rampUpEnabled = true, heldDurationMs = 6_000L), 0.001f)
        assertEquals(8f, resolveLongPressSpeed(8f, rampUpEnabled = true, heldDurationMs = 12_000L), 0.001f)

        // Ramp-up ON respects configured max speed cap (4x and 2x)
        assertEquals(2f, resolveLongPressSpeed(4f, rampUpEnabled = true, heldDurationMs = 1_500L), 0.001f)
        assertEquals(4f, resolveLongPressSpeed(4f, rampUpEnabled = true, heldDurationMs = 3_000L), 0.001f)
        assertEquals(4f, resolveLongPressSpeed(4f, rampUpEnabled = true, heldDurationMs = 8_000L), 0.001f)

        assertEquals(2f, resolveLongPressSpeed(2f, rampUpEnabled = true, heldDurationMs = 1_000L), 0.001f)
        assertEquals(2f, resolveLongPressSpeed(2f, rampUpEnabled = true, heldDurationMs = 4_000L), 0.001f)
        assertEquals(2f, resolveLongPressSpeed(2f, rampUpEnabled = true, heldDurationMs = 9_000L), 0.001f)
    }

    @Test
    fun videoEngineSelection_resolvesAutoExoAndVlcFallbackCorrectly() {
        // Key parsing defaults safely to AUTO on null or unknown values
        assertEquals(VideoEnginePreference.AUTO, VideoEnginePreference.fromKey(null))
        assertEquals(VideoEnginePreference.AUTO, VideoEnginePreference.fromKey(""))
        assertEquals(VideoEnginePreference.AUTO, VideoEnginePreference.fromKey("unknown"))
        assertEquals(VideoEnginePreference.AUTO, VideoEnginePreference.fromKey("auto"))
        assertEquals(VideoEnginePreference.EXO, VideoEnginePreference.fromKey("exo"))
        assertEquals(VideoEnginePreference.VLC, VideoEnginePreference.fromKey("vlc"))

        // Auto resolves to EXO by default for standard formats
        assertEquals(EngineType.EXO, resolveVideoEngineType(VideoEnginePreference.AUTO, isVlcAvailable = false))
        assertEquals(EngineType.EXO, resolveVideoEngineType(VideoEnginePreference.AUTO, isVlcAvailable = true))

        // Explicit EXO always resolves to EXO
        assertEquals(EngineType.EXO, resolveVideoEngineType(VideoEnginePreference.EXO, isVlcAvailable = false))
        assertEquals(EngineType.EXO, resolveVideoEngineType(VideoEnginePreference.EXO, isVlcAvailable = true))

        // Explicit VLC falls back to EXO only when VLC is unavailable, and selects VLC when bundled
        assertEquals(EngineType.EXO, resolveVideoEngineType(VideoEnginePreference.VLC, isVlcAvailable = false))
        assertEquals(EngineType.VLC, resolveVideoEngineType(VideoEnginePreference.VLC, isVlcAvailable = true))

        // Factory availability & default resolution (libVLC is now bundled on the classpath)
        assertTrue(VideoEngineFactory.isEngineAvailable(EngineType.EXO))
        assertTrue(VideoEngineFactory.isEngineAvailable(EngineType.VLC))
        assertEquals(EngineType.EXO, VideoEngineFactory.resolveType(VideoEnginePreference.AUTO))
        assertEquals(EngineType.EXO, VideoEngineFactory.resolveType(VideoEnginePreference.EXO))
        assertEquals(EngineType.VLC, VideoEngineFactory.resolveType(VideoEnginePreference.VLC))
        assertEquals(EngineType.EXO, VideoEngineFactory.resolveType(VideoEnginePreference.VLC, isVlcAvailable = false))

        // EngineType key round-trip and toggle helper
        assertEquals(EngineType.EXO, EngineType.fromKey("exo"))
        assertEquals(EngineType.VLC, EngineType.fromKey("vlc"))
        assertNull(EngineType.fromKey(null))
        assertNull(EngineType.fromKey("invalid"))
        assertEquals(EngineType.VLC, EngineType.EXO.other())
        assertEquals(EngineType.EXO, EngineType.VLC.other())
    }

    @Test
    fun videoEngineAutoSelection_routesLegacyExtensionsAndRememberedEngineAccurately() {
        val expectedVlcExtensions = setOf(
            "avi", "wmv", "asf", "rm", "rmvb", "divx", "xvid",
            "mpg", "mpeg", "vob", "m2ts", "mts", "f4v", "ogv", "3g2", "flv"
        )
        assertEquals(expectedVlcExtensions, VLC_PREFERRED_EXTENSIONS)

        // All 16 legacy/container extensions go straight to VLC under AUTO
        for (ext in expectedVlcExtensions) {
            assertEquals(ext, extractVideoExtension("sample_clip.$ext", null, null))
            assertEquals(
                "Expected VLC for .$ext under AUTO",
                EngineType.VLC,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.AUTO,
                    fileExtension = ext,
                    rememberedEngine = null,
                    isVlcAvailable = true
                )
            )
            assertEquals(
                EngineType.VLC,
                VideoEngineFactory.resolveForVideo(
                    preference = VideoEnginePreference.AUTO,
                    displayName = "movie.$ext",
                    filePath = "/storage/emulated/0/Movies/movie.$ext",
                    contentUri = null,
                    rememberedEngine = null
                )
            )
            // Under EXO-only preference, legacy extensions still stay on EXO
            assertEquals(
                EngineType.EXO,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.EXO,
                    fileExtension = ext,
                    rememberedEngine = EngineType.VLC,
                    isVlcAvailable = true
                )
            )
        }

        // Modern formats default to EXO under AUTO unless Room remembered VLC for that video
        for (ext in listOf("mp4", "mkv", "webm", "3gp", "mov")) {
            assertEquals(
                EngineType.EXO,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.AUTO,
                    fileExtension = ext,
                    rememberedEngine = null,
                    isVlcAvailable = true
                )
            )
            assertEquals(
                EngineType.VLC,
                resolveInitialEngineForVideo(
                    preference = VideoEnginePreference.AUTO,
                    fileExtension = ext,
                    rememberedEngine = EngineType.VLC,
                    isVlcAvailable = true
                )
            )
        }

        // VLC-only preference always uses VLC even when Room remembered EXO
        assertEquals(
            EngineType.VLC,
            resolveInitialEngineForVideo(
                preference = VideoEnginePreference.VLC,
                fileExtension = "mp4",
                rememberedEngine = EngineType.EXO,
                isVlcAvailable = true
            )
        )
    }

    @Test
    fun videoEngineFallback_triggersOnUnsupportedMediaAndNeverLoops() {
        // ExoPlayer error classification maps container, codec, and audio decoder failures to fallback reasons
        assertEquals(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            classifyExoPlaybackError(3001) // PARSING_CONTAINER_MALFORMED
        )
        assertEquals(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            classifyExoPlaybackError(3003) // PARSING_CONTAINER_UNSUPPORTED
        )
        assertEquals(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            classifyExoPlaybackError(4001) // DECODER_INIT_FAILED
        )
        assertEquals(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            classifyExoPlaybackError(4003) // DECODING_FAILED
        )
        assertEquals(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            classifyExoPlaybackError(5001) // AUDIO_TRACK_INIT_FAILED
        )
        assertEquals(
            EngineFallbackReason.FILE_NOT_FOUND,
            classifyExoPlaybackError(2005) // IO_FILE_NOT_FOUND
        )
        assertEquals(
            EngineFallbackReason.OTHER_ERROR,
            classifyExoPlaybackError(1000) // UNSPECIFIED
        )

        // Under AUTO from EXO, every media compatibility failure falls back to VLC
        val fallbackTriggers = listOf(
            EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
            EngineFallbackReason.UNSUPPORTED_VIDEO_TRACK,
            EngineFallbackReason.UNSUPPORTED_AUDIO_TRACK,
            EngineFallbackReason.UNSEEKABLE_OR_UNKNOWN_DURATION
        )
        for (reason in fallbackTriggers) {
            assertEquals(
                EngineType.VLC,
                decideFallbackEngine(
                    preference = VideoEnginePreference.AUTO,
                    currentEngine = EngineType.EXO,
                    attemptedEnginesForVideo = setOf(EngineType.EXO),
                    reason = reason,
                    isVlcAvailable = true
                )
            )
        }

        // Missing/deleted files and unrelated errors must NOT fallback
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.AUTO,
                currentEngine = EngineType.EXO,
                attemptedEnginesForVideo = setOf(EngineType.EXO),
                reason = EngineFallbackReason.FILE_NOT_FOUND,
                isVlcAvailable = true
            )
        )
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.AUTO,
                currentEngine = EngineType.EXO,
                attemptedEnginesForVideo = setOf(EngineType.EXO),
                reason = EngineFallbackReason.OTHER_ERROR,
                isVlcAvailable = true
            )
        )

        // Strict preferences (EXO-only and VLC-only) never auto-fallback
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.EXO,
                currentEngine = EngineType.EXO,
                attemptedEnginesForVideo = setOf(EngineType.EXO),
                reason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
                isVlcAvailable = true
            )
        )
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.VLC,
                currentEngine = EngineType.VLC,
                attemptedEnginesForVideo = setOf(EngineType.VLC),
                reason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
                isVlcAvailable = true
            )
        )

        // NO-LOOP GUARANTEE: Once VLC is active or already attempted, never bounce back to ExoPlayer
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.AUTO,
                currentEngine = EngineType.VLC,
                attemptedEnginesForVideo = setOf(EngineType.EXO, EngineType.VLC),
                reason = EngineFallbackReason.UNSUPPORTED_CONTAINER_OR_CODEC,
                isVlcAvailable = true
            )
        )
        assertNull(
            decideFallbackEngine(
                preference = VideoEnginePreference.AUTO,
                currentEngine = EngineType.EXO,
                attemptedEnginesForVideo = setOf(EngineType.EXO, EngineType.VLC),
                reason = EngineFallbackReason.UNSUPPORTED_AUDIO_TRACK,
                isVlcAvailable = true
            )
        )
    }

    @Test
    fun videoScannerExtraFormatsAndDeduplication_keepUniqueFilesAndSupportLegacyContainers() {
        assertTrue(hasSupportedExtraVideoExtension("old_anime.rmvb"))
        assertTrue(hasSupportedExtraVideoExtension("concert.M2TS"))
        assertTrue(hasSupportedExtraVideoExtension("movie.avi"))
        assertTrue(hasSupportedExtraVideoExtension("stream.flv"))
        assertTrue(hasSupportedExtraVideoExtension("clip.wmv"))
        assertTrue(hasSupportedExtraVideoExtension("dvd.vob"))
        assertTrue(hasSupportedExtraVideoExtension("clip.ts"))
        assertFalse(hasSupportedExtraVideoExtension("track.mp3"))
        assertFalse(hasSupportedExtraVideoExtension("notes.txt"))

        val primaryMp4 = Video(
            id = 10L,
            title = "Speedrun",
            displayName = "speedrun.mp4",
            durationMs = 120_000L,
            sizeBytes = 50_000_000L,
            width = 1920,
            height = 1080,
            folderName = "Movies",
            folderPath = "Movies",
            dateAddedSeconds = 2_000L,
            contentUri = "content://media/external/video/media/10",
            mimeType = "video/mp4",
            filePath = "/storage/emulated/0/Movies/speedrun.mp4"
        )
        val duplicateFromFiles = primaryMp4.copy(
            id = 999L,
            contentUri = "content://media/external/file/999",
            durationMs = 0L
        )
        val extraRmvb = primaryMp4.copy(
            id = 20L,
            title = "Retro Cutscene",
            displayName = "retro_cutscene.rmvb",
            durationMs = 0L,
            contentUri = "content://media/external/file/20",
            mimeType = "application/vnd.rn-realmedia-vbr",
            filePath = "/storage/emulated/0/Movies/retro_cutscene.rmvb",
            dateAddedSeconds = 3_000L
        )

        val merged = mergeScannedVideos(
            primary = listOf(primaryMp4),
            secondary = listOf(duplicateFromFiles, extraRmvb)
        )
        assertEquals(2, merged.size)
        // Sorted by dateAddedSeconds DESC -> extraRmvb (3000) then primaryMp4 (2000)
        assertEquals(20L, merged[0].id)
        assertEquals(10L, merged[1].id)
        // Primary MediaStore.Video record (with duration & resolution) wins over duplicate Files record
        assertEquals(120_000L, merged[1].durationMs)
    }

    private fun bigEndianBytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        (value and 0xFF).toByte()
    )

    private fun littleEndianBytes(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(),
        ((value shr 16) and 0xFF).toByte(),
        ((value shr 24) and 0xFF).toByte()
    )

    private fun syncSafeBytes(value: Int): ByteArray = byteArrayOf(
        ((value shr 21) and 0x7F).toByte(),
        ((value shr 14) and 0x7F).toByte(),
        ((value shr 7) and 0x7F).toByte(),
        (value and 0x7F).toByte()
    )
}
