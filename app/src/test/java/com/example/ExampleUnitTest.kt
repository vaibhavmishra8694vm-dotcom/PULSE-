package com.example

import android.media.AudioDeviceInfo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.example.data.local.toEntity
import com.example.data.lyrics.LocalLyricsLoader
import com.example.data.lyrics.LrcParser
import com.example.data.preferences.SettingsPreferencesRepository
import com.example.data.preferences.SortPreferencesRepository
import com.example.data.repository.ListeningHistoryRepository
import com.example.data.scanner.MediaStoreAudioScanner
import com.example.domain.model.AppSettings
import com.example.domain.model.AppThemeMode
import com.example.domain.model.BlurIntensity
import com.example.domain.model.EqualizerPresetOption
import com.example.domain.model.ListeningStats
import com.example.domain.model.MostPlayedSongStat
import com.example.domain.model.PlayerState
import com.example.domain.model.RecentPlayRecord
import com.example.domain.model.RemovedQueueItem
import com.example.domain.model.RepeatMode
import com.example.domain.model.SleepTimerMode
import com.example.domain.model.SleepTimerState
import com.example.domain.model.Song
import com.example.domain.model.SongLyrics
import com.example.domain.model.SortOption
import com.example.domain.repository.SongRepository
import com.example.player.AudioOutputCategory
import com.example.player.AudioOutputHelper
import com.example.player.ExplicitShuffleOrder
import com.example.player.PlayerController
import com.example.ui.components.buildAlphabetIndexMap
import com.example.ui.library.LibraryViewModel
import com.example.ui.library.PermissionState
import com.example.ui.player.calculateContrastingOnColor
import com.example.ui.player.deriveNowPlayingPalette
import com.example.ui.player.ensureReadableAccent
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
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

        override fun play(song: Song, queue: List<Song>, playbackSource: String) {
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
