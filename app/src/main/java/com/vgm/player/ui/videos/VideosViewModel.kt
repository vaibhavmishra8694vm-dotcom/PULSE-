package com.vgm.player.ui.videos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vgm.player.data.preferences.VideoPreferences
import com.vgm.player.data.preferences.VideoPreferencesRepository
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoFolder
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.VideoSortDirection
import com.vgm.player.domain.model.VideoSortField
import com.vgm.player.domain.model.VideoSortPreference
import com.vgm.player.domain.model.VideoTrackPrefs
import com.vgm.player.domain.repository.VideoRepository
import com.vgm.player.ui.videos.player.engine.VideoEnginePreference
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

private const val SECONDS_PER_DAY = 86_400L
const val RECENT_VIDEOS_WINDOW_DAYS = 7L

enum class VideoPermissionState {
    RATIONALE,
    DENIED,
    GRANTED
}

enum class VideoFilterPill(val tag: String) {
    FOLDERS("folders"),
    RECENT("recent"),
    ALL_VIDEOS("all_videos"),
    FAVORITES("favorites"),
    TRASH("trash"),
    NETWORK("network")
}

data class VideosUiState(
    val permissionState: VideoPermissionState = VideoPermissionState.RATIONALE,
    val hasCompletedInitialLoad: Boolean = false,
    val isRefreshing: Boolean = false,
    val selectedPill: VideoFilterPill = VideoFilterPill.FOLDERS,
    val sortPreference: VideoSortPreference = VideoSortPreference(),
    val videoPreferences: VideoPreferences = VideoPreferences(),
    val searchQuery: String = "",
    val debouncedSearchQuery: String = "",
    val isSearchActive: Boolean = false,
    val visibleVideos: List<Video> = emptyList(),
    val recentVideos: List<Video> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    val searchResults: List<Video> = emptyList(),
    val favoriteVideoIds: Set<Long> = emptySet(),
    val isSelectionMode: Boolean = false,
    val selectedVideoIds: Set<Long> = emptySet(),
    val snackbarMessage: String? = null
) {
    fun findFolderByKey(key: String): VideoFolder? = folders.firstOrNull { it.key == key }
    fun findVideoById(videoId: Long): Video? = visibleVideos.firstOrNull { it.id == videoId }
}

fun sortVideos(
    videos: List<Video>,
    preference: VideoSortPreference
): List<Video> {
    if (videos.size <= 1) return videos
    val comparator = when (preference.field) {
        VideoSortField.NAME -> compareBy<Video> { it.title.lowercase(Locale.ROOT) }
            .thenBy { it.displayName.lowercase(Locale.ROOT) }
            .thenBy { it.id }

        VideoSortField.DATE -> compareBy<Video> { it.dateAddedSeconds }
            .thenBy { it.title.lowercase(Locale.ROOT) }
            .thenBy { it.id }

        VideoSortField.SIZE -> compareBy<Video> { it.sizeBytes }
            .thenBy { it.title.lowercase(Locale.ROOT) }
            .thenBy { it.id }

        VideoSortField.DURATION -> compareBy<Video> { it.durationMs }
            .thenBy { it.title.lowercase(Locale.ROOT) }
            .thenBy { it.id }
    }
    return when (preference.direction) {
        VideoSortDirection.ASC -> videos.sortedWith(comparator)
        VideoSortDirection.DESC -> videos.sortedWith(comparator.reversed())
    }
}

fun filterRecentVideos(
    videos: List<Video>,
    nowEpochSeconds: Long,
    windowDays: Long = RECENT_VIDEOS_WINDOW_DAYS
): List<Video> {
    val cutoffSeconds = nowEpochSeconds - (windowDays * SECONDS_PER_DAY)
    return videos.filter { it.dateAddedSeconds >= cutoffSeconds }
}

