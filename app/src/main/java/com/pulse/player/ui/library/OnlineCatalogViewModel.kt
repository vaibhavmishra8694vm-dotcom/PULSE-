package com.pulse.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.domain.model.OnlineCatalogResult
import com.pulse.player.domain.model.OnlinePlaylist
import com.pulse.player.domain.model.OnlineTrack
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.model.SortOption
import com.pulse.player.domain.repository.NetworkConnectivityRepository
import com.pulse.player.domain.repository.OnlineApiKeyRepository
import com.pulse.player.domain.repository.OnlineMusicRepository
import com.pulse.player.player.AudioPlaybackUrlGuard
import com.pulse.player.player.AudioStreamValidationOutcome
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(FlowPreview::class)
class OnlineCatalogViewModel(
    private val onlineMusicRepository: OnlineMusicRepository,
    private val networkConnectivityRepository: NetworkConnectivityRepository,
    private val onlineApiKeyRepository: OnlineApiKeyRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val enableDiscoveryShelves: Boolean = false
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        OnlineCatalogUiState(
            isOnline = networkConnectivityRepository.isOnline.value
        )
    )
    val uiState: StateFlow<OnlineCatalogUiState> = _uiState.asStateFlow()

    private val rawSearchQuery = MutableStateFlow("")
    private val sortOptionFlow = MutableStateFlow(SortOption.TITLE_ASC)

    private var featuredLoadJob: Job? = null
    private var discoveryLoadJob: Job? = null
    private var searchJob: Job? = null
    private var lastRemoteSearchQuery: String = ""
    private var cachedRemoteSearchSongs: List<Song> = emptyList()
    private val trackBySongId = LinkedHashMap<Long, OnlineTrack>()

    init {
        observeConnectivity()
        observeProviderConfigChanges()
        observeSearchDebounce()
    }

    private fun observeConnectivity() {
        viewModelScope.launch {
            networkConnectivityRepository.isOnline
                .collect { online ->
                    val current = _uiState.value
                    _uiState.update { state ->
                        state.copy(
                            isOnline = online,
                            isLoading = if (!online) false else state.isLoading,
                            isRefreshing = if (!online) false else state.isRefreshing,
                            isSearchingRemote = if (!online) false else state.isSearchingRemote,
                            isResolvingStream = if (!online) false else state.isResolvingStream,
                            searchError = if (!online) null else state.searchError
                        )
                    }
                    if (!online) {
                        featuredLoadJob?.cancel()
                        discoveryLoadJob?.cancel()
                        searchJob?.cancel()
                        _uiState.update { it.copy(searchPlaylists = emptyList()) }
                    } else if (!current.userSelectedDeviceMode &&
                        (current.allOnlineSongs.isEmpty() || current.error != null)
                    ) {
                        loadFeaturedTracks(isRefresh = false)
                    }
                }
        }
    }

    private fun observeProviderConfigChanges() {
        val keyRepo = onlineApiKeyRepository ?: return
        viewModelScope.launch {
            var initialized = false
            keyRepo.providerConfigs
                .map { configs ->
                    configs.mapValues { (_, cfg) ->
                        Triple(cfg.hasUserApiKey, cfg.hasBuildDefaultKey, cfg.savedBaseUrl)
                    }
                }
                .distinctUntilChanged()
                .collect {
                    if (!initialized) {
                        initialized = true
                        return@collect
                    }
                    val state = _uiState.value
                    if (state.isOnline && !state.userSelectedDeviceMode) {
                        loadFeaturedTracks(isRefresh = state.allOnlineSongs.isNotEmpty())
                    }
                }
        }
    }

    private fun observeSearchDebounce() {
        viewModelScope.launch {
            rawSearchQuery
                .debounce(SEARCH_DEBOUNCE_MS)
                .map { it.trim() }
                .distinctUntilChanged()
                .collectLatest { trimmedQuery ->
                    applySearchQuery(trimmedQuery)
                }
        }
    }

    fun onPillSelected(clickedPill: LibraryFilterPill): LibraryFilterPill {
        val state = _uiState.value
        val outcome = HomeCatalogModeResolver.onPillSelected(
            clickedPill = clickedPill,
            isOnline = state.isOnline,
            currentUserSelectedDeviceMode = state.userSelectedDeviceMode
        )
        _uiState.update {
            it.copy(
                userSelectedDeviceMode = outcome.userSelectedDeviceMode,
                isSearchingRemote = if (outcome.userSelectedDeviceMode) false else it.isSearchingRemote,
                searchPlaylists = if (outcome.userSelectedDeviceMode) emptyList() else it.searchPlaylists
            )
        }
        if (outcome.userSelectedDeviceMode) {
            featuredLoadJob?.cancel()
            discoveryLoadJob?.cancel()
            searchJob?.cancel()
        } else if (state.isOnline &&
            (state.allOnlineSongs.isEmpty() || state.error != null) &&
            !state.isLoading
        ) {
            loadFeaturedTracks(isRefresh = false)
        }
        return outcome.selectedPill
    }

    fun onSearchQueryChange(query: String) {
        rawSearchQuery.value = query
    }

    fun onSortOptionChange(option: SortOption) {
        if (sortOptionFlow.value == option && _uiState.value.sortOption == option) return
        sortOptionFlow.value = option
        viewModelScope.launch {
            recomputeDisplayedCatalog(
                baseFeaturedSongs = _uiState.value.allOnlineSongs,
                remoteSearchSongs = cachedRemoteSearchSongs,
                debouncedQuery = _uiState.value.debouncedQuery,
                sortOption = option
            )
        }
    }

    fun refresh() {
        if (!_uiState.value.isOnline) {
            _uiState.update { it.copy(isRefreshing = false, isLoading = false) }
            return
        }
        val activeQuery = _uiState.value.debouncedQuery
        if (activeQuery.isNotBlank()) {
            triggerRemoteSearch(activeQuery, isRefresh = true)
        } else {
            loadFeaturedTracks(isRefresh = true)
        }
    }

    fun retry() {
        if (!_uiState.value.isOnline) return
        val activeQuery = _uiState.value.debouncedQuery
        if (activeQuery.isNotBlank()) {
            triggerRemoteSearch(activeQuery, isRefresh = false)
        } else {
            loadFeaturedTracks(isRefresh = false)
        }
    }

    fun loadFeaturedTracks(isRefresh: Boolean = false) {
        if (!_uiState.value.isOnline) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    hasCompletedInitialLoad = true
                )
            }
            return
        }
        featuredLoadJob?.cancel()
        featuredLoadJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    isLoading = !isRefresh && state.allOnlineSongs.isEmpty(),
                    isRefreshing = isRefresh,
                    error = if (isRefresh) state.error else null
                )
            }

            val result = withContext(ioDispatcher) {
                onlineMusicRepository.fetchFeatured(limit = FEATURED_LIMIT_PER_SOURCE)
            }

            when (result) {
                is OnlineCatalogResult.Success -> {
                    val mapped = withContext(defaultDispatcher) {
                        mapValidatedTracks(result.tracks)
                    }
                    val songs = mapped.map { it.second }
                    val activeSources = mapped.mapTo(LinkedHashSet()) { it.first.source }
                    val derived = withContext(defaultDispatcher) {
                        computeDerivedCatalog(
                            sourceSongs = songs,
                            query = _uiState.value.debouncedQuery,
                            remoteSearchSongs = cachedRemoteSearchSongs,
                            sortOption = sortOptionFlow.value
                        )
                    }
                    synchronized(trackBySongId) {
                        mapped.forEach { (track, song) -> trackBySongId[song.id] = track }
                    }
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasCompletedInitialLoad = true,
                            allOnlineTracks = mapped.map { it.first },
                            allOnlineSongs = songs,
                            displayedSongs = derived.displayedSongs,
                            quickAccessSongs = songs.take(QUICK_ACCESS_MAX_ITEMS),
                            albums = derived.albums,
                            artists = derived.artists,
                            alphabetIndexMap = derived.alphabetIndexMap,
                            sortOption = sortOptionFlow.value,
                            error = null,
                            activeSources = activeSources,
                            partialErrors = result.sourceErrors
                        )
                    }
                    if (enableDiscoveryShelves && (isRefresh || _uiState.value.discoveryMixTracks.isEmpty())) {
                        loadDiscoveryShelves()
                    }
                }

                is OnlineCatalogResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasCompletedInitialLoad = true,
                            error = result.error,
                            partialErrors = result.sourceErrors
                        )
                    }
                }
            }
        }
    }

    private fun loadDiscoveryShelves() {
        val currentState = _uiState.value
        if (!currentState.isOnline || currentState.userSelectedDeviceMode) return
        discoveryLoadJob?.cancel()
        discoveryLoadJob = viewModelScope.launch {
            val queries = listOf(
                HomeCuratedFeedBuilder.DISCOVERY_KEY_HINDI to "bollywood hits",
                HomeCuratedFeedBuilder.DISCOVERY_KEY_ARIJIT to "arijit singh romantic",
                HomeCuratedFeedBuilder.DISCOVERY_KEY_REGIONAL to "punjabi hits",
                HomeCuratedFeedBuilder.DISCOVERY_KEY_CHILL to "hindi lofi chill",
                HomeCuratedFeedBuilder.DISCOVERY_KEY_ENERGY to "hindi party dance"
            )
            val fetched = withContext(ioDispatcher) {
                coroutineScope {
                    queries.map { (key, query) ->
                        async {
                            val result = runCatching {
                                onlineMusicRepository.search(query = query, limit = DISCOVERY_LIMIT_PER_SHELF)
                            }.getOrNull()
                            key to (result as? OnlineCatalogResult.Success)?.tracks.orEmpty()
                        }
                    }.awaitAll()
                }
            }
            val mappedByKey = withContext(defaultDispatcher) {
                val out = LinkedHashMap<String, List<Song>>(fetched.size)
                val pairsToRegister = ArrayList<Pair<OnlineTrack, Song>>()
                for ((key, rawTracks) in fetched) {
                    val mapped = mapValidatedTracks(rawTracks)
                    if (mapped.isNotEmpty()) {
                        out[key] = mapped.map { it.second }
                        pairsToRegister.addAll(mapped)
                    }
                }
                out to pairsToRegister
            }
            synchronized(trackBySongId) {
                mappedByKey.second.forEach { (track, song) ->
                    trackBySongId.putIfAbsent(song.id, track)
                }
            }
            if (mappedByKey.first.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(discoveryMixTracks = mappedByKey.first)
                }
            }
        }
    }

    private suspend fun applySearchQuery(trimmedQuery: String) {
        val current = _uiState.value
        if (trimmedQuery.isBlank()) {
            searchJob?.cancel()
            lastRemoteSearchQuery = ""
            cachedRemoteSearchSongs = emptyList()
            _uiState.update { it.copy(searchError = null, searchPlaylists = emptyList()) }
            recomputeDisplayedCatalog(
                baseFeaturedSongs = current.allOnlineSongs,
                remoteSearchSongs = emptyList(),
                debouncedQuery = "",
                sortOption = sortOptionFlow.value,
                isSearchingRemote = false
            )
            return
        }

        // Immediately show locally filtered matches from already-loaded online tracks
        _uiState.update { it.copy(searchError = null) }
        recomputeDisplayedCatalog(
            baseFeaturedSongs = current.allOnlineSongs,
            remoteSearchSongs = if (trimmedQuery == lastRemoteSearchQuery) cachedRemoteSearchSongs else emptyList(),
            debouncedQuery = trimmedQuery,
            sortOption = sortOptionFlow.value,
            isSearchingRemote = current.isOnline && !current.userSelectedDeviceMode
        )

        if (current.isOnline && !current.userSelectedDeviceMode) {
            triggerRemoteSearch(trimmedQuery, isRefresh = false)
        }
    }

    private fun triggerRemoteSearch(trimmedQuery: String, isRefresh: Boolean) {
        val stateSnapshot = _uiState.value
        if (!stateSnapshot.isOnline || stateSnapshot.userSelectedDeviceMode) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchingRemote = true,
                    isRefreshing = isRefresh,
                    searchError = null
                )
            }
            val (result, matchedPlaylists) = withContext(ioDispatcher) {
                coroutineScope {
                    val tracksDeferred = async {
                        onlineMusicRepository.search(
                            query = trimmedQuery,
                            limit = SEARCH_LIMIT_PER_SOURCE
                        )
                    }
                    val playlistsDeferred = async {
                        runCatching {
                            onlineMusicRepository.searchPlaylists(
                                query = trimmedQuery,
                                limit = SEARCH_PLAYLIST_LIMIT
                            )
                        }.getOrDefault(emptyList())
                    }
                    tracksDeferred.await() to playlistsDeferred.await()
                }
            }
            when (result) {
                is OnlineCatalogResult.Success -> {
                    val mapped = withContext(defaultDispatcher) {
                        mapValidatedTracks(result.tracks)
                    }
                    synchronized(trackBySongId) {
                        mapped.forEach { (track, song) -> trackBySongId[song.id] = track }
                    }
                    lastRemoteSearchQuery = trimmedQuery
                    cachedRemoteSearchSongs = mapped.map { it.second }
                    recomputeDisplayedCatalog(
                        baseFeaturedSongs = _uiState.value.allOnlineSongs,
                        remoteSearchSongs = cachedRemoteSearchSongs,
                        debouncedQuery = trimmedQuery,
                        sortOption = sortOptionFlow.value,
                        isSearchingRemote = false,
                        isRefreshing = false
                    )
                    _uiState.update {
                        it.copy(
                            searchError = null,
                            searchPlaylists = matchedPlaylists
                        )
                    }
                }

                is OnlineCatalogResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isSearchingRemote = false,
                            isRefreshing = false,
                            searchError = result.error,
                            searchPlaylists = matchedPlaylists
                        )
                    }
                }
            }
        }
    }

    /**
     * Loads and validates playable [Song] tracks for an online playlist (e.g., from JioSaavn search).
     */
    suspend fun loadPlaylistSongs(playlist: OnlinePlaylist): List<Song> {
        if (!_uiState.value.isOnline || _uiState.value.userSelectedDeviceMode) return emptyList()
        val rawTracks = withContext(ioDispatcher) {
            if (playlist.songs.isNotEmpty()) {
                playlist.songs
            } else {
                onlineMusicRepository.fetchPlaylistTracks(
                    source = playlist.source,
                    playlistId = playlist.sourcePlaylistId,
                    limit = FEATURED_LIMIT_PER_SOURCE
                ).getOrDefault(emptyList())
            }
        }
        val mapped = withContext(defaultDispatcher) { mapValidatedTracks(rawTracks) }
        synchronized(trackBySongId) {
            mapped.forEach { (track, song) -> trackBySongId[song.id] = track }
        }
        return mapped.map { it.second }
    }

    private suspend fun recomputeDisplayedCatalog(
        baseFeaturedSongs: List<Song>,
        remoteSearchSongs: List<Song>,
        debouncedQuery: String,
        sortOption: SortOption,
        isSearchingRemote: Boolean = _uiState.value.isSearchingRemote,
        isRefreshing: Boolean = _uiState.value.isRefreshing
    ) {
        val derived = withContext(defaultDispatcher) {
            computeDerivedCatalog(
                sourceSongs = baseFeaturedSongs,
                query = debouncedQuery,
                remoteSearchSongs = remoteSearchSongs,
                sortOption = sortOption
            )
        }
        _uiState.update { state ->
            state.copy(
                debouncedQuery = debouncedQuery,
                sortOption = sortOption,
                displayedSongs = derived.displayedSongs,
                albums = derived.albums,
                artists = derived.artists,
                alphabetIndexMap = derived.alphabetIndexMap,
                isSearchingRemote = isSearchingRemote,
                isRefreshing = isRefreshing
            )
        }
    }

    /**
     * Validates a candidate [Song] (and re-validates via [OnlineMusicRepository.resolveValidatedStreamUrl]
     * and [AudioPlaybackUrlGuard]) before handing it to Media3 playback.
     */
    suspend fun resolveValidatedSongForPlayback(song: Song): Song? {
        if (!song.isOnlineTrack) return song
        _uiState.update { it.copy(isResolvingStream = true) }
        return try {
            val track = synchronized(trackBySongId) { trackBySongId[song.id] }
            val resolvedUrl: String = if (track != null) {
                withContext(ioDispatcher) {
                    onlineMusicRepository.resolveValidatedStreamUrl(track).getOrNull()
                }
            } else {
                song.contentUri
            } ?: return null

            val candidate = if (resolvedUrl == song.contentUri) song else song.copy(contentUri = resolvedUrl)
            when (val outcome = AudioPlaybackUrlGuard.validateForPlayback(candidate)) {
                is AudioStreamValidationOutcome.Valid -> outcome.song
                is AudioStreamValidationOutcome.Rejected -> null
            }
        } finally {
            _uiState.update { it.copy(isResolvingStream = false) }
        }
    }

    fun filterSafePlaybackQueue(songs: List<Song>): List<Song> {
        return AudioPlaybackUrlGuard.filterPlayableQueue(songs)
    }

    private data class DerivedOnlineCatalog(
        val displayedSongs: List<Song>,
        val albums: List<com.pulse.player.domain.model.Album>,
        val artists: List<com.pulse.player.domain.model.Artist>,
        val alphabetIndexMap: Map<Char, Int>
    )

    private fun mapValidatedTracks(tracks: List<OnlineTrack>): List<Pair<OnlineTrack, Song>> {
        val seenIds = HashSet<Long>(tracks.size)
        val result = ArrayList<Pair<OnlineTrack, Song>>(tracks.size)
        for (track in tracks) {
            val song = OnlineTrackMapper.toValidatedSongOrNull(track) ?: continue
            if (seenIds.add(song.id)) {
                result.add(track to song)
            }
        }
        return result
    }

    private fun computeDerivedCatalog(
        sourceSongs: List<Song>,
        query: String,
        remoteSearchSongs: List<Song>,
        sortOption: SortOption
    ): DerivedOnlineCatalog {
        val trimmed = query.trim()
        val effectiveSongs = if (trimmed.isEmpty()) {
            sourceSongs
        } else {
            val merged = LinkedHashMap<Long, Song>(remoteSearchSongs.size + sourceSongs.size)
            remoteSearchSongs.forEach { merged[it.id] = it }
            LibraryCatalogPipeline.filterSongsByQuery(sourceSongs, trimmed).forEach {
                merged.putIfAbsent(it.id, it)
            }
            merged.values.toList()
        }

        val sortedSongs = LibraryCatalogPipeline.sortSongs(effectiveSongs, sortOption)
        val alphabetIndex = if (sortOption.isTitleSort) {
            LibraryCatalogPipeline.buildSongAlphabetIndex(sortedSongs)
        } else {
            emptyMap()
        }
        val albums = LibraryCatalogPipeline.buildAlbums(sortedSongs)
        val artists = LibraryCatalogPipeline.buildArtists(sortedSongs)
        return DerivedOnlineCatalog(
            displayedSongs = sortedSongs,
            albums = albums,
            artists = artists,
            alphabetIndexMap = alphabetIndex
        )
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 200L
        private const val FEATURED_LIMIT_PER_SOURCE = 25
        private const val SEARCH_LIMIT_PER_SOURCE = 20
        private const val SEARCH_PLAYLIST_LIMIT = 6
        private const val DISCOVERY_LIMIT_PER_SHELF = 12
        private const val QUICK_ACCESS_MAX_ITEMS = 6

        fun provideFactory(
            onlineMusicRepository: OnlineMusicRepository,
            networkConnectivityRepository: NetworkConnectivityRepository,
            onlineApiKeyRepository: OnlineApiKeyRepository? = null
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return OnlineCatalogViewModel(
                    onlineMusicRepository = onlineMusicRepository,
                    networkConnectivityRepository = networkConnectivityRepository,
                    onlineApiKeyRepository = onlineApiKeyRepository,
                    enableDiscoveryShelves = true
                ) as T
            }
        }
    }
}
