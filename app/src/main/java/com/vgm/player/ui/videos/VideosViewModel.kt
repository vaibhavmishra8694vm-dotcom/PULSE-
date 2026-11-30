package com.vgm.player.ui.videos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.vgm.player.data.preferences.VideoPreferences
import com.vgm.player.data.preferences.VideoPreferencesRepository
import com.vgm.player.domain.model.HiddenFolderItem
import com.vgm.player.domain.model.NetworkStreamItem
import com.vgm.player.domain.model.RecentPlayedVideoItem
import com.vgm.player.domain.model.SubtitleStyleSettings
import com.vgm.player.domain.model.TrashedVideoItem
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.VideoDecoderMode
import com.vgm.player.domain.model.VideoFolder
import com.vgm.player.domain.model.VideoHistoryEntry
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.VideoRepeatMode
import com.vgm.player.domain.model.VideoSortDirection
import com.vgm.player.domain.model.VideoSortField
import com.vgm.player.domain.model.VideoSortPreference
import com.vgm.player.domain.model.VideoTrackPrefs
import com.vgm.player.domain.model.buildFavoriteVideos
import com.vgm.player.domain.model.buildRecentPlayedVideos
import com.vgm.player.domain.model.buildRecentlyAddedVideos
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
    val recentPlayedVideos: List<RecentPlayedVideoItem> = emptyList(),
    val favoriteVideos: List<Video> = emptyList(),
    val folders: List<VideoFolder> = emptyList(),
    val hiddenFolders: List<HiddenFolderItem> = emptyList(),
    val searchResults: List<Video> = emptyList(),
    val favoriteVideoIds: Set<Long> = emptySet(),
    val trashedVideos: List<TrashedVideoItem> = emptyList(),
    val hasLoadedTrash: Boolean = false,
    val isLoadingTrash: Boolean = false,
    val isTrashSelectionMode: Boolean = false,
    val selectedTrashedVideoIds: Set<Long> = emptySet(),
    val networkStreams: List<NetworkStreamItem> = emptyList(),
    val isSelectionMode: Boolean = false,
    val selectedVideoIds: Set<Long> = emptySet(),
    val snackbarMessage: String? = null
) {
    fun findFolderByKey(key: String): VideoFolder? = folders.firstOrNull { it.key == key }
    fun findVideoById(videoId: Long): Video? = visibleVideos.firstOrNull { it.id == videoId }
}

private data class VideoLibraryCombinedSnapshot(
    val rawVideos: List<Video>,
    val prefs: VideoPreferences,
    val favoriteIdsOrdered: List<Long>,
    val historyEntries: List<VideoHistoryEntry>,
    val networkStreams: List<NetworkStreamItem>
)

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

