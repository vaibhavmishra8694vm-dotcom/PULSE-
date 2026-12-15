package com.pulse.player

import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineMusicRepository
import com.pulse.player.ui.library.HomeCatalogMode
import com.pulse.player.ui.library.HomeCatalogModeResolver
import com.pulse.player.ui.library.LibraryFilterPill
import com.pulse.player.ui.library.OnlineCatalogViewModel
import com.pulse.player.ui.library.OnlineFallbackReason
import com.pulse.player.ui.library.OnlineTrackMapper
import com.pulse.player.ui.library.isOnlineTrack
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
class OnlineHomeModeTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // --- 1. Pure Mode Resolution & Device Pill Rules ---

    @Test
    fun `online connected defaults to ONLINE_CATALOG on ALL pill and switches to DEVICE on Device pill`() {
        val onlineMode = HomeCatalogModeResolver.resolveMode(
            isOnline = true,
            selectedPill = LibraryFilterPill.ALL,
            userSelectedDeviceMode = false,
            hasOnlineTracks = true,
            isLoading = false,
            hasCompletedInitialLoad = true,
            error = null
        )
        assertEquals(HomeCatalogMode.ONLINE_CATALOG, onlineMode)

        val deviceOutcome = HomeCatalogModeResolver.onPillSelected(
            clickedPill = LibraryFilterPill.DEVICE,
            isOnline = true,
            currentUserSelectedDeviceMode = false
        )
        assertEquals(LibraryFilterPill.DEVICE, deviceOutcome.selectedPill)
        assertTrue(deviceOutcome.userSelectedDeviceMode)

        val deviceMode = HomeCatalogModeResolver.resolveMode(
            isOnline = true,
            selectedPill = deviceOutcome.selectedPill,
            userSelectedDeviceMode = deviceOutcome.userSelectedDeviceMode,
            hasOnlineTracks = true,
            isLoading = false,
            hasCompletedInitialLoad = true,
            error = null
        )
        assertEquals(HomeCatalogMode.DEVICE_USER_SELECTED, deviceMode)
        assertEquals(
            OnlineFallbackReason.NONE,
            HomeCatalogModeResolver.resolveFallbackReason(
                isOnline = true,
                selectedPill = LibraryFilterPill.DEVICE,
                userSelectedDeviceMode = true,
                hasOnlineTracks = true,
                isLoading = false,
                hasCompletedInitialLoad = true,
                error = null
            )
        )
    }

    @Test
    fun `device mode persists across Songs Albums Artists pills and ALL pill returns to online catalog`() {
        val albumsInDevice = HomeCatalogModeResolver.onPillSelected(
            clickedPill = LibraryFilterPill.ALBUMS,
            isOnline = true,
            currentUserSelectedDeviceMode = true
        )
        assertEquals(LibraryFilterPill.ALBUMS, albumsInDevice.selectedPill)
        assertTrue(albumsInDevice.userSelectedDeviceMode)
        assertEquals(
            HomeCatalogMode.DEVICE_USER_SELECTED,
            HomeCatalogModeResolver.resolveMode(
                isOnline = true,
                selectedPill = albumsInDevice.selectedPill,
                userSelectedDeviceMode = albumsInDevice.userSelectedDeviceMode,
                hasOnlineTracks = true,
                isLoading = false,
                hasCompletedInitialLoad = true,
                error = null
            )
        )

        val backToAll = HomeCatalogModeResolver.onPillSelected(
            clickedPill = LibraryFilterPill.ALL,
            isOnline = true,
            currentUserSelectedDeviceMode = true
        )
        assertEquals(LibraryFilterPill.ALL, backToAll.selectedPill)
        assertFalse(backToAll.userSelectedDeviceMode)
        assertEquals(
            HomeCatalogMode.ONLINE_CATALOG,
            HomeCatalogModeResolver.resolveMode(
                isOnline = true,
                selectedPill = backToAll.selectedPill,
                userSelectedDeviceMode = backToAll.userSelectedDeviceMode,
                hasOnlineTracks = true,
                isLoading = false,
                hasCompletedInitialLoad = true,
                error = null
            )
        )
    }

    @Test
    fun `offline or failed online request falls back automatically to OFFLINE_DEVICE_AUTO with proper reason`() {
        assertEquals(
            HomeCatalogMode.OFFLINE_DEVICE_AUTO,
            HomeCatalogModeResolver.resolveMode(
                isOnline = false,
                selectedPill = LibraryFilterPill.ALL,
                userSelectedDeviceMode = false,
                hasOnlineTracks = false,
                isLoading = false,
                hasCompletedInitialLoad = false,
                error = null
            )
        )
        assertEquals(
            OnlineFallbackReason.OFFLINE,
            HomeCatalogModeResolver.resolveFallbackReason(
                isOnline = false,
                selectedPill = LibraryFilterPill.ALL,
                userSelectedDeviceMode = false,
                hasOnlineTracks = false,
                isLoading = false,
                hasCompletedInitialLoad = false,
                error = null
            )
        )

        val requestError = OnlineCatalogError.NetworkError(OnlineAudioSource.JIOSAAVN, "timeout")
        assertEquals(
            HomeCatalogMode.OFFLINE_DEVICE_AUTO,
            HomeCatalogModeResolver.resolveMode(
                isOnline = true,
                selectedPill = LibraryFilterPill.ALL,
                userSelectedDeviceMode = false,
                hasOnlineTracks = false,
                isLoading = false,
                hasCompletedInitialLoad = true,
                error = requestError
            )
        )
        assertEquals(
            OnlineFallbackReason.REQUEST_FAILED,
            HomeCatalogModeResolver.resolveFallbackReason(
                isOnline = true,
                selectedPill = LibraryFilterPill.ALL,
                userSelectedDeviceMode = false,
                hasOnlineTracks = false,
                isLoading = false,
                hasCompletedInitialLoad = true,
                error = requestError
            )
        )
    }

    // --- 2. ViewModel Online-First, Offline Fallback, Error Retry & Device Pill ---

    @Test
    fun `when online on start, ViewModel loads online tracks without error and populates quick access`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Success(
                tracks = listOf(
                    sampleTrack("jiosaavn:1", "Kesariya", "Arijit Singh", "Brahmastra", 210_000L),
                    sampleTrack("jamendo:2", "Ambient Glow", "Solstice", "Horizon", 185_000L)
                )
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
        assertTrue(state.isOnline)
        assertTrue(state.hasCompletedInitialLoad)
        assertFalse(state.isLoading)
        assertEquals(2, state.displayedSongs.size)
        assertEquals(2, state.quickAccessSongs.size)
        assertEquals(2, state.albums.size)
        assertEquals(2, state.artists.size)
        assertTrue(state.displayedSongs.all { it.isOnlineTrack })
        assertEquals(HomeCatalogMode.ONLINE_CATALOG, state.resolveMode(LibraryFilterPill.ALL))
        assertEquals(1, repo.featuredCallCount)
    }

    @Test
    fun `when offline on start, ViewModel makes zero network calls and falls back cleanly without stuck loading`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = false)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Success(
                tracks = listOf(sampleTrack("jiosaavn:1", "Track A", "Artist A"))
            )
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher
        )

        advanceUntilIdle()

        val offlineState = vm.uiState.value
        assertFalse(offlineState.isOnline)
        assertFalse(offlineState.isLoading)
        assertEquals(0, repo.featuredCallCount)
        assertEquals(HomeCatalogMode.OFFLINE_DEVICE_AUTO, offlineState.resolveMode(LibraryFilterPill.ALL))
        assertEquals(OnlineFallbackReason.OFFLINE, offlineState.resolveFallbackReason(LibraryFilterPill.ALL))

        // Reconnect network -> loads online tracks automatically
        connectivity.setOnline(true)
        advanceUntilIdle()

        val onlineState = vm.uiState.value
        assertTrue(onlineState.isOnline)
        assertEquals(1, repo.featuredCallCount)
        assertEquals(1, onlineState.displayedSongs.size)
        assertEquals(HomeCatalogMode.ONLINE_CATALOG, onlineState.resolveMode(LibraryFilterPill.ALL))
    }

    @Test
    fun `online failure falls back to offline device audio and retry recovers to online catalog`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Failure(
                error = OnlineCatalogError.NetworkError(OnlineAudioSource.JIOSAAVN, "503 Service Unavailable")
            )
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher
        )

        advanceUntilIdle()

        val failedState = vm.uiState.value
        assertFalse(failedState.isLoading)
        assertTrue(failedState.hasCompletedInitialLoad)
        assertNotNull(failedState.error)
        assertEquals(HomeCatalogMode.OFFLINE_DEVICE_AUTO, failedState.resolveMode(LibraryFilterPill.ALL))
        assertEquals(OnlineFallbackReason.REQUEST_FAILED, failedState.resolveFallbackReason(LibraryFilterPill.ALL))

        // Now network recovers -> user taps Retry
        repo.featuredResult = OnlineCatalogResult.Success(
            tracks = listOf(sampleTrack("jiosaavn:99", "Recovered Track", "Pritam"))
        )
        vm.retry()
        advanceUntilIdle()

        val recoveredState = vm.uiState.value
        assertNull(recoveredState.error)
        assertEquals(1, recoveredState.displayedSongs.size)
        assertEquals(HomeCatalogMode.ONLINE_CATALOG, recoveredState.resolveMode(LibraryFilterPill.ALL))
    }

    @Test
    fun `Device pill switches to device mode while online, clears search playlists, and All pill switches back`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Success(
                tracks = listOf(sampleTrack("jiosaavn:1", "Apna Bana Le", "Arijit Singh"))
            ),
            searchPlaylistsResult = listOf(
                OnlinePlaylist(
                    id = "jiosaavn:playlist:p1",
                    sourcePlaylistId = "p1",
                    source = OnlineAudioSource.JIOSAAVN,
                    title = "Arijit Essentials",
                    subtitle = "30 songs · JioSaavn"
                )
            )
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher
        )
        advanceUntilIdle()
        assertEquals(HomeCatalogMode.ONLINE_CATALOG, vm.uiState.value.resolveMode(LibraryFilterPill.ALL))

        vm.onSearchQueryChange("arijit")
        advanceTimeBy(OnlineCatalogViewModel.SEARCH_DEBOUNCE_MS + 50L)
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.searchPlaylists.size)

        val pillAfterDevice = vm.onPillSelected(LibraryFilterPill.DEVICE)
        assertEquals(LibraryFilterPill.DEVICE, pillAfterDevice)
        assertTrue(vm.uiState.value.userSelectedDeviceMode)
        assertTrue(vm.uiState.value.searchPlaylists.isEmpty())
        assertEquals(HomeCatalogMode.DEVICE_USER_SELECTED, vm.uiState.value.resolveMode(LibraryFilterPill.DEVICE))

        val pillAfterAll = vm.onPillSelected(LibraryFilterPill.ALL)
        assertEquals(LibraryFilterPill.ALL, pillAfterAll)
        assertFalse(vm.uiState.value.userSelectedDeviceMode)
        assertEquals(HomeCatalogMode.ONLINE_CATALOG, vm.uiState.value.resolveMode(LibraryFilterPill.ALL))
    }

    @Test
    fun `search debounces 200ms and sorting orders online tracks accurately`() = runTest(testDispatcher) {
        val connectivity = FakeConnectivityRepo(initialOnline = true)
        val repo = FakeOnlineMusicRepo(
            featuredResult = OnlineCatalogResult.Success(
                tracks = listOf(
                    sampleTrack("jiosaavn:1", "Zebra Song", "Beta Artist", durationMs = 120_000L),
                    sampleTrack("jiosaavn:2", "Alpha Song", "Alpha Artist", durationMs = 300_000L)
                )
            ),
            searchResult = OnlineCatalogResult.Success(
                tracks = listOf(
                    sampleTrack("jamendo:3", "Synth Runner", "Cyber", durationMs = 240_000L)
                )
            )
        )
        val vm = OnlineCatalogViewModel(
            onlineMusicRepository = repo,
            networkConnectivityRepository = connectivity,
            ioDispatcher = testDispatcher,
            defaultDispatcher = testDispatcher
        )
        advanceUntilIdle()

        // Default TITLE_ASC
        assertEquals(listOf("Alpha Song", "Zebra Song"), vm.uiState.value.displayedSongs.map { it.title })

        // Sort TITLE_DESC
        vm.onSortOptionChange(SortOption.TITLE_DESC)
        advanceUntilIdle()
        assertEquals(listOf("Zebra Song", "Alpha Song"), vm.uiState.value.displayedSongs.map { it.title })

        // Sort DURATION descending
        vm.onSortOptionChange(SortOption.DURATION)
        advanceUntilIdle()
        assertEquals(listOf("Alpha Song", "Zebra Song"), vm.uiState.value.displayedSongs.map { it.title })

        // Search debounce (100ms is before 200ms threshold -> no remote call yet)
        vm.onSearchQueryChange("synth")
        advanceTimeBy(100L)
        assertEquals(0, repo.searchCallCount)

        // Past 200ms -> triggers remote search and merges results
        advanceTimeBy(150L)
        advanceUntilIdle()
        assertEquals(1, repo.searchCallCount)
        assertEquals("synth", vm.uiState.value.debouncedQuery)
        assertEquals(listOf("Synth Runner"), vm.uiState.value.displayedSongs.map { it.title })
    }

    // --- 3. Strict UrlValidator Validation & MIME Inference Before Playback ---

    @Test
    fun `OnlineTrackMapper rejects insecure http and malformed stream URLs, uses negative IDs, and infers MP4 MIME`() {
        val valid = sampleTrack(
            "jiosaavn:valid",
            "Kesariya",
            "Arijit Singh",
            streamUrl = "https://aac.saavncdn.com/814/kesariya_320.mp4"
        )
        val validSong = OnlineTrackMapper.toValidatedSongOrNull(valid)
        assertNotNull(validSong)
        assertTrue(validSong!!.isOnlineTrack)
        assertTrue(validSong.id < 0L)
        assertEquals("audio/mp4", validSong.mimeType)
        assertTrue(OnlineTrackMapper.isSafeForPlayback(validSong))

        val insecureHttp = sampleTrack(
            "jiosaavn:http",
            "Bad",
            "Artist",
            streamUrl = "http://aac.saavncdn.com/814/kesariya_320.mp4"
        )
        assertNull(OnlineTrackMapper.toValidatedSongOrNull(insecureHttp))

        val credsUrl = sampleTrack(
            "jiosaavn:creds",
            "Bad",
            "Artist",
            streamUrl = "https://user:pass@aac.saavncdn.com/stream.mp4"
        )
        assertNull(OnlineTrackMapper.toValidatedSongOrNull(credsUrl))

        val tamperedOnlineSong = validSong.copy(contentUri = "http://evil.example/stream.mp3")
        assertFalse(OnlineTrackMapper.isSafeForPlayback(tamperedOnlineSong))

        val localSong = Song(
            id = 42L,
            title = "Local Track",
            artist = "Device Artist",
            album = "Device Album",
            durationMs = 180_000L,
            albumArtUri = null,
            contentUri = "content://media/external/audio/media/42"
        )
        assertFalse(localSong.isOnlineTrack)
        assertTrue(OnlineTrackMapper.isSafeForPlayback(localSong))
    }

    // --- Fakes ---

    private fun sampleTrack(
        id: String,
        title: String,
        artist: String,
        album: String? = "Single",
        durationMs: Long = 200_000L,
        streamUrl: String = "https://aac.saavncdn.com/tracks/${id.replace(':', '_')}_320.mp4"
    ): OnlineTrack = OnlineTrack(
        id = id,
        sourceTrackId = id,
        source = if (id.startsWith("jamendo")) OnlineAudioSource.JAMENDO else OnlineAudioSource.JIOSAAVN,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = "https://c.saavncdn.com/art/${id.replace(':', '_')}_500x500.jpg",
        streamUrl = streamUrl
    )

    private class FakeConnectivityRepo(initialOnline: Boolean) : NetworkConnectivityRepository {
        private val state = MutableStateFlow(initialOnline)
        override val isOnline: StateFlow<Boolean> = state
        fun setOnline(online: Boolean) {
            state.value = online
        }
    }

    private class FakeOnlineMusicRepo(
        var featuredResult: OnlineCatalogResult,
        var searchResult: OnlineCatalogResult = OnlineCatalogResult.Success(emptyList()),
        var searchPlaylistsResult: List<OnlinePlaylist> = emptyList()
    ) : OnlineMusicRepository {
        var featuredCallCount = 0
        var searchCallCount = 0

        override val providerConfigs: Flow<Map<OnlineAudioSource, OnlineProviderConfigState>> =
            MutableStateFlow(emptyMap())

        override suspend fun fetchFeatured(
            source: OnlineAudioSource?,
            limit: Int,
            offset: Int
        ): OnlineCatalogResult {
            featuredCallCount++
            return featuredResult
        }

        override suspend fun search(
            query: String,
            source: OnlineAudioSource?,
            limit: Int,
            offset: Int
        ): OnlineCatalogResult {
            searchCallCount++
            return searchResult
        }

        override suspend fun searchPlaylists(
            query: String,
            source: OnlineAudioSource?,
            limit: Int
        ): List<OnlinePlaylist> = searchPlaylistsResult

        override suspend fun resolveValidatedStreamUrl(track: OnlineTrack): Result<String> {
            val song = OnlineTrackMapper.toValidatedSongOrNull(track)
                ?: return Result.failure(IllegalArgumentException("Invalid stream URL"))
            return Result.success(song.contentUri)
        }
    }
}
