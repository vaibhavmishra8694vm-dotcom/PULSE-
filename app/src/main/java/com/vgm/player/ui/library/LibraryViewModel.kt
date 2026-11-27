package com.vgm.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vgm.player.data.lyrics.LocalLyricsLoader
import com.vgm.player.data.preferences.SearchHistoryRepository
import com.vgm.player.data.preferences.SettingsPreferencesRepository
import com.vgm.player.data.preferences.SortPreferencesRepository
import com.vgm.player.data.repository.ListeningHistoryRepository
import com.vgm.player.domain.model.AddToPlaylistOutcome
import com.vgm.player.domain.model.Album
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.AppThemeMode
import com.vgm.player.domain.model.Artist
import com.vgm.player.domain.model.BlurIntensity
import com.vgm.player.domain.model.DeviceFolder
import com.vgm.player.domain.model.EqualizerPresetOption
import com.vgm.player.domain.model.ListeningStats
import com.vgm.player.domain.model.MostPlayedSongStat
import com.vgm.player.domain.model.PlayerState
import com.vgm.player.domain.model.Playlist
import com.vgm.player.domain.model.RecentPlayRecord
import com.vgm.player.domain.model.RemovedPlaylistSong
import com.vgm.player.domain.model.RemovedQueueItem
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.domain.model.SortOption
import com.vgm.player.domain.repository.PlaylistRepository
import com.vgm.player.domain.repository.SongRepository
import com.vgm.player.player.PlayerController
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class LibraryViewModel(
    private val songRepository: SongRepository,
    private val sortPreferencesRepository: SortPreferencesRepository,
    private val playerController: PlayerController,
    private val lyricsLoader: LocalLyricsLoader? = null,
    private val settingsPreferencesRepository: SettingsPreferencesRepository? = null,
    private val listeningHistoryRepository: ListeningHistoryRepository? = null,
    private val searchHistoryRepository: SearchHistoryRepository? = null,
    private val playlistRepository: PlaylistRepository? = null,
    initialPermissionGranted: Boolean = false,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) : ViewModel() {

    private data class InternalControlState(
        val permissionState: PermissionState,
        val searchQuery: String = "",
        val isSearchExpanded: Boolean = false,
        val showFavoritesOnly: Boolean = false,
        val isRefreshing: Boolean = false,
        val hasCompletedInitialScan: Boolean = false,
        val errorMessage: String? = null,
        val songForInfoDialog: Song? = null,
        val queueFeedback: QueueFeedback? = null,
        val deviceFolders: List<DeviceFolder> = emptyList(),
        val isLoadingFolders: Boolean = false,
        val statusSnackbarMessage: String? = null
    )

    private val controlState = MutableStateFlow(
        InternalControlState(
            permissionState = if (initialPermissionGranted) {
                PermissionState.GRANTED
            } else {
                PermissionState.RATIONALE
            }
        )
    )

    private val rawSearchQuery = MutableStateFlow("")
    private val debouncedSearchQuery = rawSearchQuery
        .debounce { query -> if (query.isBlank()) 0L else 200L }
        .distinctUntilChanged()

    private var activeScanJob: Job? = null

    val playerState: StateFlow<PlayerState> = playerController.playerState

    private val hasFirstRoomEmission = MutableStateFlow(false)
    private val librarySongsFlow = songRepository.observeSongs()
        .onEach { hasFirstRoomEmission.value = true }
    private val fallbackRecentSearches = MutableStateFlow<List<String>>(emptyList())
    private val recentSearchesFlow = searchHistoryRepository?.recentSearches ?: fallbackRecentSearches
    private val fallbackPlaylists = MutableStateFlow<List<Playlist>>(emptyList())
    private var nextFallbackPlaylistId = 1L
    private val playlistsFlow = playlistRepository?.observePlaylists(librarySongsFlow) ?: fallbackPlaylists
    private val settingsFlow = settingsPreferencesRepository?.settings ?: flowOf(AppSettings())
    private val recentPlaysFlow = listeningHistoryRepository?.observeRecentPlays() ?: flowOf(emptyList())
    private val listeningStatsFlow = listeningHistoryRepository?.observeListeningStats(
        librarySongsFlow.map { it.size }
    ) ?: librarySongsFlow.map { songs -> ListeningStats(totalTracksInLibrary = songs.size) }

    private data class CatalogSnapshot(
        val allSongs: List<Song>,
        val likedSongIds: Set<Long>,
        val likedCount: Int,
        val allAlbums: List<Album>,
        val allArtists: List<Artist>
    )

    private data class FilteredLibrarySnapshot(
        val catalog: CatalogSnapshot,
        val songs: List<Song>,
        val searchSongs: List<Song>,
        val albums: List<Album>,
        val artists: List<Artist>,
        val showFavoritesOnly: Boolean,
        val debouncedQuery: String,
        val sortOption: SortOption
    )

    private val catalogFlow = combine(
        librarySongsFlow,
        songRepository.observeLikedSongIds()
    ) { cachedSongs, likedIds ->
        CatalogSnapshot(
            allSongs = cachedSongs,
            likedSongIds = likedIds,
            likedCount = cachedSongs.count { it.id in likedIds },
            allAlbums = buildAlbums(cachedSongs),
            allArtists = buildArtists(cachedSongs)
        )
    }.flowOn(computeDispatcher)

    private val showFavoritesOnlyFlow = controlState
        .map { it.showFavoritesOnly }
        .distinctUntilChanged()

    private val filteredLibraryFlow = combine(
        catalogFlow,
        sortPreferencesRepository.sortOption,
        debouncedSearchQuery,
        showFavoritesOnlyFlow
    ) { catalog, sortOption, debouncedQuery, showFavoritesOnly ->
        val cachedSongs = catalog.allSongs
        val likedIds = catalog.likedSongIds
        val trimmedQuery = debouncedQuery.trim()
        val scopedSongs = if (showFavoritesOnly) {
            cachedSongs.filter { it.id in likedIds }
        } else {
            cachedSongs
        }

        val filteredSongs = if (trimmedQuery.isEmpty()) {
            scopedSongs
        } else {
            scopedSongs.filter { song ->
                song.title.contains(trimmedQuery, ignoreCase = true) ||
                    song.artist.contains(trimmedQuery, ignoreCase = true) ||
                    song.album.contains(trimmedQuery, ignoreCase = true)
            }
        }

        val sortedSongs = sortSongs(filteredSongs, sortOption)

        val searchMatchedSongs = if (trimmedQuery.isEmpty()) {
            emptyList()
        } else {
            sortSongs(
                cachedSongs.filter { song ->
                    song.title.contains(trimmedQuery, ignoreCase = true) ||
                        song.artist.contains(trimmedQuery, ignoreCase = true) ||
                        song.album.contains(trimmedQuery, ignoreCase = true)
                },
                sortOption
            )
        }

        val filteredAlbums = if (trimmedQuery.isEmpty()) {
            catalog.allAlbums
        } else {
            catalog.allAlbums.filter { album ->
                album.name.contains(trimmedQuery, ignoreCase = true) ||
                    album.artist.contains(trimmedQuery, ignoreCase = true) ||
                    album.songs.any { it.title.contains(trimmedQuery, ignoreCase = true) }
            }
        }

        val filteredArtists = if (trimmedQuery.isEmpty()) {
            catalog.allArtists
        } else {
            catalog.allArtists.filter { artist ->
                artist.name.contains(trimmedQuery, ignoreCase = true) ||
                    artist.songs.any {
                        it.title.contains(trimmedQuery, ignoreCase = true) ||
                            it.album.contains(trimmedQuery, ignoreCase = true)
                    }
            }
        }

        FilteredLibrarySnapshot(
            catalog = catalog,
            songs = sortedSongs,
            searchSongs = searchMatchedSongs,
            albums = filteredAlbums,
            artists = filteredArtists,
            showFavoritesOnly = showFavoritesOnly,
            debouncedQuery = trimmedQuery,
            sortOption = sortOption
        )
    }.flowOn(computeDispatcher)

    private data class ExtraUiData(
        val settings: AppSettings,
        val recentPlays: List<RecentPlayRecord>,
        val listeningStats: ListeningStats,
        val recentSearches: List<String>,
        val playlists: List<Playlist>,
        val firstRoomEmission: Boolean
    )

    private val secondaryExtraFlow = combine(
        recentSearchesFlow,
        playlistsFlow,
        hasFirstRoomEmission
    ) { recentSearches, playlists, firstRoomEmission ->
        Triple(recentSearches, playlists, firstRoomEmission)
    }

    private val extraUiDataFlow = combine(
        settingsFlow,
        recentPlaysFlow,
        listeningStatsFlow,
        secondaryExtraFlow
    ) { settings, recents, stats, secondary ->
        ExtraUiData(
            settings = settings,
            recentPlays = recents,
            listeningStats = stats,
            recentSearches = secondary.first,
            playlists = secondary.second,
            firstRoomEmission = secondary.third
        )
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        filteredLibraryFlow,
        controlState,
        extraUiDataFlow
    ) { filtered, controls, extra ->
        val initialScanOrPermissionDone = if (controls.permissionState == PermissionState.GRANTED) {
            controls.hasCompletedInitialScan
        } else {
            true
        }
        val initialLoadComplete = extra.firstRoomEmission && initialScanOrPermissionDone
        val catalog = filtered.catalog
        LibraryUiState(
            permissionState = controls.permissionState,
            songs = filtered.songs,
            searchSongs = filtered.searchSongs,
            allSongs = catalog.allSongs,
            albums = filtered.albums,
            allAlbums = catalog.allAlbums,
            artists = filtered.artists,
            allArtists = catalog.allArtists,
            playlists = extra.playlists,
            likedSongIds = catalog.likedSongIds,
            likedCount = catalog.likedCount,
            showFavoritesOnly = filtered.showFavoritesOnly,
            totalCachedSongsCount = catalog.allSongs.size,
            searchQuery = controls.searchQuery,
            debouncedQuery = filtered.debouncedQuery,
            isSearchExpanded = controls.isSearchExpanded,
            sortOption = filtered.sortOption,
            isRefreshing = controls.isRefreshing,
            hasCompletedInitialScan = controls.hasCompletedInitialScan,
            hasCompletedInitialLoad = initialLoadComplete,
            errorMessage = controls.errorMessage,
            songForInfoDialog = controls.songForInfoDialog,
            queueFeedback = controls.queueFeedback,
            deviceFolders = controls.deviceFolders,
            isLoadingFolders = controls.isLoadingFolders,
            statusSnackbarMessage = controls.statusSnackbarMessage,
            settings = extra.settings,
            recentPlays = extra.recentPlays,
            listeningStats = extra.listeningStats,
            recentSearches = extra.recentSearches
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(
            permissionState = if (initialPermissionGranted) {
                PermissionState.GRANTED
            } else {
                PermissionState.RATIONALE
            },
            hasCompletedInitialLoad = false
        )
    )

    val hasCompletedInitialLoad: StateFlow<Boolean> = uiState
        .map { it.hasCompletedInitialLoad }
        .distinctUntilChanged()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = false
        )

    init {
        if (initialPermissionGranted) {
            playerController.connect()
            rescanLibrary()
        }
    }

    fun syncPermissionStatus(isGranted: Boolean) {
        val current = controlState.value.permissionState
        if (isGranted && current != PermissionState.GRANTED) {
            controlState.update {
                it.copy(
                    permissionState = PermissionState.GRANTED,
                    hasCompletedInitialScan = false,
                    errorMessage = null
                )
            }
            playerController.connect()
            rescanLibrary()
        } else if (!isGranted && current == PermissionState.GRANTED) {
            activeScanJob?.cancel()
            activeScanJob = null
            controlState.update {
                it.copy(
                    permissionState = PermissionState.RATIONALE,
                    isRefreshing = false,
                    isSearchExpanded = false,
                    searchQuery = "",
                    songForInfoDialog = null,
                    errorMessage = null
                )
            }
            rawSearchQuery.value = ""
        }
    }

    fun onPermissionResult(isGranted: Boolean) {
        if (isGranted) {
            controlState.update {
                it.copy(
                    permissionState = PermissionState.GRANTED,
                    errorMessage = null
                )
            }
            playerController.connect()
            rescanLibrary()
        } else {
            controlState.update {
                it.copy(permissionState = PermissionState.DENIED)
            }
        }
    }

    fun rescanLibrary(showFeedbackSnackbar: Boolean = false) {
        if (controlState.value.permissionState != PermissionState.GRANTED) return
        if (activeScanJob?.isActive == true) return

        activeScanJob = viewModelScope.launch {
            controlState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = songRepository.rescanDeviceAudio()
            if (result.isSuccess) {
                val validIds = runCatching {
                    songRepository.observeSongs().first().map { it.id }.toSet()
                }.getOrNull()
                if (validIds != null) {
                    playerController.reconcileLibrarySongs(validIds)
                }
            }
            controlState.update { state ->
                result.fold(
                    onSuccess = { count ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            errorMessage = null,
                            statusSnackbarMessage = if (showFeedbackSnackbar) {
                                "Scanned $count local tracks"
                            } else {
                                state.statusSnackbarMessage
                            }
                        )
                    },
                    onFailure = { throwable ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            errorMessage = throwable.localizedMessage ?: "Failed to scan local audio"
                        )
                    }
                )
            }
        }
    }

    fun onClearStatusSnackbar() {
        controlState.update { it.copy(statusSnackbarMessage = null) }
    }

    fun onUpdateDisplayName(name: String) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setDisplayName(name)
        }
    }

    fun onUpdateAvatarAccent(index: Int) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setAvatarAccentIndex(index)
        }
    }

    fun onSetGaplessPlayback(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setGaplessPlayback(enabled)
        }
    }

    fun onSetCrossfadeSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setCrossfadeSeconds(seconds)
        }
    }

    fun onSetAutoplaySimilarTracks(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setAutoplaySimilarTracks(enabled)
        }
    }

    fun onSetAudioFocusAndHeadset(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setAudioFocusAndHeadset(enabled)
        }
    }

    fun onSetPlaybackSpeed(speed: Float) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setPlaybackSpeed(speed)
        }
    }

    fun onSetMinTrackDurationSeconds(seconds: Int) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setMinTrackDurationSeconds(seconds)
            activeScanJob?.cancel()
            activeScanJob = null
            rescanLibrary(showFeedbackSnackbar = true)
        }
    }

    fun onLoadDeviceFolders() {
        viewModelScope.launch {
            controlState.update { it.copy(isLoadingFolders = true) }
            val result = songRepository.scanDeviceFolders()
            controlState.update { state ->
                state.copy(
                    isLoadingFolders = false,
                    deviceFolders = result.getOrDefault(emptyList())
                )
            }
        }
    }

    fun onToggleExcludedFolder(folderPath: String) {
        viewModelScope.launch {
            settingsPreferencesRepository?.toggleExcludedFolder(folderPath)
            val refreshed = songRepository.scanDeviceFolders().getOrNull()
            if (refreshed != null) {
                controlState.update { it.copy(deviceFolders = refreshed) }
            }
            activeScanJob?.cancel()
            activeScanJob = null
            rescanLibrary(showFeedbackSnackbar = false)
        }
    }

    fun onClearCacheAndRescan() {
        if (controlState.value.permissionState != PermissionState.GRANTED) return
        activeScanJob?.cancel()
        activeScanJob = viewModelScope.launch {
            controlState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = songRepository.clearCacheAndRescan()
            if (result.isSuccess) {
                val validIds = runCatching {
                    songRepository.observeSongs().first().map { it.id }.toSet()
                }.getOrNull()
                if (validIds != null) {
                    playerController.reconcileLibrarySongs(validIds)
                }
            }
            controlState.update { state ->
                result.fold(
                    onSuccess = { count ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            statusSnackbarMessage = "Cache cleared • Found $count tracks"
                        )
                    },
                    onFailure = { throwable ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            errorMessage = throwable.localizedMessage ?: "Failed to rescan library"
                        )
                    }
                )
            }
        }
    }

    fun onSetThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setThemeMode(mode)
        }
    }

    fun onSetDynamicSystemColors(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setDynamicSystemColors(enabled)
        }
    }

    fun onSetBlurIntensity(intensity: BlurIntensity) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setBlurIntensity(intensity)
        }
    }

    fun onSetDynamicAlbumArtColors(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setDynamicAlbumArtColors(enabled)
        }
    }

    fun onSetKeepScreenOnNowPlaying(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setKeepScreenOnNowPlaying(enabled)
        }
    }

    fun onSetPrivateSession(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setPrivateSession(enabled)
        }
    }

    fun onSetEqualizerEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setEqualizerEnabled(enabled)
        }
    }

    fun onSelectEqualizerPreset(preset: EqualizerPresetOption) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setEqualizerPreset(preset)
        }
    }

    fun onSetEqualizerBandLevel(bandIndex: Int, levelMb: Int) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setEqualizerBandLevel(bandIndex, levelMb)
        }
    }

    fun onSetBassBoostStrength(strength: Int) {
        viewModelScope.launch {
            settingsPreferencesRepository?.setBassBoostStrength(strength)
        }
    }

    fun onClearListeningHistoryAndStats() {
        viewModelScope.launch {
            listeningHistoryRepository?.clearAllHistoryAndStats()
            controlState.update {
                it.copy(statusSnackbarMessage = "Listening history and stats cleared")
            }
        }
    }

    fun onPlayRecentRecord(record: RecentPlayRecord) {
        val state = uiState.value
        val library = state.allSongs.ifEmpty { state.songs }
        val matched = library.firstOrNull { it.id == record.songId } ?: Song(
            id = record.songId,
            title = record.title,
            artist = record.artist,
            album = record.album,
            durationMs = record.durationMs,
            albumArtUri = record.albumArtUri,
            contentUri = record.contentUri
        )
        val queue = if (library.any { it.id == matched.id }) library else listOf(matched)
        playerController.play(matched, queue, "Recents")
    }

    fun onPlayStatSong(stat: MostPlayedSongStat) {
        val state = uiState.value
        val library = state.allSongs.ifEmpty { state.songs }
        val matched = library.firstOrNull { it.id == stat.songId } ?: return
        playerController.play(matched, library, "Most Played")
    }

    fun onOpenSearch() {
        controlState.update { it.copy(isSearchExpanded = true) }
    }

    fun onCloseSearch() {
        rawSearchQuery.value = ""
        controlState.update { it.copy(isSearchExpanded = false, searchQuery = "") }
    }

    fun onSearchQueryChange(query: String) {
        rawSearchQuery.value = query
        controlState.update { it.copy(searchQuery = query) }
    }

    fun onCommitRecentSearch(query: String = controlState.value.searchQuery) {
        val cleaned = query.trim()
        if (cleaned.length < 2) return
        viewModelScope.launch {
            if (searchHistoryRepository != null) {
                searchHistoryRepository.addSearchQuery(cleaned)
            } else {
                fallbackRecentSearches.update { current ->
                    val updated = current.filterNot { it.equals(cleaned, ignoreCase = true) }
                    (listOf(cleaned) + updated).take(10)
                }
            }
        }
    }

    fun onRemoveRecentSearch(query: String) {
        viewModelScope.launch {
            if (searchHistoryRepository != null) {
                searchHistoryRepository.removeSearchQuery(query)
            } else {
                fallbackRecentSearches.update { current ->
                    current.filterNot { it.equals(query, ignoreCase = true) }
                }
            }
        }
    }

    fun onClearRecentSearches() {
        viewModelScope.launch {
            if (searchHistoryRepository != null) {
                searchHistoryRepository.clearSearchHistory()
            } else {
                fallbackRecentSearches.value = emptyList()
            }
        }
    }

    fun onSortOptionChange(option: SortOption) {
        viewModelScope.launch {
            sortPreferencesRepository.setSortOption(option)
        }
    }

    fun onToggleFavoritesFilter(showFavoritesOnly: Boolean) {
        controlState.update { it.copy(showFavoritesOnly = showFavoritesOnly) }
    }

    fun onToggleFavorite(song: Song, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val isNowLiked = songRepository.toggleLikeSong(song.id)
            onResult(isNowLiked)
        }
    }

    fun onSongClick(
        song: Song,
        queue: List<Song> = uiState.value.songs,
        playbackSource: String? = null
    ) {
        val resolvedSource = playbackSource ?: resolveActiveSongsContextSource()
        playerController.play(song, queue, resolvedSource)
    }

    fun onPlayAll(
        songs: List<Song>,
        playbackSource: String = PlayerState.DEFAULT_PLAYBACK_SOURCE
    ) {
        if (songs.isEmpty()) return
        playerController.play(songs.first(), songs, playbackSource)
    }

    fun pauseMusicPlayback() {
        playerController.pause()
    }

    fun onShuffleAll() {
        val state = uiState.value
        val useFavorites = state.showFavoritesOnly && state.songs.isNotEmpty()
        val pool = if (useFavorites) state.songs else state.allSongs.ifEmpty { state.songs }
        if (pool.isEmpty()) return
        val shuffled = pool.shuffled()
        val source = if (useFavorites) "Favorites" else "Shuffle All"
        playerController.play(shuffled.first(), shuffled, source)
    }

    fun onPlayPlaylist(playlist: Playlist, shuffle: Boolean = false) {
        if (playlist.songs.isEmpty()) return
        val queue = if (shuffle) playlist.songs.shuffled() else playlist.songs
        playerController.play(queue.first(), queue, playlist.name)
    }

    fun onPlayPlaylistSong(playlist: Playlist, song: Song) {
        if (playlist.songs.isEmpty()) return
        playerController.play(song, playlist.songs, playlist.name)
    }

    fun onCreatePlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            if (playlistRepository != null) {
                playlistRepository.createPlaylist(trimmed)
            } else {
                val created = Playlist(
                    id = nextFallbackPlaylistId++,
                    name = trimmed,
                    createdAt = System.currentTimeMillis(),
                    songs = emptyList()
                )
                fallbackPlaylists.update { listOf(created) + it }
            }
            controlState.update {
                it.copy(statusSnackbarMessage = "Created \"$trimmed\"")
            }
        }
    }

    fun onRenamePlaylist(playlistId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            if (playlistRepository != null) {
                playlistRepository.renamePlaylist(playlistId, trimmed)
            } else {
                fallbackPlaylists.update { list ->
                    list.map { if (it.id == playlistId) it.copy(name = trimmed) else it }
                }
            }
            controlState.update {
                it.copy(statusSnackbarMessage = "Renamed to \"$trimmed\"")
            }
        }
    }

    fun onDeletePlaylist(playlist: Playlist) {
        viewModelScope.launch {
            if (playlistRepository != null) {
                playlistRepository.deletePlaylist(playlist.id)
            } else {
                fallbackPlaylists.update { list -> list.filterNot { it.id == playlist.id } }
            }
            controlState.update {
                it.copy(statusSnackbarMessage = "Deleted \"${playlist.name}\"")
            }
        }
    }

    fun onAddSongToPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch {
            if (playlistRepository != null) {
                val result = playlistRepository.addSongToPlaylist(playlistId, song.id) ?: return@launch
                val msg = when (result.outcome) {
                    AddToPlaylistOutcome.ADDED -> "Added to ${result.playlistName}"
                    AddToPlaylistOutcome.ALREADY_EXISTS -> "Already in ${result.playlistName}"
                    AddToPlaylistOutcome.PLAYLIST_NOT_FOUND -> return@launch
                }
                controlState.update { it.copy(statusSnackbarMessage = msg) }
            } else {
                var feedbackMsg: String? = null
                fallbackPlaylists.update { list ->
                    list.map { pl ->
                        if (pl.id != playlistId) {
                            pl
                        } else if (pl.songs.any { it.id == song.id }) {
                            feedbackMsg = "Already in ${pl.name}"
                            pl
                        } else {
                            feedbackMsg = "Added to ${pl.name}"
                            pl.copy(songs = pl.songs + song)
                        }
                    }
                }
                feedbackMsg?.let { msg ->
                    controlState.update { it.copy(statusSnackbarMessage = msg) }
                }
            }
        }
    }

    fun onCreatePlaylistAndAddSong(name: String, song: Song) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            if (playlistRepository != null) {
                playlistRepository.createPlaylistAndAddSong(trimmed, song.id)
            } else {
                val created = Playlist(
                    id = nextFallbackPlaylistId++,
                    name = trimmed,
                    createdAt = System.currentTimeMillis(),
                    songs = listOf(song)
                )
                fallbackPlaylists.update { listOf(created) + it }
            }
            controlState.update {
                it.copy(statusSnackbarMessage = "Added to $trimmed")
            }
        }
    }

    fun onReorderPlaylistSongs(playlistId: Long, orderedSongIds: List<Long>) {
        viewModelScope.launch {
            if (playlistRepository != null) {
                playlistRepository.reorderPlaylistSongs(playlistId, orderedSongIds)
            } else {
                fallbackPlaylists.update { list ->
                    list.map { pl ->
                        if (pl.id != playlistId) {
                            pl
                        } else {
                            val byId = pl.songs.associateBy { it.id }
                            pl.copy(songs = orderedSongIds.mapNotNull { byId[it] })
                        }
                    }
                }
            }
        }
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, song: Song): RemovedPlaylistSong? {
        if (playlistRepository != null) {
            return playlistRepository.removeSongFromPlaylist(playlistId, song)
        }
        var removed: RemovedPlaylistSong? = null
        fallbackPlaylists.update { list ->
            list.map { pl ->
                if (pl.id != playlistId) {
                    pl
                } else {
                    val idx = pl.songs.indexOfFirst { it.id == song.id }
                    if (idx < 0) {
                        pl
                    } else {
                        removed = RemovedPlaylistSong(pl.id, pl.name, song, idx)
                        pl.copy(songs = pl.songs.filterNot { it.id == song.id })
                    }
                }
            }
        }
        return removed
    }

    fun onRestoreSongToPlaylist(removed: RemovedPlaylistSong) {
        viewModelScope.launch {
            if (playlistRepository != null) {
                playlistRepository.restoreSongToPlaylist(removed)
            } else {
                fallbackPlaylists.update { list ->
                    list.map { pl ->
                        if (pl.id != removed.playlistId) {
                            pl
                        } else {
                            val mutable = pl.songs.filterNot { it.id == removed.song.id }.toMutableList()
                            mutable.add(removed.originalPosition.coerceIn(0, mutable.size), removed.song)
                            pl.copy(songs = mutable)
                        }
                    }
                }
            }
        }
    }

    private fun resolveActiveSongsContextSource(): String {
        val state = uiState.value
        return when {
            state.debouncedQuery.isNotBlank() -> "Search Results"
            state.showFavoritesOnly -> "Favorites"
            else -> PlayerState.DEFAULT_PLAYBACK_SOURCE
        }
    }

    fun onPlayNext(song: Song) {
        playerController.playNext(song)
        controlState.update {
            it.copy(queueFeedback = QueueFeedback(song.title, QueueFeedbackType.PLAY_NEXT))
        }
    }

    fun onAddToQueue(song: Song) {
        playerController.addToQueue(song)
        controlState.update {
            it.copy(queueFeedback = QueueFeedback(song.title, QueueFeedbackType.ADDED_TO_QUEUE))
        }
    }

    fun onShowSongInfo(song: Song) {
        controlState.update { it.copy(songForInfoDialog = song) }
        viewModelScope.launch {
            val enriched = songRepository.enrichSongMetadata(song)
            controlState.update { current ->
                if (current.songForInfoDialog?.id == song.id) {
                    current.copy(songForInfoDialog = enriched)
                } else {
                    current
                }
            }
        }
    }

    fun onDismissSongInfo() {
        controlState.update { it.copy(songForInfoDialog = null) }
    }

    fun onSongDeletedFromDevice(
        song: Song,
        successMessage: String = "Song deleted"
    ) {
        playerController.removeSongFromQueuePermanently(song.id)
        viewModelScope.launch {
            songRepository.purgeDeletedSong(song.id)
            if (playlistRepository == null) {
                fallbackPlaylists.update { list ->
                    list.map { playlist ->
                        playlist.copy(songs = playlist.songs.filterNot { it.id == song.id })
                    }
                }
            }
            controlState.update { current ->
                current.copy(
                    songForInfoDialog = if (current.songForInfoDialog?.id == song.id) {
                        null
                    } else {
                        current.songForInfoDialog
                    },
                    statusSnackbarMessage = successMessage
                )
            }
        }
    }

    fun onSongDeleteFailed(failureMessage: String = "Could not delete") {
        controlState.update { it.copy(statusSnackbarMessage = failureMessage) }
    }

    fun onClearQueueFeedback() {
        controlState.update { it.copy(queueFeedback = null) }
    }

    fun onTogglePlayPause() {
        playerController.togglePlayPause()
    }

    fun onNextTrack() {
        playerController.next()
    }

    fun onPreviousTrack() {
        playerController.previous()
    }

    fun onSeekTo(positionMs: Long) {
        playerController.seekTo(positionMs)
    }

    fun onStopPlayback() {
        playerController.stop()
    }

    fun onToggleShuffle() {
        playerController.toggleShuffle()
    }

    fun onCycleRepeatMode() {
        playerController.cycleRepeatMode()
    }

    fun onPlayQueueItem(queueId: Long) {
        playerController.playQueueItem(queueId)
    }

    fun onMoveQueueItem(fromOrderedIndex: Int, toOrderedIndex: Int) {
        playerController.moveQueueItem(fromOrderedIndex, toOrderedIndex)
    }

    fun onRemoveQueueItem(queueId: Long): RemovedQueueItem? {
        return playerController.removeQueueItem(queueId)
    }

    fun onRestoreQueueItem(removed: RemovedQueueItem) {
        playerController.restoreQueueItem(removed)
    }

    fun onClearQueue() {
        playerController.clearQueue()
    }

    fun onSetSleepTimerMinutes(minutes: Int) {
        playerController.setSleepTimerMinutes(minutes)
    }

    fun onSetSleepTimerEndOfTrack() {
        playerController.setSleepTimerEndOfTrack()
    }

    fun onCancelSleepTimer() {
        playerController.cancelSleepTimer()
    }

    fun onSelectAudioOutputDevice(deviceId: Int?) {
        playerController.setAudioOutputDevice(deviceId)
    }

    suspend fun loadLyrics(song: Song): SongLyrics {
        return lyricsLoader?.loadLyrics(song) ?: SongLyrics.None
    }

    fun persistPlaybackState() {
        playerController.persistCurrentState()
    }

    fun refreshPlaybackPosition() {
        playerController.refreshPosition()
    }

    fun clearPlaybackError() {
        playerController.clearError()
    }

    private fun sortSongs(songs: List<Song>, option: SortOption): List<Song> {
        return when (option) {
            SortOption.TITLE_ASC -> songs.sortedBy { it.title.lowercase() }
            SortOption.TITLE_DESC -> songs.sortedByDescending { it.title.lowercase() }
            SortOption.ARTIST -> songs.sortedWith(
                compareBy<Song> { it.artist.lowercase() }
                    .thenBy { it.album.lowercase() }
                    .thenBy { it.title.lowercase() }
            )
            SortOption.ALBUM -> songs.sortedWith(
                compareBy<Song> { it.album.lowercase() }
                    .thenBy { it.title.lowercase() }
            )
            SortOption.DATE_ADDED -> songs.sortedWith(
                compareByDescending<Song> { it.dateAddedSeconds }
                    .thenBy { it.title.lowercase() }
            )
            SortOption.DURATION -> songs.sortedWith(
                compareByDescending<Song> { it.durationMs }
                    .thenBy { it.title.lowercase() }
            )
        }
    }

    private fun buildAlbums(songs: List<Song>): List<Album> {
        if (songs.isEmpty()) return emptyList()
        return songs
            .groupBy { it.album.trim().ifBlank { "Unknown Album" }.lowercase() }
            .map { (normalizedKey, groupSongs) ->
                val sortedSongs = groupSongs.sortedBy { it.title.lowercase() }
                val displayName = sortedSongs.first().album.trim().ifBlank { "Unknown Album" }
                val distinctArtists = sortedSongs.map { it.artist }.distinct()
                val albumArtist = if (distinctArtists.size == 1) {
                    distinctArtists.first()
                } else {
                    "Various Artists"
                }
                val coverArt = sortedSongs.firstNotNullOfOrNull { it.albumArtUri }
                Album(
                    key = normalizedKey,
                    name = displayName,
                    artist = albumArtist,
                    albumArtUri = coverArt,
                    songs = sortedSongs
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    private fun buildArtists(songs: List<Song>): List<Artist> {
        if (songs.isEmpty()) return emptyList()
        return songs
            .groupBy { it.artist.trim().ifBlank { "Unknown Artist" }.lowercase() }
            .map { (normalizedKey, groupSongs) ->
                val sortedSongs = groupSongs.sortedWith(
                    compareBy<Song> { it.album.lowercase() }.thenBy { it.title.lowercase() }
                )
                val displayName = sortedSongs.first().artist.trim().ifBlank { "Unknown Artist" }
                val avatarArt = sortedSongs.firstNotNullOfOrNull { it.albumArtUri }
                val albumCount = sortedSongs
                    .map { it.album.trim().ifBlank { "Unknown Album" }.lowercase() }
                    .distinct()
                    .size
                Artist(
                    key = normalizedKey,
                    name = displayName,
                    avatarUri = avatarArt,
                    albumCount = albumCount,
                    songs = sortedSongs
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    companion object {
        fun provideFactory(
            songRepository: SongRepository,
            sortPreferencesRepository: SortPreferencesRepository,
            playerController: PlayerController,
            lyricsLoader: LocalLyricsLoader? = null,
            settingsPreferencesRepository: SettingsPreferencesRepository? = null,
            listeningHistoryRepository: ListeningHistoryRepository? = null,
            searchHistoryRepository: SearchHistoryRepository? = null,
            playlistRepository: PlaylistRepository? = null,
            initialPermissionGranted: Boolean
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    songRepository = songRepository,
                    sortPreferencesRepository = sortPreferencesRepository,
                    playerController = playerController,
                    lyricsLoader = lyricsLoader,
                    settingsPreferencesRepository = settingsPreferencesRepository,
                    listeningHistoryRepository = listeningHistoryRepository,
                    searchHistoryRepository = searchHistoryRepository,
                    playlistRepository = playlistRepository,
                    initialPermissionGranted = initialPermissionGranted,
                    computeDispatcher = Dispatchers.Default
                ) as T
            }
        }
    }
}
