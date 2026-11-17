package com.example.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.lyrics.LocalLyricsLoader
import com.example.data.preferences.SortPreferencesRepository
import com.example.domain.model.Album
import com.example.domain.model.Artist
import com.example.domain.model.PlayerState
import com.example.domain.model.RemovedQueueItem
import com.example.domain.model.Song
import com.example.domain.model.SongLyrics
import com.example.domain.model.SortOption
import com.example.domain.repository.SongRepository
import com.example.player.PlayerController
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class LibraryViewModel(
    private val songRepository: SongRepository,
    private val sortPreferencesRepository: SortPreferencesRepository,
    private val playerController: PlayerController,
    private val lyricsLoader: LocalLyricsLoader? = null,
    initialPermissionGranted: Boolean = false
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
        val queueFeedback: QueueFeedback? = null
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

    val uiState: StateFlow<LibraryUiState> = combine(
        songRepository.observeSongs(),
        songRepository.observeLikedSongIds(),
        sortPreferencesRepository.sortOption,
        debouncedSearchQuery,
        controlState
    ) { cachedSongs, likedIds, sortOption, debouncedQuery, controls ->
        val trimmedQuery = debouncedQuery.trim()
        val scopedSongs = if (controls.showFavoritesOnly) {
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

        val allAlbums = buildAlbums(cachedSongs)
        val filteredAlbums = if (trimmedQuery.isEmpty()) {
            allAlbums
        } else {
            allAlbums.filter { album ->
                album.name.contains(trimmedQuery, ignoreCase = true) ||
                    album.artist.contains(trimmedQuery, ignoreCase = true) ||
                    album.songs.any { it.title.contains(trimmedQuery, ignoreCase = true) }
            }
        }

        val allArtists = buildArtists(cachedSongs)
        val filteredArtists = if (trimmedQuery.isEmpty()) {
            allArtists
        } else {
            allArtists.filter { artist ->
                artist.name.contains(trimmedQuery, ignoreCase = true) ||
                    artist.songs.any {
                        it.title.contains(trimmedQuery, ignoreCase = true) ||
                            it.album.contains(trimmedQuery, ignoreCase = true)
                    }
            }
        }

        val likedCount = cachedSongs.count { it.id in likedIds }

        LibraryUiState(
            permissionState = controls.permissionState,
            songs = sortedSongs,
            allSongs = cachedSongs,
            albums = filteredAlbums,
            allAlbums = allAlbums,
            artists = filteredArtists,
            allArtists = allArtists,
            likedSongIds = likedIds,
            likedCount = likedCount,
            showFavoritesOnly = controls.showFavoritesOnly,
            totalCachedSongsCount = cachedSongs.size,
            searchQuery = controls.searchQuery,
            debouncedQuery = trimmedQuery,
            isSearchExpanded = controls.isSearchExpanded,
            sortOption = sortOption,
            isRefreshing = controls.isRefreshing,
            hasCompletedInitialScan = controls.hasCompletedInitialScan || cachedSongs.isNotEmpty(),
            errorMessage = controls.errorMessage,
            songForInfoDialog = controls.songForInfoDialog,
            queueFeedback = controls.queueFeedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState(
            permissionState = if (initialPermissionGranted) {
                PermissionState.GRANTED
            } else {
                PermissionState.RATIONALE
            }
        )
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
            controlState.update { it.copy(permissionState = PermissionState.GRANTED) }
            playerController.connect()
            rescanLibrary()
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

    fun rescanLibrary() {
        if (controlState.value.permissionState != PermissionState.GRANTED) return
        if (activeScanJob?.isActive == true) return

        activeScanJob = viewModelScope.launch {
            controlState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val result = songRepository.rescanDeviceAudio()
            controlState.update { state ->
                result.fold(
                    onSuccess = {
                        state.copy(
                            isRefreshing = false,
                            hasCompletedInitialScan = true,
                            errorMessage = null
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

    fun onShuffleAll() {
        val state = uiState.value
        val useFavorites = state.showFavoritesOnly && state.songs.isNotEmpty()
        val pool = if (useFavorites) state.songs else state.allSongs.ifEmpty { state.songs }
        if (pool.isEmpty()) return
        val shuffled = pool.shuffled()
        val source = if (useFavorites) "Favorites" else "Shuffle All"
        playerController.play(shuffled.first(), shuffled, source)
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
            initialPermissionGranted: Boolean
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    songRepository = songRepository,
                    sortPreferencesRepository = sortPreferencesRepository,
                    playerController = playerController,
                    lyricsLoader = lyricsLoader,
                    initialPermissionGranted = initialPermissionGranted
                ) as T
            }
        }
    }
}
