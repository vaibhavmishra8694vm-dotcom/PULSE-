package com.pulse.player.ui.videos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pulse.player.data.preferences.VideoPreferencesRepository
import com.pulse.player.domain.model.SubtitleStyleSettings
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.VideoDecoderMode
import com.pulse.player.domain.model.VideoFolder
import com.pulse.player.domain.model.VideoOrientationMode
import com.pulse.player.domain.model.VideoRepeatMode
import com.pulse.player.domain.model.VideoSortPreference
import com.pulse.player.domain.model.VideoTrackPrefs
import com.pulse.player.domain.repository.VideoRepository
import com.pulse.player.security.runCatchingCancellable
import com.pulse.player.ui.videos.player.engine.VideoEnginePreference
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class VideosViewModel(
    private val videoRepository: VideoRepository,
    private val videoPreferencesRepository: VideoPreferencesRepository,
    private val nowEpochSecondsProvider: () -> Long = { System.currentTimeMillis() / 1000L },
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate
) : ViewModel() {

    private val _uiState = MutableStateFlow(VideosUiState())
    val uiState: StateFlow<VideosUiState> = _uiState.asStateFlow()

    private val searchQueryFlow = MutableStateFlow("")
    private val debouncedSearchQueryFlow = searchQueryFlow
        .debounce { query -> if (query.isBlank()) 0L else 200L }
        .distinctUntilChanged()

    private val catalogPipeline = VideosCatalogPipeline(nowEpochSecondsProvider)
    private var hasReceivedFirstDbEmission = false
    private var hasCompletedInitialScan = false
    private var hasStartedInitialScan = false
    private var isRescanRunning = false

    init {
        val repositorySnapshotFlow = combine(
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
        }

        viewModelScope.launch {
            combine(
                repositorySnapshotFlow,
                debouncedSearchQueryFlow
            ) { snapshot, debouncedQuery ->
                catalogPipeline.compute(
                    rawVideos = snapshot.rawVideos,
                    prefs = snapshot.prefs,
                    favoriteIdsOrdered = snapshot.favoriteIdsOrdered,
                    historyEntries = snapshot.historyEntries,
                    networkStreams = snapshot.networkStreams,
                    debouncedSearchQuery = debouncedQuery
                )
            }
                .flowOn(computeDispatcher)
                .collect { computed ->
                    hasReceivedFirstDbEmission = true
                    _uiState.update { current ->
                        current.withComputedCatalog(
                            computed = computed,
                            hasReceivedFirstDbEmission = hasReceivedFirstDbEmission,
                            hasCompletedInitialScan = hasCompletedInitialScan
                        )
                    }
                }
        }
    }

    fun onVideosTabOpened(hasPermission: Boolean, isPartialAccess: Boolean = false) {
        if (hasPermission) {
            _uiState.update {
                it.copy(
                    permissionState = VideoPermissionState.GRANTED,
                    isPartialMediaAccess = isPartialAccess
                )
            }
            triggerInitialScanIfNeeded()
        } else {
            _uiState.update { current ->
                val nextState = if (current.permissionState == VideoPermissionState.DENIED) {
                    VideoPermissionState.DENIED
                } else {
                    VideoPermissionState.RATIONALE
                }
                current.copy(permissionState = nextState, isPartialMediaAccess = false)
            }
        }
    }

    fun onPermissionResult(granted: Boolean, isPartialAccess: Boolean = false) {
        if (granted) {
            val wasAlreadyGranted = _uiState.value.permissionState == VideoPermissionState.GRANTED
            _uiState.update {
                it.copy(
                    permissionState = VideoPermissionState.GRANTED,
                    isPartialMediaAccess = isPartialAccess
                )
            }
            if (wasAlreadyGranted) {
                rescanVideos(forceRescan = true)
            } else {
                triggerInitialScanIfNeeded()
            }
        } else {
            _uiState.update {
                it.copy(
                    permissionState = VideoPermissionState.DENIED,
                    isPartialMediaAccess = false,
                    hasCompletedInitialLoad = true,
                    isRefreshing = false
                )
            }
        }
    }

    fun syncPermissionStatus(currentlyGranted: Boolean, isPartialAccess: Boolean = false) {
        val currentState = _uiState.value.permissionState
        if (currentlyGranted) {
            val partialChanged = _uiState.value.isPartialMediaAccess != isPartialAccess
            _uiState.update {
                it.copy(
                    permissionState = VideoPermissionState.GRANTED,
                    isPartialMediaAccess = isPartialAccess
                )
            }
            if (currentState != VideoPermissionState.GRANTED) {
                triggerInitialScanIfNeeded()
            } else if (partialChanged) {
                rescanVideos(forceRescan = true)
            }
        } else if (currentState == VideoPermissionState.GRANTED) {
            hasStartedInitialScan = false
            hasCompletedInitialScan = false
            _uiState.update {
                it.copy(
                    permissionState = VideoPermissionState.DENIED,
                    isPartialMediaAccess = false,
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
            runCatchingCancellable { videoRepository.rescanDeviceVideos() }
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
        countFeedbackProvider: ((Int) -> String)? = null,
        forceRescan: Boolean = false
    ) {
        if (_uiState.value.permissionState != VideoPermissionState.GRANTED) return
        if (isRescanRunning) return
        isRescanRunning = true
        val shouldForceRescan = forceRescan || feedbackMessage != null || countFeedbackProvider != null
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isRefreshing = true) }
                val scannedCount = runCatchingCancellable {
                    videoRepository.rescanDeviceVideos(forceRescan = shouldForceRescan)
                }.getOrNull()
                if (_uiState.value.selectedPill == VideoFilterPill.TRASH) {
                    refreshTrashedVideosInternal()
                }
                hasCompletedInitialScan = true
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
            } finally {
                isRescanRunning = false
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
        viewModelScope.launch { refreshTrashedVideosInternal() }
    }

    private suspend fun refreshTrashedVideosInternal() {
        _uiState.update { it.copy(isLoadingTrash = true) }
        val items = runCatchingCancellable { videoRepository.loadTrashedVideos() }.getOrDefault(emptyList())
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

    private inline fun launchPref(crossinline block: suspend VideoPreferencesRepository.() -> Unit) {
        viewModelScope.launch { videoPreferencesRepository.block() }
    }

    fun onSetSortPreference(preference: VideoSortPreference) = launchPref { setSortPreference(preference) }
    fun onSetDecoderMode(mode: VideoDecoderMode) = launchPref { setDecoderMode(mode) }
    fun onSetAspectRatioMode(mode: VideoAspectRatioMode) = launchPref { setAspectRatioMode(mode) }
    fun onSetOrientationMode(mode: VideoOrientationMode) = launchPref { setOrientationMode(mode) }
    fun onSetRepeatMode(mode: VideoRepeatMode) = launchPref { setRepeatMode(mode) }
    fun onSetAutoPlayNext(enabled: Boolean) = launchPref { setAutoPlayNext(enabled) }
    fun onSetNightModeEnabled(enabled: Boolean) = launchPref { setNightModeEnabled(enabled) }
    fun onSetNightModeStrength(strength: Float) = launchPref { setNightModeStrength(strength) }
    fun onSetRememberBrightness(enabled: Boolean) = launchPref { setRememberBrightness(enabled) }
    fun onSetSavedBrightness(brightness: Float) = launchPref { setSavedBrightness(brightness) }
    fun onSetDoubleTapSeekSeconds(seconds: Int) = launchPref { setDoubleTapSeekSeconds(seconds) }
    fun onSetBackgroundPlayEnabled(enabled: Boolean) = launchPref { setBackgroundPlayEnabled(enabled) }
    fun onSetSubtitleStyle(style: SubtitleStyleSettings) = launchPref { setSubtitleStyle(style) }
    fun onSetLongPressSpeed(speed: Float) = launchPref { setLongPressSpeed(speed) }
    fun onSetLongPressRampUp(enabled: Boolean) = launchPref { setLongPressRampUp(enabled) }
    fun onSetEnginePreference(preference: VideoEnginePreference) = launchPref { setEnginePreference(preference) }
    fun onSetRememberPlaybackPosition(enabled: Boolean) = launchPref { setRememberPlaybackPosition(enabled) }
    fun onSetDeleteDirectlySkipTrash(enabled: Boolean) = launchPref { setDeleteDirectlySkipTrash(enabled) }
    fun onSetShowNewBadgeOnFolders(enabled: Boolean) = launchPref { setShowNewBadgeOnFolders(enabled) }
    fun onSetAllowInsecureStreams(enabled: Boolean) = launchPref { setAllowInsecureStreams(enabled) }
    fun onSetRecordPlaybackLog(enabled: Boolean) {
        com.pulse.player.security.LocalPlaybackLog.setEnabled(enabled)
        launchPref { setRecordPlaybackLog(enabled) }
    }

    fun onClearAllResumePositions(successMessage: String) {
        viewModelScope.launch {
            videoRepository.clearAllWatchProgress()
            _uiState.update { it.copy(snackbarMessage = successMessage) }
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
        viewModelScope.launch { videoRepository.recordVideoPlayed(videoId) }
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
        viewModelScope.launch { videoRepository.saveNetworkStream(url = url, title = title) }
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

    suspend fun loadTrackPrefs(videoId: Long): VideoTrackPrefs? = videoRepository.getTrackPrefs(videoId)
    suspend fun saveTrackPrefs(prefs: VideoTrackPrefs) = videoRepository.saveTrackPrefs(prefs)
    suspend fun saveWatchProgress(videoId: Long, positionMs: Long) = videoRepository.saveWatchProgress(videoId, positionMs)
    suspend fun loadWatchProgress(videoId: Long): Long = videoRepository.getWatchProgress(videoId)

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
        viewModelScope.launch { videoPreferencesRepository.markVideosSeen(ids) }
    }

    fun onMarkVideoSeen(videoId: Long) {
        if (videoId < 0L) return
        viewModelScope.launch { videoPreferencesRepository.markVideosSeen(listOf(videoId)) }
    }

    fun onEnterSelectionMode(initialVideoId: Long? = null) {
        _uiState.update { it.withSelectionEntered(initialVideoId) }
    }

    fun onToggleVideoSelection(videoId: Long) {
        _uiState.update { it.withVideoSelectionToggled(videoId) }
    }

    fun onSelectAllVideos(videosInScope: List<Video>) {
        val scopeIds = videosInScope.map { it.id }.toSet()
        if (scopeIds.isEmpty()) return
        _uiState.update { it.withAllVideosSelected(scopeIds) }
    }

    fun onExitSelectionMode() {
        _uiState.update { it.copy(isSelectionMode = false, selectedVideoIds = emptySet()) }
    }

    fun onEnterTrashSelectionMode(initialVideoId: Long? = null) {
        _uiState.update { it.withTrashSelectionEntered(initialVideoId) }
    }

    fun onToggleTrashedVideoSelection(videoId: Long) {
        _uiState.update { it.withTrashedVideoSelectionToggled(videoId) }
    }

    fun onSelectAllTrashedVideos() {
        val allIds = _uiState.value.trashedVideos.map { it.id }.toSet()
        if (allIds.isEmpty()) return
        _uiState.update { it.withAllTrashedVideosSelected(allIds) }
    }

    fun onExitTrashSelectionMode() {
        _uiState.update { it.copy(isTrashSelectionMode = false, selectedTrashedVideoIds = emptySet()) }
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
            runCatchingCancellable { videoRepository.rescanDeviceVideos(forceRescan = true) }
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

    fun onResetAllVideoSettings() {
        viewModelScope.launch { videoPreferencesRepository.resetAllToDefaults() }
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
                    videoPreferencesRepository = videoPreferencesRepository,
                    computeDispatcher = Dispatchers.Default
                ) as T
            }
        }
    }
}
