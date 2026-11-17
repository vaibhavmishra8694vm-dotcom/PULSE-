package com.example

import androidx.compose.ui.graphics.Color
import com.example.data.local.toEntity
import com.example.data.preferences.SortPreferencesRepository
import com.example.domain.model.PlayerState
import com.example.domain.model.QueueItem
import com.example.domain.model.RemovedQueueItem
import com.example.domain.model.RepeatMode
import com.example.domain.model.Song
import com.example.domain.model.SortOption
import com.example.domain.repository.SongRepository
import com.example.player.ExplicitShuffleOrder
import com.example.player.PlayerController
import com.example.ui.components.buildAlphabetIndexMap
import com.example.ui.library.LibraryViewModel
import com.example.ui.library.PermissionState
import com.example.ui.player.calculateContrastingOnColor
import com.example.ui.player.deriveNowPlayingPalette
import com.example.ui.player.ensureReadableAccent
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

        var connected = false

        override fun connect() {
            connected = true
        }

        override fun play(song: Song, queue: List<Song>) {
            _playerState.update { current ->
                current.copy(
                    currentSong = song,
                    isPlaying = true,
                    positionMs = 0L,
                    durationMs = song.durationMs,
                    isBuffering = false,
                    queue = queue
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

        override fun persistCurrentState() = Unit

        override fun stop() {
            _playerState.update {
                PlayerState(
                    shuffleEnabled = it.shuffleEnabled,
                    repeatMode = it.repeatMode
                )
            }
        }

        override fun refreshPosition() = Unit

        override fun clearError() {
            _playerState.update { it.copy(errorMessage = null) }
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
            override fun observeSongs(): Flow<List<Song>> = flow
            override suspend fun getCachedSongCount(): Int = flow.value.size
            override suspend fun rescanDeviceAudio(): Result<Int> {
                flow.value = sampleSongs
                return Result.success(sampleSongs.size)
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
        val fallbackAccent = Color(0xFF00E5FF)
        val fallbackBg = Color(0xFF0A0E17)

        val fallbackPalette = deriveNowPlayingPalette(
            extractedAccent = null,
            fallbackBackground = fallbackBg,
            fallbackAccent = fallbackAccent
        )
        assertEquals(fallbackAccent, fallbackPalette.accent)
        assertEquals(fallbackBg, fallbackPalette.backgroundBottom)

        // Very dark grey should fall back to readable theme accent
        val darkMuddy = Color(0xFF050608)
        assertEquals(fallbackAccent, ensureReadableAccent(darkMuddy, fallbackAccent))

        // Contrasting foreground switches cleanly between dark and light icons
        assertEquals(Color(0xFF0A0E17), calculateContrastingOnColor(Color(0xFF00E5FF)))
        assertEquals(Color(0xFFF8FAFC), calculateContrastingOnColor(Color(0xFF3A1C71)))
    }
}