private fun buildHiddenFoldersList(
    rawVideos: List<Video>,
    hiddenFolderKeys: Set<String>
): List<HiddenFolderItem> {
    if (hiddenFolderKeys.isEmpty()) return emptyList()
    val grouped = rawVideos.groupBy { it.normalizedFolderKey }
    return hiddenFolderKeys
        .map { it.trim().lowercase(Locale.ROOT) }
        .filter { it.isNotEmpty() }
        .distinct()
        .map { key ->
            val matchedVideos = grouped[key].orEmpty()
            val sample = matchedVideos.firstOrNull()
            val displayName = sample?.folderName?.trim()?.takeIf { it.isNotBlank() }
                ?: key.trimEnd('/').substringAfterLast('/').ifBlank { key }
            val path = sample?.folderPath?.trim()?.takeIf { it.isNotBlank() } ?: key
            HiddenFolderItem(
                folderKey = key,
                displayName = displayName,
                path = path,
                videoCount = matchedVideos.size
            )
        }
        .sortedBy { it.displayName.lowercase(Locale.ROOT) }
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
                videoRepository.observeFavoriteVideoIdsOrdered(),
                videoRepository.observeVideoHistory(),
                videoRepository.observeNetworkStreams()
            ) { videos, prefs, favoriteIdsOrdered, historyEntries, networkStreams ->
                VideoLibraryCombinedSnapshot(
                    rawVideos = videos,
                    prefs = prefs,
                    favoriteIdsOrdered = favoriteIdsOrdered,
                    historyEntries = historyEntries,
                    networkStreams = networkStreams
                )
            }.collect { snapshot ->
                hasReceivedFirstDbEmission = true
                applyLibrarySnapshot(snapshot)
            }
        }
    }

    private fun applyLibrarySnapshot(snapshot: VideoLibraryCombinedSnapshot) {
        val rawVideos = snapshot.rawVideos
        val prefs = snapshot.prefs
        val normalizedHidden = prefs.hiddenFolderKeys.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        val visibleUnsorted = rawVideos.filter { it.normalizedFolderKey !in normalizedHidden }
        val sortedVisible = sortVideos(visibleUnsorted, prefs.sortPreference)
        val recentlyAdded = buildRecentlyAddedVideos(
            visibleVideos = visibleUnsorted,
            nowEpochSeconds = nowEpochSecondsProvider()
        )
        val recentPlayed = buildRecentPlayedVideos(
            visibleVideos = visibleUnsorted,
            historyEntries = snapshot.historyEntries
        )
        val favoriteVideos = buildFavoriteVideos(
            visibleVideos = visibleUnsorted,
            favoriteVideoIdsOrdered = snapshot.favoriteIdsOrdered
        )
        val favoriteIdSet = snapshot.favoriteIdsOrdered.toSet()
        val folders = buildVideoFolders(
            videos = rawVideos,
            hiddenFolderKeys = prefs.hiddenFolderKeys,
            seenVideoIds = prefs.seenVideoIds,
            sortPreference = prefs.sortPreference
        )
        val hiddenFolders = buildHiddenFoldersList(
            rawVideos = rawVideos,
            hiddenFolderKeys = prefs.hiddenFolderKeys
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
                recentVideos = recentlyAdded,
                recentPlayedVideos = recentPlayed,
                favoriteVideos = favoriteVideos,
                folders = folders,
                hiddenFolders = hiddenFolders,
                searchResults = searchMatches,
                favoriteVideoIds = favoriteIdSet,
                networkStreams = snapshot.networkStreams,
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
                    selectedVideoIds = emptySet(),
                    isTrashSelectionMode = false,
                    selectedTrashedVideoIds = emptySet()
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

    fun rescanVideos(
        feedbackMessage: String? = null,
        countFeedbackProvider: ((Int) -> String)? = null
    ) {
        if (_uiState.value.permissionState != VideoPermissionState.GRANTED) return
        if (isRescanRunning) return
        isRescanRunning = true
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val scannedCount = runCatching {
                videoRepository.rescanDeviceVideos()
            }.getOrNull()
            if (_uiState.value.selectedPill == VideoFilterPill.TRASH) {
                refreshTrashedVideosInternal()
            }
            hasCompletedInitialScan = true
            isRescanRunning = false
            val resolvedMessage = when {
                countFeedbackProvider != null && scannedCount != null -> countFeedbackProvider(scannedCount)
                feedbackMessage != null -> feedbackMessage
                else -> null
            }
            _uiState.update { current ->
                current.copy(
                    isRefreshing = false,
                    hasCompletedInitialLoad = hasReceivedFirstDbEmission,
                    snackbarMessage = resolvedMessage ?: current.snackbarMessage
                )
            }
        }
    }

    fun onSelectPill(pill: VideoFilterPill) {
        _uiState.update {
            it.copy(
                selectedPill = pill,
                isSelectionMode = false,
                selectedVideoIds = emptySet(),
                isTrashSelectionMode = false,
                selectedTrashedVideoIds = emptySet()
            )
        }
        if (pill == VideoFilterPill.TRASH) {
            refreshTrashedVideos()
        }
    }

    fun refreshTrashedVideos() {
        if (_uiState.value.permissionState != VideoPermissionState.GRANTED) return
        viewModelScope.launch {
            refreshTrashedVideosInternal()
        }
    }

    private suspend fun refreshTrashedVideosInternal() {
        _uiState.update { it.copy(isLoadingTrash = true) }
        val items = runCatching { videoRepository.loadTrashedVideos() }.getOrDefault(emptyList())
        val validIds = items.map { it.id }.toSet()
        _uiState.update { current ->
            val pruned = current.selectedTrashedVideoIds.intersect(validIds)
            val keepMode = current.isTrashSelectionMode && items.isNotEmpty()
            current.copy(
                trashedVideos = items,
                hasLoadedTrash = true,
                isLoadingTrash = false,
                isTrashSelectionMode = keepMode,
                selectedTrashedVideoIds = if (keepMode) pruned else emptySet()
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

    fun onSetRememberPlaybackPosition(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setRememberPlaybackPosition(enabled)
        }
    }

    fun onClearAllResumePositions(successMessage: String) {
        viewModelScope.launch {
            videoRepository.clearAllWatchProgress()
            _uiState.update { it.copy(snackbarMessage = successMessage) }
        }
    }

    fun onSetDeleteDirectlySkipTrash(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setDeleteDirectlySkipTrash(enabled)
        }
    }

    fun onSetShowNewBadgeOnFolders(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setShowNewBadgeOnFolders(enabled)
        }
    }

    fun onSetAllowInsecureHttpStreams(enabled: Boolean) {
        viewModelScope.launch {
            videoPreferencesRepository.setAllowInsecureHttpStreams(enabled)
        }
    }

    fun onToggleFavoriteVideo(videoId: Long, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val isNowFavorite = videoRepository.toggleFavoriteVideo(videoId)
            onResult(isNowFavorite)
        }
    }

    fun onAddVideosToFavorites(videoIds: Collection<Long>, feedbackMessage: String) {
        if (videoIds.isEmpty()) return
        viewModelScope.launch {
            videoRepository.addFavoriteVideos(videoIds)
            _uiState.update {
                it.copy(
                    isSelectionMode = false,
                    selectedVideoIds = emptySet(),
                    snackbarMessage = feedbackMessage
                )
            }
        }
    }

    fun onRecordVideoPlayed(videoId: Long) {
        if (videoId < 0L) return
        viewModelScope.launch {
            videoRepository.recordVideoPlayed(videoId)
        }
    }

    fun onRemoveFromHistory(videoId: Long, feedbackMessage: String) {
        viewModelScope.launch {
            videoRepository.removeVideoFromHistory(videoId)
            _uiState.update { it.copy(snackbarMessage = feedbackMessage) }
        }
    }

    fun onClearWatchHistory(feedbackMessage: String) {
        viewModelScope.launch {
            videoRepository.clearVideoHistory()
            _uiState.update { it.copy(snackbarMessage = feedbackMessage) }
        }
    }

    fun onSaveNetworkStream(url: String, title: String) {
        viewModelScope.launch {
            videoRepository.saveNetworkStream(url = url, title = title)
        }
    }

    fun onRenameNetworkStream(url: String, newTitle: String, feedbackMessage: String) {
        viewModelScope.launch {
            videoRepository.updateNetworkStreamTitle(url = url, title = newTitle)
            _uiState.update { it.copy(snackbarMessage = feedbackMessage) }
        }
    }

    fun onDeleteNetworkStream(url: String, feedbackMessage: String) {
        viewModelScope.launch {
            videoRepository.deleteNetworkStream(url)
            _uiState.update { it.copy(snackbarMessage = feedbackMessage) }
        }
    }

    fun onClearNetworkStreams(feedbackMessage: String) {
        viewModelScope.launch {
            videoRepository.clearNetworkStreams()
            _uiState.update { it.copy(snackbarMessage = feedbackMessage) }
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

    fun onUnhideFolder(folderKey: String, feedbackMessage: String) {
        viewModelScope.launch {
            videoPreferencesRepository.unhideFolder(folderKey)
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
        if (videoId < 0L) return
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

    fun onEnterTrashSelectionMode(initialVideoId: Long? = null) {
        _uiState.update { current ->
            val updated = if (initialVideoId != null) {
                current.selectedTrashedVideoIds + initialVideoId
            } else {
                current.selectedTrashedVideoIds
            }
            current.copy(
                isTrashSelectionMode = true,
                selectedTrashedVideoIds = updated
            )
        }
    }

    fun onToggleTrashedVideoSelection(videoId: Long) {
        _uiState.update { current ->
            val nextSet = if (videoId in current.selectedTrashedVideoIds) {
                current.selectedTrashedVideoIds - videoId
            } else {
                current.selectedTrashedVideoIds + videoId
            }
            current.copy(
                isTrashSelectionMode = true,
                selectedTrashedVideoIds = nextSet
            )
        }
    }

    fun onSelectAllTrashedVideos() {
        val allIds = _uiState.value.trashedVideos.map { it.id }.toSet()
        if (allIds.isEmpty()) return
        _uiState.update { current ->
            val allSelected = allIds.all { it in current.selectedTrashedVideoIds }
            current.copy(
                isTrashSelectionMode = true,
                selectedTrashedVideoIds = if (allSelected) emptySet() else allIds
            )
        }
    }

    fun onExitTrashSelectionMode() {
        _uiState.update {
            it.copy(
                isTrashSelectionMode = false,
                selectedTrashedVideoIds = emptySet()
            )
        }
    }

    fun onVideosMovedToTrash(trashedVideoIds: List<Long>, successMessage: String) {
        if (trashedVideoIds.isEmpty()) return
        viewModelScope.launch {
            videoRepository.removeTrashedVideosFromCache(trashedVideoIds)
            _uiState.update {
                it.copy(
                    isSelectionMode = false,
                    selectedVideoIds = it.selectedVideoIds - trashedVideoIds.toSet(),
                    snackbarMessage = successMessage
                )
            }
            refreshTrashedVideosInternal()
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

    fun onTrashedVideosRestored(restoredIds: List<Long>, successMessage: String) {
        if (restoredIds.isEmpty()) return
        viewModelScope.launch {
            runCatching { videoRepository.rescanDeviceVideos() }
            refreshTrashedVideosInternal()
            _uiState.update {
                it.copy(
                    isTrashSelectionMode = false,
                    selectedTrashedVideoIds = emptySet(),
                    snackbarMessage = successMessage
                )
            }
        }
    }

    fun onTrashedVideosDeletedPermanently(deletedIds: List<Long>, successMessage: String) {
        if (deletedIds.isEmpty()) return
        viewModelScope.launch {
            videoRepository.purgeDeletedVideos(deletedIds)
            refreshTrashedVideosInternal()
            _uiState.update {
                it.copy(
                    isTrashSelectionMode = false,
                    selectedTrashedVideoIds = emptySet(),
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
