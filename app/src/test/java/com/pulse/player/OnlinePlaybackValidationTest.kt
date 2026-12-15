package com.pulse.player

import androidx.media3.common.Player
import com.pulse.player.data.local.PlaybackSnapshotEntity
import com.pulse.player.data.local.toQueueEntity
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.model.RepeatMode
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.StreamUrlValidationError
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineMusicRepository
import com.pulse.player.player.AudioPlaybackUrlGuard
import com.pulse.player.player.AudioStreamValidationOutcome
import com.pulse.player.player.PlaybackErrorRecoveryPolicy
import com.pulse.player.player.QueueRestorePlanner
import com.pulse.player.ui.library.HomeCatalogMode
import com.pulse.player.ui.library.LibraryFilterPill
import com.pulse.player.ui.library.OnlineCatalogViewModel
import com.pulse.player.ui.library.OnlineFallbackReason
import com.pulse.player.ui.library.OnlineTrackMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class OnlinePlaybackValidationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- 1. AudioPlaybackUrlGuard ---

    @Test
    fun `validateForPlayback allows local MediaStore and file URIs for local songs`() {
        val contentSong = localSong(id = 10L, uri = "content://media/external/audio/media/10")
        val fileSong = localSong(id = 11L, uri = "file:///storage/emulated/0/Music/track.mp3")

        val contentOutcome = AudioPlaybackUrlGuard.validateForPlayback(contentSong)
        val fileOutcome = AudioPlaybackUrlGuard.validateForPlayback(fileSong)

        assertTrue(contentOutcome is AudioStreamValidationOutcome.Valid)
        assertTrue(fileOutcome is AudioStreamValidationOutcome.Valid)
    }

    @Test
    fun `validateForPlayback allows valid https online streams and normalizes surrounding spaces`() {
        val onlineSong = onlineSong(
            id = -1001L,
            uri = "  https://aac.saavncdn.com/814/kesariya_320.mp4  "
        )

        val outcome = AudioPlaybackUrlGuard.validateForPlayback(onlineSong)
        assertTrue(outcome is AudioStreamValidationOutcome.Valid)
        assertEquals(
            "https://aac.saavncdn.com/814/kesariya_320.mp4",
            (outcome as AudioStreamValidationOutcome.Valid).song.contentUri
        )
    }

    @Test
    fun `validateForPlayback rejects cleartext http by default and allows when explicitly enabled`() {
        val httpOnline = onlineSong(id = -2001L, uri = "http://cdn.jamendo.com/track/1.mp3")

        val blocked = AudioPlaybackUrlGuard.validateForPlayback(httpOnline, allowInsecureHttp = false)
        assertTrue(blocked is AudioStreamValidationOutcome.Rejected)
        assertEquals(
            StreamUrlValidationError.INSECURE_HTTP_BLOCKED,
            (blocked as AudioStreamValidationOutcome.Rejected).reason
        )
        assertEquals(
            R.string.online_stream_http_blocked_error,
            AudioPlaybackUrlGuard.validationErrorMessageRes(blocked.reason)
        )

        val allowed = AudioPlaybackUrlGuard.validateForPlayback(httpOnline, allowInsecureHttp = true)
        assertTrue(allowed is AudioStreamValidationOutcome.Valid)
    }

    @Test
    fun `validateForPlayback rejects unsupported schemes, malformed URLs, missing hosts, and embedded credentials`() {
        val cases = listOf(
            "" to StreamUrlValidationError.EMPTY,
            "not-a-url" to StreamUrlValidationError.MISSING_SCHEME,
            "https:///missing-host/track.mp3" to StreamUrlValidationError.MISSING_HOST,
            "https://user:pass@cdn.example.com/track.mp3" to StreamUrlValidationError.EMBEDDED_CREDENTIALS,
            "https://cdn.example.com/my track.mp3" to StreamUrlValidationError.CONTAINS_WHITESPACE,
            "ftp://cdn.example.com/track.mp3" to StreamUrlValidationError.UNSUPPORTED_SCHEME,
            "javascript:alert(1)" to StreamUrlValidationError.UNSUPPORTED_SCHEME,
            "rtsp://stream.example.com/live" to StreamUrlValidationError.UNSUPPORTED_SCHEME,
            // Online track (negative ID) must never sneak a local file:// or content:// URI through
            "file:///etc/passwd" to StreamUrlValidationError.UNSUPPORTED_SCHEME,
            "content://media/external/audio/media/1" to StreamUrlValidationError.UNSUPPORTED_SCHEME
        )

        for ((rawUri, expectedError) in cases) {
            val outcome = AudioPlaybackUrlGuard.validateForPlayback(onlineSong(id = -3000L, uri = rawUri))
            assertTrue("Expected rejection for '$rawUri'", outcome is AudioStreamValidationOutcome.Rejected)
            assertEquals(
                "Unexpected error reason for '$rawUri'",
                expectedError,
                (outcome as AudioStreamValidationOutcome.Rejected).reason
            )
            assertTrue(AudioPlaybackUrlGuard.validationErrorMessageRes(outcome.reason) != 0)
        }
    }

    @Test
    fun `filterPlayableQueue removes invalid online tracks while preserving valid local and online items`() {
        val validLocal = localSong(id = 1L, uri = "content://media/external/audio/media/1")
        val invalidHttp = onlineSong(id = -10L, uri = "http://insecure.example.com/1.mp3")
        val validOnline = onlineSong(id = -11L, uri = "https://mp3d.jamendo.com/?trackid=11&format=mp32")
        val invalidScheme = onlineSong(id = -12L, uri = "ftp://bad.example.com/track.mp3")

        val filtered = AudioPlaybackUrlGuard.filterPlayableQueue(
            listOf(validLocal, invalidHttp, validOnline, invalidScheme)
        )

        assertEquals(listOf(1L, -11L), filtered.map { it.id })
    }

    // --- 2. PlaybackErrorRecoveryPolicy ---

    @Test
    fun `shouldAutoSkipAfterError prevents loops on single item, REPEAT_MODE_ONE, max skips, and exhausted queues`() {
        // Single item -> never auto-skip
        assertFalse(
            PlaybackErrorRecoveryPolicy.shouldAutoSkipAfterError(
                itemCount = 1,
                currentIndex = 0,
                hasNextMediaItem = false,
                repeatMode = Player.REPEAT_MODE_OFF,
                failedIndices = emptySet(),
                consecutiveErrors = 1
            )
        )

        // Multi-item with next track -> safe to auto-skip once
        assertTrue(
            PlaybackErrorRecoveryPolicy.shouldAutoSkipAfterError(
                itemCount = 4,
                currentIndex = 0,
                hasNextMediaItem = true,
                repeatMode = Player.REPEAT_MODE_OFF,
                failedIndices = emptySet(),
                consecutiveErrors = 1
            )
        )

        // REPEAT_MODE_ONE must never auto-skip into an infinite error loop
        assertFalse(
            PlaybackErrorRecoveryPolicy.shouldAutoSkipAfterError(
                itemCount = 4,
                currentIndex = 0,
                hasNextMediaItem = true,
                repeatMode = Player.REPEAT_MODE_ONE,
                failedIndices = emptySet(),
                consecutiveErrors = 1
            )
        )

        // Exceeding MAX_CONSECUTIVE_AUTO_SKIPS stops safely
        assertFalse(
            PlaybackErrorRecoveryPolicy.shouldAutoSkipAfterError(
                itemCount = 10,
                currentIndex = 3,
                hasNextMediaItem = true,
                repeatMode = Player.REPEAT_MODE_ALL,
                failedIndices = setOf(0, 1, 2),
                consecutiveErrors = PlaybackErrorRecoveryPolicy.MAX_CONSECUTIVE_AUTO_SKIPS + 1
            )
        )

        // Once all items in queue have failed, stop cleanly even if REPEAT_MODE_ALL reports hasNextMediaItem = true
        assertFalse(
            PlaybackErrorRecoveryPolicy.shouldAutoSkipAfterError(
                itemCount = 2,
                currentIndex = 1,
                hasNextMediaItem = true,
                repeatMode = Player.REPEAT_MODE_ALL,
                failedIndices = setOf(0),
                consecutiveErrors = 2
            )
        )
    }

    // --- 3. QueueRestorePlanner Validation & No Auto-Play ---

    @Test
    fun `QueueRestorePlanner strips invalid saved online URLs, remaps startIndex, and keeps playWhenReady false`() {
        val badOnline = onlineSong(id = -501L, uri = "http://blocked.example.com/a.mp3")
        val goodOnline = onlineSong(id = -502L, uri = "https://aac.saavncdn.com/tracks/502_320.mp4")
        val goodLocal = localSong(id = 503L, uri = "content://media/external/audio/media/503")

        val savedItems = listOf(
            badOnline.toQueueEntity(0),
            goodOnline.toQueueEntity(1),
            goodLocal.toQueueEntity(2)
        )

        // Saved snapshot pointed to goodOnline (index 1) -> remaps to index 0, preserves position
        val remappedPlan = QueueRestorePlanner.buildPlan(
            savedItems = savedItems,
            snapshot = PlaybackSnapshotEntity(
                currentIndex = 1,
                positionMs = 25_000L,
                playbackSource = "Online Music"
            ),
            shuffleEnabled = false,
            repeatMode = RepeatMode.ALL
        )
        assertNotNull(remappedPlan)
        remappedPlan!!
        assertEquals(listOf(-502L, 503L), remappedPlan.songs.map { it.id })
        assertEquals(0, remappedPlan.startIndex)
        assertEquals(25_000L, remappedPlan.startPositionMs)
        assertFalse(remappedPlan.playWhenReady)

        // Saved snapshot pointed directly to badOnline (index 0) -> resets position to 0ms
        val targetFilteredPlan = QueueRestorePlanner.buildPlan(
            savedItems = savedItems,
            snapshot = PlaybackSnapshotEntity(
                currentIndex = 0,
                positionMs = 19_000L,
                playbackSource = "Online Music"
            ),
            shuffleEnabled = true,
            repeatMode = RepeatMode.OFF
        )
        assertNotNull(targetFilteredPlan)
        assertEquals(0, targetFilteredPlan!!.startIndex)
        assertEquals(0L, targetFilteredPlan.startPositionMs)
        assertFalse(targetFilteredPlan.playWhenReady)

        // If every saved track is invalid, return null so restore aborts safely
        val allInvalid = QueueRestorePlanner.buildPlan(
            savedItems = listOf(badOnline.toQueueEntity(0)),
            snapshot = PlaybackSnapshotEntity(currentIndex = 0, positionMs = 5_000L),
            shuffleEnabled = false,
            repeatMode = RepeatMode.OFF
        )
        assertNull(allInvalid)
    }

    // --- 4. OnlineCatalogViewModel Search Error/Retry & Stream Resolution ---

    @Test
    fun `remote search failure exposes searchError without dropping catalog and retry recovers`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Success(
                tracks = listOf(sampleTrack("jiosaavn:1", "Kesariya", "Arijit Singh"))
            ),
            searchResult = OnlineCatalogResult.Failure(
                error = OnlineCatalogError.NetworkError(OnlineAudioSource.JAMENDO, "Timeout")
            )
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher
        )
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.allOnlineSongs.size)

        vm.onSearchQueryChange("synthwave")
        advanceTimeBy(OnlineCatalogViewModel.SEARCH_DEBOUNCE_MS + 50L)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isSearchingRemote)
        assertNotNull(vm.uiState.value.searchError)
        assertEquals(1, vm.uiState.value.allOnlineSongs.size)

        // Retry after network recovers
        repo.searchResult = OnlineCatalogResult.Success(
            tracks = listOf(sampleTrack("jamendo:2", "Synthwave Sky", "Laser"))
        )
        vm.retry()
        advanceUntilIdle()

        assertNull(vm.uiState.value.searchError)
        assertEquals(listOf("Synthwave Sky"), vm.uiState.value.displayedSongs.map { it.title })
    }

    @Test
    fun `missing or unauthorized API key falls back cleanly with specific error preserved`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Failure(
                error = OnlineCatalogError.HttpError(OnlineAudioSource.JAMENDO, 401, "Unauthorized")
            )
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(HomeCatalogMode.OFFLINE_DEVICE_AUTO, state.resolveMode(LibraryFilterPill.ALL))
        assertEquals(OnlineFallbackReason.REQUEST_FAILED, state.resolveFallbackReason(LibraryFilterPill.ALL))
        assertTrue(state.error is OnlineCatalogError.HttpError)
        assertEquals(401, (state.error as OnlineCatalogError.HttpError).statusCode)
    }

    @Test
    fun `resolveValidatedSongForPlayback clears isResolvingStream on success and rejects tampered URLs`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val track = sampleTrack("jiosaavn:77", "Chaleya", "Arijit Singh")
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Success(tracks = listOf(track))
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher
        )
        advanceUntilIdle()

        val loadedSong = vm.uiState.value.displayedSongs.first()
        val resolved = vm.resolveValidatedSongForPlayback(loadedSong)
        assertNotNull(resolved)
        assertFalse(vm.uiState.value.isResolvingStream)

        // If repository returns a tampered cleartext HTTP stream URL, guard rejects it and resets flag
        repo.overrideResolvedUrl = "http://tampered.example.com/stream.mp3"
        val rejected = vm.resolveValidatedSongForPlayback(loadedSong)
        assertNull(rejected)
        assertFalse(vm.uiState.value.isResolvingStream)
    }

    // --- Helpers & Fakes ---

    private fun localSong(id: Long, uri: String): Song = Song(
        id = id,
        title = "Local $id",
        artist = "Device Artist",
        album = "Device Album",
        durationMs = 180_000L,
        albumArtUri = null,
        contentUri = uri
    )

    private fun onlineSong(id: Long, uri: String): Song = Song(
        id = id,
        title = "Online $id",
        artist = "Stream Artist",
        album = "Stream Album",
        durationMs = 210_000L,
        albumArtUri = "https://c.saavncdn.com/art/$id.jpg",
        contentUri = uri
    )

    private fun sampleTrack(
        id: String,
        title: String,
        artist: String,
        streamUrl: String = "https://aac.saavncdn.com/tracks/${id.replace(':', '_')}_320.mp4"
    ): OnlineTrack = OnlineTrack(
        id = id,
        sourceTrackId = id,
        source = if (id.startsWith("jamendo")) OnlineAudioSource.JAMENDO else OnlineAudioSource.JIOSAAVN,
        title = title,
        artist = artist,
        album = "Single",
        durationMs = 200_000L,
        artworkUrl = "https://c.saavncdn.com/art/${id.replace(':', '_')}_500x500.jpg",
        streamUrl = streamUrl
    )

    private class FakeConnectivityRepo(initialOnline: Boolean) : NetworkConnectivityRepository {
        private val state = MutableStateFlow(initialOnline)
        override val isOnline: StateFlow<Boolean> = state
    }

    private class FakeOnlineMusicRepo(
        var featuredResult: OnlineCatalogResult,
        var searchResult: OnlineCatalogResult = OnlineCatalogResult.Success(emptyList()),
        var overrideResolvedUrl: String? = null
    ) : OnlineMusicRepository {
        override val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>> =
            MutableStateFlow(emptyMap())

        override suspend fun fetchFeatured(
            source: OnlineAudioSource?,
            limit: Int,
            offset: Int
        ): OnlineCatalogResult = featuredResult

        override suspend fun search(
            query: String,
            source: OnlineAudioSource?,
            limit: Int,
            offset: Int
        ): OnlineCatalogResult = searchResult

        override suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String> {
            overrideResolvedUrl?.let { return Result.success(it) }
            val song = OnlineTrackMapper.toValidatedSongOrNull(track)
                ?: return Result.failure(IllegalArgumentException("Invalid stream URL"))
            return Result.success(song.contentUri)
        }
    }
}
