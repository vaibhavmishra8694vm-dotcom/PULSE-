package com.example

import com.example.data.local.toEntity
import com.example.data.preferences.SortPreferencesRepository
import com.example.domain.model.PlayerState
import com.example.domain.model.Song
import com.example.domain.model.SortOption
import com.example.domain.repository.SongRepository
import com.example.player.PlayerController
import com.example.ui.components.buildAlphabetIndexMap
import com.example.ui.library.LibraryViewModel
import com.example.ui.library.PermissionState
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
            _playerState.value = PlayerState(
                currentSong = song,
                isPlaying = true,
                positionMs = 0L,
                durationMs = song.durationMs,
                isBuffering = false,
                queue = queue
            )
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

        override fun stop() {
            _playerState.value = PlayerState()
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

        viewModel.onStopPlayback()
        assertNull(viewModel.playerState.value.currentSong)

        collectJob.cancel()
    }
}