fun buildVideoFolders(
    videos: List<Video>,
    hiddenFolderKeys: Set<String>,
    seenVideoIds: Set<Long>,
    sortPreference: VideoSortPreference
): List<VideoFolder> {
    if (videos.isEmpty()) return emptyList()
    val normalizedHidden = hiddenFolderKeys.map { it.trim().lowercase(Locale.ROOT) }.toSet()

    val grouped = videos
        .filter { it.normalizedFolderKey !in normalizedHidden }
        .groupBy { it.normalizedFolderKey }

    val folders = grouped.map { (key, folderVideos) ->
        val sortedVideos = sortVideos(folderVideos, sortPreference)
        val first = sortedVideos.first()
        val displayName = first.folderName.trim().ifBlank { "Internal Storage" }
        val displayPath = first.folderPath.trim().ifBlank { displayName }
        val hasNew = sortedVideos.any { it.id !in seenVideoIds }
        VideoFolder(
            key = key,
            name = displayName,
            path = displayPath,
            videos = sortedVideos,
            hasNewVideos = hasNew
        )
    }

    return when (sortPreference.field) {
        VideoSortField.NAME -> {
            val base = compareBy<VideoFolder> { it.name.lowercase(Locale.ROOT) }.thenBy { it.key }
            if (sortPreference.direction == VideoSortDirection.ASC) folders.sortedWith(base)
            else folders.sortedWith(base.reversed())
        }
        VideoSortField.DATE -> {
            val base = compareBy<VideoFolder> { it.latestDateAddedSeconds }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            if (sortPreference.direction == VideoSortDirection.ASC) folders.sortedWith(base)
            else folders.sortedWith(base.reversed())
        }
        VideoSortField.SIZE -> {
            val base = compareBy<VideoFolder> { folder -> folder.videos.sumOf { it.sizeBytes } }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            if (sortPreference.direction == VideoSortDirection.ASC) folders.sortedWith(base)
            else folders.sortedWith(base.reversed())
        }
        VideoSortField.DURATION -> {
            val base = compareBy<VideoFolder> { folder -> folder.videos.sumOf { it.durationMs } }
                .thenBy { it.name.lowercase(Locale.ROOT) }
            if (sortPreference.direction == VideoSortDirection.ASC) folders.sortedWith(base)
            else folders.sortedWith(base.reversed())
        }
    }
}

