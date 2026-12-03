package com.vgm.player.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vgm.player.data.lyrics.LocalLyricsLoader
import com.vgm.player.data.preferences.SearchHistoryRepository
import com.vgm.player.data.preferences.SettingsPreferencesRepository
import com.vgm.player.data.preferences.SortPreferencesRepository
import com.vgm.player.data.repository.ListeningHistoryRepository
import com.vgm.player.domain.model.AppSettings
import com.vgm.player.domain.model.AppThemeMode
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
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val deferInitialBackgroundWork: Boolean = false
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

    private data class ExtraUiData(
        val settings: AppSettings,
        val recentPlays: List<RecentPlayRecord>,
        val listeningStats: ListeningStats,
        val recentSearches: List<String>,
        val playlists: List<Playlist>,
        val firstRoomEmission: Boolean
    )

    private val controlState = MutableStateFlow(
        InternalControlState(
            permissionState = if (initialPermissionGranted) PermissionState.GRANTED else PermissionState.RATIONALE
        )
    )

    private val rawSearchQuery = MutableStateFlow("")
    private val debouncedSearchQuery = rawSearchQuery
        .debounce { query -> if (query.isBlank()) 0L else 200L }
        .distinctUntilChanged()

    private val catalogPipeline = LibraryCatalogPipeline()
    private var activeScanJob: Job? = null
    private var hasStartedInitialBackgroundWork = false

    val playerState: StateFlow<PlayerState> = playerController.playerState
    val playbackPositionMs: StateFlow<Long> = playerController.playbackPositionMs

    private val hasFirstRoomEmission = MutableStateFlow(false)
    private val librarySongsFlow = songRepository.observeSongs()
        .onEach { hasFirstRoomEmission.value = true }
    private val fallbackRecentSearches = MutableStateFlow<List<String>>(emptyList())
    private val recentSearchesFlow = searchHistoryRepository?.recentSearches ?: fallbackRecentSearches
    private val fallbackPlaylists = MutableStateFlow<List<Playlist>>(emptyList())
    private val playlistsFlow = playlistRepository?.observePlaylists(librarySongsFlow) ?: fallbackPlaylists
    private val settingsFlow = settingsPreferencesRepository?.settings ?: flowOf(AppSettings())
    private val recentPlaysFlow = listeningHistoryRepository?.observeRecentPlays() ?: flowOf(emptyList())
    private val listeningStatsFlow = listeningHistoryRepository?.observeListeningStats(
        librarySongsFlow.map { it.size }
    ) ?: librarySongsFlow.map { songs -> ListeningStats(totalTracksInLibrary = songs.size) }

    private val secondaryActions = LibrarySecondaryActions(
        scope = viewModelScope,
        settingsPreferencesRepository = settingsPreferencesRepository,
        listeningHistoryRepository = listeningHistoryRepository,
        searchHistoryRepository = searchHistoryRepository,
        playlistRepository = playlistRepository,
        fallbackRecentSearches = fallbackRecentSearches,
        fallbackPlaylists = fallbackPlaylists,
        onStatusMessage = { msg -> controlState.update { it.copy(statusSnackbarMessage = msg) } }
    )

    private val catalogFlow = combine(
        librarySongsFlow,
        songRepository.observeLikedSongIds()
    ) { cachedSongs, likedIds ->
        catalogPipeline.computeCatalog(cachedSongs, likedIds)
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
        catalogPipeline.computeFiltered(catalog, sortOption, debouncedQuery, showFavoritesOnly)
    }.flowOn(computeDispatcher)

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
            recentSearches = extra.recentSearches,
            alphabetIndexMap = filtered.alphabetIndexMap
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(
            permissionState = if (initialPermissionGranted) PermissionState.GRANTED else PermissionState.RATIONALE,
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
        if (initialPermissionGranted && !deferInitialBackgroundWork) {
            startDeferredStartupWorkIfNeeded()
        }
    }

    /**
     * Starts non-critical background startup work (MediaController connection and incremental
     * MediaStore rescan) after the first frame so Room cached songs render immediately on cold start.
     */
    fun startDeferredStartupWorkIfNeeded() {
        if (hasStartedInitialBackgroundWork) return
        if (controlState.value.permissionState != PermissionState.GRANTED) return
        hasStartedInitialBackgroundWork = true
        playerController.connect()
        rescanLibrary()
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
            hasStartedInitialBackgroundWork = true
            playerController.connect()
            rescanLibrary()
        } else if (!isGranted && current == PermissionState.GRANTED) {
            activeScanJob?.cancel()
            activeScanJob = null
            hasStartedInitialBackgroundWork = false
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
                it.copy(permissionState = PermissionState.GRANTED, errorMessage = null)
            }
            hasStartedInitialBackgroundWork = true
            playerController.connect()
            rescanLibrary()
        } else {
            controlState.update { it.copy(permissionState = PermissionState.DENIED) }
        }
    }

    fun rescanLibrary(
        showFeedbackSnackbar: Boolean = false,
        scannedCountMessage: ((Int) -> String)? = null,
        scanErrorMessage: String? = null
    ) {
        if (controlState.value.permissionState != PermissionState.GRANTED) return
        if (activeScanJob?.isActive == true) return
        activeScanJob = viewModelScope.launch {
            controlState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = songRepository.rescanDeviceAudio()
            reconcileQueueAfterScan(result)
            controlState.update { state ->
                result.fold(
                    onSuccess = { count ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            errorMessage = null,
                            statusSnackbarMessage = if (showFeedbackSnackbar) {
                                scannedCountMessage?.invoke(count) ?: "Scanned $count local tracks"
                            } else {
                                state.statusSnackbarMessage
                            }
                        )
                    },
                    onFailure = { throwable ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            errorMessage = throwable.localizedMessage ?: scanErrorMessage ?: "Failed to scan local audio"
                        )
                    }
                )
            }
        }
    }

    fun onClearCacheAndRescan(
        foundCountMessage: ((Int) -> String)? = null,
        rescanErrorMessage: String? = null
    ) {
        if (controlState.value.permissionState != PermissionState.GRANTED) return
        activeScanJob?.cancel()
        activeScanJob = viewModelScope.launch {
            controlState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = songRepository.clearCacheAndRescan()
            reconcileQueueAfterScan(result)
            controlState.update { state ->
                result.fold(
                    onSuccess = { count ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            statusSnackbarMessage = foundCountMessage?.invoke(count)
                                ?: "Cache cleared • Found $count tracks"
                        )
                    },
                    onFailure = { throwable ->
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            errorMessage = throwable.localizedMessage ?: rescanErrorMessage ?: "Failed to rescan library"
                        )
                    }
                )
            }
        }
    }

    private suspend fun reconcileQueueAfterScan(result: Result<Int>) {
        if (!result.isSuccess) return
        val validIds = runCatching {
            songRepository.observeSongs().first().mapTo(HashSet()) { it.id }
        }.getOrNull()
        if (validIds != null) {
            playerController.reconcileLibrarySongs(validIds)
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

    fun onClearStatusSnackbar() { controlState.update { it.copy(statusSnackbarMessage = null) } }
    fun onUpdateDisplayName(name: String) = secondaryActions.updateDisplayName(name)
    fun onUpdateAvatarAccent(index: Int) = secondaryActions.updateAvatarAccent(index)
    fun onSetGaplessPlayback(enabled: Boolean) = secondaryActions.setGaplessPlayback(enabled)
    fun onSetCrossfadeSeconds(seconds: Int) = secondaryActions.setCrossfadeSeconds(seconds)
    fun onSetAutoplaySimilarTracks(enabled: Boolean) = secondaryActions.setAutoplaySimilarTracks(enabled)
    fun onSetAudioFocusAndHeadset(enabled: Boolean) = secondaryActions.setAudioFocusAndHeadset(enabled)
    fun onSetPlaybackSpeed(speed: Float) = secondaryActions.setPlaybackSpeed(speed)
    fun onSetThemeMode(mode: AppThemeMode) = secondaryActions.setThemeMode(mode)
    fun onSetDynamicSystemColors(enabled: Boolean) = secondaryActions.setDynamicSystemColors(enabled)
    fun onSetBlurIntensity(intensity: BlurIntensity) = secondaryActions.setBlurIntensity(intensity)
    fun onSetDynamicAlbumArtColors(enabled: Boolean) = secondaryActions.setDynamicAlbumArtColors(enabled)
    fun onSetKeepScreenOnNowPlaying(enabled: Boolean) = secondaryActions.setKeepScreenOnNowPlaying(enabled)
    fun onSetPrivateSession(enabled: Boolean) = secondaryActions.setPrivateSession(enabled)
    fun onSetEqualizerEnabled(enabled: Boolean) = secondaryActions.setEqualizerEnabled(enabled)
    fun onSelectEqualizerPreset(preset: EqualizerPresetOption) = secondaryActions.selectEqualizerPreset(preset)
    fun onSetEqualizerBandLevel(bandIndex: Int, levelMb: Int) = secondaryActions.setEqualizerBandLevel(bandIndex, levelMb)
    fun onSetBassBoostStrength(strength: Int) = secondaryActions.setBassBoostStrength(strength)
    fun onClearListeningHistoryAndStats(
        clearedMessage: String = "Listening history and stats cleared"
    ) = secondaryActions.clearListeningHistoryAndStats(clearedMessage)
    fun onResetAllSettings(
        feedbackMessage: String = "Settings reset to default"
    ) {
        viewModelScope.launch {
            val previousSettings = uiState.value.settings
            val shouldRescanLibrary =
                previousSettings.minTrackDurationSeconds != AppSettings.DEFAULT_MIN_DURATION_SECONDS ||
                    previousSettings.excludedFolders.isNotEmpty()
            settingsPreferencesRepository?.resetAllToDefaults()
            sortPreferencesRepository.resetToDefault()
            controlState.update { it.copy(statusSnackbarMessage = feedbackMessage) }
            if (shouldRescanLibrary && controlState.value.permissionState == PermissionState.GRANTED) {
                activeScanJob?.cancel()
                activeScanJob = null
                rescanLibrary(showFeedbackSnackbar = false)
            }
        }
    }
    fun onCommitRecentSearch(query: String = controlState.value.searchQuery) = secondaryActions.commitRecentSearch(query)
    fun onRemoveRecentSearch(query: String) = secondaryActions.removeRecentSearch(query)
    fun onClearRecentSearches() = secondaryActions.clearRecentSearches()
    fun onCreatePlaylist(
        name: String,
        createdMessage: ((String) -> String)? = null
    ) = secondaryActions.createPlaylist(name, createdMessage)
    fun onRenamePlaylist(
        playlistId: Long,
        newName: String,
        renamedMessage: ((String) -> String)? = null
    ) = secondaryActions.renamePlaylist(playlistId, newName, renamedMessage)
    fun onDeletePlaylist(
        playlist: Playlist,
        deletedMessage: ((String) -> String)? = null
    ) = secondaryActions.deletePlaylist(playlist, deletedMessage)
    fun onAddSongToPlaylist(
        playlistId: Long,
        song: Song,
        addedMessage: ((String) -> String)? = null,
        alreadyExistsMessage: ((String) -> String)? = null
    ) = secondaryActions.addSongToPlaylist(playlistId, song, addedMessage, alreadyExistsMessage)
    fun onCreatePlaylistAndAddSong(
        name: String,
        song: Song,
        addedMessage: ((String) -> String)? = null
    ) = secondaryActions.createPlaylistAndAddSong(name, song, addedMessage)
    fun onReorderPlaylistSongs(playlistId: Long, orderedSongIds: List<Long>) = secondaryActions.reorderPlaylistSongs(playlistId, orderedSongIds)
    suspend fun removeSongFromPlaylist(playlistId: Long, song: Song): RemovedPlaylistSong? = secondaryActions.removeSongFromPlaylist(playlistId, song)
    fun onRestoreSongToPlaylist(removed: RemovedPlaylistSong) = secondaryActions.restoreSongToPlaylist(removed)

    fun onOpenSearch() { controlState.update { it.copy(isSearchExpanded = true) } }
    fun onCloseSearch() {
        rawSearchQuery.value = ""
        controlState.update { it.copy(isSearchExpanded = false, searchQuery = "") }
    }
    fun onSearchQueryChange(query: String) {
        rawSearchQuery.value = query
        controlState.update { it.copy(searchQuery = query) }
    }
    fun onSortOptionChange(option: SortOption) { viewModelScope.launch { sortPreferencesRepository.setSortOption(option) } }
    fun onToggleFavoritesFilter(showFavoritesOnly: Boolean) { controlState.update { it.copy(showFavoritesOnly = showFavoritesOnly) } }
    fun onToggleFavorite(song: Song, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch { onResult(songRepository.toggleLikeSong(song.id)) }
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

    fun onSongClick(song: Song, queue: List<Song> = uiState.value.songs, playbackSource: String? = null) {
        val state = uiState.value
        val resolvedSource = playbackSource ?: when {
            state.debouncedQuery.isNotBlank() -> "Search Results"
            state.showFavoritesOnly -> "Favorites"
            else -> PlayerState.DEFAULT_PLAYBACK_SOURCE
        }
        playerController.play(song, queue, resolvedSource)
    }

    fun onPlayAll(songs: List<Song>, playbackSource: String = PlayerState.DEFAULT_PLAYBACK_SOURCE) {
        if (songs.isNotEmpty()) playerController.play(songs.first(), songs, playbackSource)
    }

    fun pauseMusicPlayback() = playerController.pause()

    fun onShuffleAll() {
        val state = uiState.value
        val useFavorites = state.showFavoritesOnly && state.songs.isNotEmpty()
        val pool = if (useFavorites) state.songs else state.allSongs.ifEmpty { state.songs }
        if (pool.isEmpty()) return
        val shuffled = pool.shuffled()
        playerController.play(shuffled.first(), shuffled, if (useFavorites) "Favorites" else "Shuffle All")
    }

    fun onPlayPlaylist(playlist: Playlist, shuffle: Boolean = false) {
        if (playlist.songs.isEmpty()) return
        val queue = if (shuffle) playlist.songs.shuffled() else playlist.songs
        playerController.play(queue.first(), queue, playlist.name)
    }

    fun onPlayPlaylistSong(playlist: Playlist, song: Song) {
        if (playlist.songs.isNotEmpty()) playerController.play(song, playlist.songs, playlist.name)
    }

    fun onPlayNext(song: Song) {
        playerController.playNext(song)
        controlState.update { it.copy(queueFeedback = QueueFeedback(song.title, QueueFeedbackType.PLAY_NEXT)) }
    }

    fun onAddToQueue(song: Song) {
        playerController.addToQueue(song)
        controlState.update { it.copy(queueFeedback = QueueFeedback(song.title, QueueFeedbackType.ADDED_TO_QUEUE)) }
    }

    fun onShowSongInfo(song: Song) {
        controlState.update { it.copy(songForInfoDialog = song) }
        viewModelScope.launch {
            val enriched = songRepository.enrichSongMetadata(song)
            controlState.update { current ->
                if (current.songForInfoDialog?.id == song.id) current.copy(songForInfoDialog = enriched) else current
            }
        }
    }

    fun onDismissSongInfo() { controlState.update { it.copy(songForInfoDialog = null) } }

    fun onSongDeletedFromDevice(song: Song, successMessage: String = "Song deleted") {
        playerController.removeSongFromQueuePermanently(song.id)
        viewModelScope.launch {
            songRepository.purgeDeletedSong(song.id)
            secondaryActions.purgeFallbackPlaylistsForDeletedSong(song.id)
            controlState.update { current ->
                current.copy(
                    songForInfoDialog = if (current.songForInfoDialog?.id == song.id) null else current.songForInfoDialog,
                    statusSnackbarMessage = successMessage
                )
            }
        }
    }

    fun onSongDeleteFailed(failureMessage: String = "Could not delete") {
        controlState.update { it.copy(statusSnackbarMessage = failureMessage) }
    }

    fun onClearQueueFeedback() { controlState.update { it.copy(queueFeedback = null) } }
    fun onTogglePlayPause() = playerController.togglePlayPause()
    fun onNextTrack() = playerController.next()
    fun onPreviousTrack() = playerController.previous()
    fun onSeekTo(positionMs: Long) = playerController.seekTo(positionMs)
    fun onStopPlayback() = playerController.stop()
    fun onToggleShuffle() = playerController.toggleShuffle()
    fun onCycleRepeatMode() = playerController.cycleRepeatMode()
    fun onPlayQueueItem(queueId: Long) = playerController.playQueueItem(queueId)
    fun onMoveQueueItem(fromOrderedIndex: Int, toOrderedIndex: Int) = playerController.moveQueueItem(fromOrderedIndex, toOrderedIndex)
    fun onRemoveQueueItem(queueId: Long): RemovedQueueItem? = playerController.removeQueueItem(queueId)
    fun onRestoreQueueItem(removed: RemovedQueueItem) = playerController.restoreQueueItem(removed)
    fun onClearQueue() = playerController.clearQueue()
    fun onSetSleepTimerMinutes(minutes: Int) = playerController.setSleepTimerMinutes(minutes)
    fun onSetSleepTimerEndOfTrack() = playerController.setSleepTimerEndOfTrack()
    fun onCancelSleepTimer() = playerController.cancelSleepTimer()
    fun onSelectAudioOutputDevice(deviceId: Int?) = playerController.setAudioOutputDevice(deviceId)
    suspend fun loadLyrics(song: Song): SongLyrics = lyricsLoader?.loadLyrics(song) ?: SongLyrics.None
    fun persistPlaybackState() = playerController.persistCurrentState()
    fun refreshPlaybackPosition() = playerController.refreshPosition()
    fun clearPlaybackError() = playerController.clearError()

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
                    computeDispatcher = Dispatchers.Default,
                    deferInitialBackgroundWork = true
                ) as T
            }
        }
    }
}