@OptIn(FlowPreview::class)
class VideosViewModel(
    private val videoRepository: VideoRepository,
    private val videoPreferencesRepository: VideoPreferencesRepository,
    private val nowEpochSecondsProvider: () -> Long = { System.currentTimeMillis() / 1000L }
) : ViewModel() {

    private val _uiState = MutableStateFlow(VideosUiState())
    val uiState: StateFlow<VideosUiState> = _uiState.asStateFlow()

    private val searchQueryFlow = MutableStateFlow("")
    private var hasReceivedFirstDbEmission = false
    private var hasCompletedInitialScan = false
    private var hasStartedInitialScan = false
    private var isRescanRunning = false

    init {
        viewModelScope.launch {
            searchQueryFlow
                .debounce(200L)
                .distinctUntilChanged()
                .collect { debounced ->
                    _uiState.update { state ->
                        val query = debounced.trim()
                        val filtered = if (query.isBlank()) {
                            state.visibleVideos
                        } else {
                            state.visibleVideos.filter {
                                it.title.contains(query, ignoreCase = true) ||
                                    it.displayName.contains(query, ignoreCase = true)
                            }
                        }
                        state.copy(
                            debouncedSearchQuery = debounced,
                            searchResults = filtered
                        )
                    }
                }
        }

        viewModelScope.launch {
            combine(
                videoRepository.observeVideos(),
                videoPreferencesRepository.videoPreferences,
                videoRepository.observeFavoriteVideoIds()
            ) { videos, prefs, favoriteIds ->
                Triple(videos, prefs, favoriteIds)
            }.collect { (rawVideos, prefs, favoriteIds) ->
                hasReceivedFirstDbEmission = true
                applyLibrarySnapshot(rawVideos = rawVideos, prefs = prefs, favoriteIds = favoriteIds)
            }
        }
    }

    private fun applyLibrarySnapshot(
        rawVideos: List<Video>,
        prefs: VideoPreferences,
        favoriteIds: Set<Long>
    ) {
        val normalizedHidden = prefs.hiddenFolderKeys.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        val visibleUnsorted = rawVideos.filter { it.normalizedFolderKey !in normalizedHidden }
        val sortedVisible = sortVideos(visibleUnsorted, prefs.sortPreference)
        val recent = sortVideos(
            filterRecentVideos(visibleUnsorted, nowEpochSeconds = nowEpochSecondsProvider()),
            prefs.sortPreference
        )
        val folders = buildVideoFolders(
            videos = rawVideos,
            hiddenFolderKeys = prefs.hiddenFolderKeys,
            seenVideoIds = prefs.seenVideoIds,
            sortPreference = prefs.sortPreference
        )
        val visibleIdSet = sortedVisible.map { it.id }.toSet()

        _uiState.update { current ->
            val trimmedQuery = current.debouncedSearchQuery.trim()
            val searchMatches = if (trimmedQuery.isBlank()) {
                sortedVisible
            } else {
                sortedVisible.filter {
                    it.title.contains(trimmedQuery, ignoreCase = true) ||
                        it.displayName.contains(trimmedQuery, ignoreCase = true)
                }
            }
            val prunedSelection = current.selectedVideoIds.intersect(visibleIdSet)
            val keepSelectionMode = current.isSelectionMode && sortedVisible.isNotEmpty()

            current.copy(
                hasCompletedInitialLoad = current.hasCompletedInitialLoad ||
                    (hasReceivedFirstDbEmission && hasCompletedInitialScan),
                sortPreference = prefs.sortPreference,
                videoPreferences = prefs,
                visibleVideos = sortedVisible,
                recentVideos = recent,
                folders = folders,
                searchResults = searchMatches,
                favoriteVideoIds = favoriteIds,
                isSelectionMode = keepSelectionMode,
                selectedVideoIds = if (keepSelectionMode) prunedSelection else emptySet()
            )
        }
    }

    fun onVideosTabOpened(hasPermission: Boolean) {
        if (hasPermission) {
            _uiState.update { it.copy(permissionState = VideoPermissionState.GRANTED) }
            triggerInitialScanIfNeeded()
        } else {
            _uiState.update { current ->
                val nextState = if (current.permissionState == VideoPermissionState.DENIED) {
                    VideoPermissionState.DENIED
                } else {
                    VideoPermissionState.RATIONALE
                }
                current.copy(permissionState = nextState)
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) {
            _uiState.update { it.copy(permissionState = VideoPermissionState.GRANTED) }
            triggerInitialScanIfNeeded()
        } else {
            _uiState.update {
                it.copy(
                    permissionState = VideoPermissionState.DENIED,
                    hasCompletedInitialLoad = true,
                    isRefreshing = false
                )
            }
        }
    }

    fun syncPermissionStatus(currentlyGranted: Boolean) {
        val currentState = _uiState.value.permissionState
        if (currentlyGranted && currentState != VideoPermissionState.GRANTED) {
            _uiState.update { it.copy(permissionState = VideoPermissionState.GRANTED) }
            triggerInitialScanIfNeeded()
        } else if (!currentlyGranted && currentState == VideoPermissionState.GRANTED) {
            hasStartedInitialScan = false
            hasCompletedInitialScan = false
            _uiState.update {
                it.copy(
                    permissionState = VideoPermissionState.DENIED,
                    isRefreshing = false,
                    isSelectionMode = false,
                    selectedVideoIds = emptySet()
                )
            }
        }
    }

    private fun triggerInitialScanIfNeeded() {
        if (hasStartedInitialScan) return
        hasStartedInitialScan = true
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            runCatching {
                videoRepository.rescanDeviceVideos()
            }
            hasCompletedInitialScan = true
            _uiState.update { current ->
                current.copy(
                    isRefreshing = false,
                    hasCompletedInitialLoad = hasReceivedFirstDbEmission
                )
            }
        }
    }

    fun rescanVideos(feedbackMessage: String? = null) {
        if (_uiState.value.permissionState != VideoPermissionState.GRANTED) return
        if (isRescanRunning) return
        isRescanRunning = true
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            runCatching {
                videoRepository.rescanDeviceVideos()
            }
            hasCompletedInitialScan = true
            isRescanRunning = false
            _uiState.update { current ->
                current.copy(
                    isRefreshing = false,
                    hasCompletedInitialLoad = hasReceivedFirstDbEmission,
                    snackbarMessage = feedbackMessage ?: current.snackbarMessage
                )
            }
        }
    }

    fun onSelectPill(pill: VideoFilterPill) {
        _uiState.update {
            it.copy(
                selectedPill = pill,
                isSelectionMode = false,
                selectedVideoIds = emptySet()
            )
        }
    }

    fun onOpenSearch() {
        _uiState.update {
            it.copy(
                isSearchActive = true,
                isSelectionMode = false,
                selectedVideoIds = emptySet()
            )
        }
    }

    fun onCloseSearch() {
        searchQueryFlow.value = ""
        _uiState.update {
            it.copy(
                isSearchActive = false,
                searchQuery = "",
                debouncedSearchQuery = "",
                searchResults = it.visibleVideos
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchQueryFlow.value = query
    }

    fun onSetSortPreference(preference: VideoSortPreference) {
        viewModelScope.launch {
            videoPreferencesRepository.setSortPreference(preference)
        }
    }

    fun onSetDecoderMode(mode: VideoDecoderMode) {
        viewModelScope.launch {
            videoPreferencesRepository.setDecoderMode(mode)
        }
    }

    fun onSetAspectRatioMode(mode: VideoAspectRatioMode) {
        viewModelScope.launch {
            videoPreferencesRepository.setAspectRatioMode(mode)
        }
    }

    fun onSetOrientationMode(mode: VideoOrientationMode) {
        viewModelScope.launch {
            videoPreferencesRepository.setOrientationMode(mode)
        }
    }

    fun onSetRepeatMode(mode: VideoRepeatMode) {
        viewModelScope.launch {
            videoPreferencesRepository.setRepeatMode(mode)
        }
    }

    fun onSetAutoPlayNext(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setAutoPlayNext(enabled)
        }
    }

    fun onSetNightModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setNightModeEnabled(enabled)
        }
    }

    fun onSetNightModeStrength(strength: Float) {
        viewModelScope.launch {
            videoPreferencesRepository.setNightModeStrength(strength)
        }
    }

    fun onSetRememberBrightness(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setRememberBrightness(enabled)
        }
    }

    fun onSetSavedBrightness(brightness: Float) {
        viewModelScope.launch {
            videoPreferencesRepository.setSavedBrightness(brightness)
        }
    }

    fun onSetDoubleTapSeekSeconds(seconds: Int) {
        viewModelScope.launch {
            videoPreferencesRepository.setDoubleTapSeekSeconds(seconds)
        }
    }

    fun onSetBackgroundPlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setBackgroundPlayEnabled(enabled)
        }
    }

    fun onSetSubtitleStyle(style: SubtitleStyleSettings) {
        viewModelScope.launch {
            videoPreferencesRepository.setSubtitleStyle(style)
        }
    }

    fun onSetLongPressSpeed(speed: Float) {
        viewModelScope.launch {
            videoPreferencesRepository.setLongPressSpeed(speed)
        }
    }

    fun onSetLongPressRampUp(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setLongPressRampUp(enabled)
        }
    }

    fun onSetEnginePreference(preference: VideoEnginePreference) {
        viewModelScope.launch {
            videoPreferencesRepository.setEnginePreference(preference)
        }
    }

    fun onToggleFavoriteVideo(videoId: Long, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val isNowFavorite = videoRepository.toggleFavoriteVideo(videoId)
            onResult(isNowFavorite)
        }
    }

    suspend fun loadTrackPrefs(videoId: Long): VideoTrackPrefs? {
        return videoRepository.getTrackPrefs(videoId)
    }

    suspend fun saveTrackPrefs(prefs: VideoTrackPrefs) {
        videoRepository.saveTrackPrefs(prefs)
    }

    suspend fun saveWatchProgress(videoId: Long, positionMs: Long) {
        videoRepository.saveWatchProgress(videoId, positionMs)
    }

    suspend fun loadWatchProgress(videoId: Long): Long {
        return videoRepository.getWatchProgress(videoId)
    }

    fun onHideFolder(folder: VideoFolder, feedbackMessage: String) {
        viewModelScope.launch {
            videoPreferencesRepository.hideFolder(folder.key)
            _uiState.update { it.copy(snackbarMessage = feedbackMessage) }
        }
    }

    fun onMarkFolderSeen(folder: VideoFolder) {
        val ids = folder.videos.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            videoPreferencesRepository.markVideosSeen(ids)
        }
    }

    fun onMarkVideoSeen(videoId: Long) {
        viewModelScope.launch {
            videoPreferencesRepository.markVideosSeen(listOf(videoId))
        }
    }

    fun onEnterSelectionMode(initialVideoId: Long? = null) {
        _uiState.update { current ->
            val updated = if (initialVideoId != null) {
                current.selectedVideoIds + initialVideoId
            } else {
                current.selectedVideoIds
            }
            current.copy(
                isSelectionMode = true,
                selectedVideoIds = updated
            )
        }
    }

    fun onToggleVideoSelection(videoId: Long) {
        _uiState.update { current ->
            val nextSet = if (videoId in current.selectedVideoIds) {
                current.selectedVideoIds - videoId
            } else {
                current.selectedVideoIds + videoId
            }
            current.copy(
                isSelectionMode = true,
                selectedVideoIds = nextSet
            )
        }
    }

    fun onSelectAllVideos(videosInScope: List<Video>) {
        val scopeIds = videosInScope.map { it.id }.toSet()
        if (scopeIds.isEmpty()) return
        _uiState.update { current ->
            val allAlreadySelected = scopeIds.all { it in current.selectedVideoIds }
            current.copy(
                isSelectionMode = true,
                selectedVideoIds = if (allAlreadySelected) emptySet() else scopeIds
            )
        }
    }

    fun onExitSelectionMode() {
        _uiState.update {
            it.copy(
                isSelectionMode = false,
                selectedVideoIds = emptySet()
            )
        }
    }

    fun onVideosDeletedFromDevice(deletedVideoIds: List<Long>, successMessage: String) {
        if (deletedVideoIds.isEmpty()) return
        viewModelScope.launch {
            videoRepository.purgeDeletedVideos(deletedVideoIds)
            _uiState.update {
                it.copy(
                    isSelectionMode = false,
                    selectedVideoIds = it.selectedVideoIds - deletedVideoIds.toSet(),
                    snackbarMessage = successMessage
                )
            }
        }
    }

    fun onVideoRenamedOnDevice(
        videoId: Long,
        newTitle: String,
        newDisplayName: String,
        successMessage: String
    ) {
        viewModelScope.launch {
            videoRepository.updateVideoName(
                videoId = videoId,
                newTitle = newTitle,
                newDisplayName = newDisplayName
            )
            _uiState.update { it.copy(snackbarMessage = successMessage) }
        }
    }

    fun onVideoActionMessage(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun onClearSnackbarMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    companion object {
        fun provideFactory(
            videoRepository: VideoRepository,
            videoPreferencesRepository: VideoPreferencesRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return VideosViewModel(
                    videoRepository = videoRepository,
                    videoPreferencesRepository = videoPreferencesRepository
                ) as T
            }
        }
    }
}
