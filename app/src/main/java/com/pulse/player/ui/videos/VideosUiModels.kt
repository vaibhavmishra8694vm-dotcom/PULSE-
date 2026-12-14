package com.pulse.player.ui.videos

import androidx.compose.runtime.Immutable
import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.HiddenFolderItem
import com.pulse.player.domain.model.NetworkStreamItem
import com.pulse.player.domain.model.RecentPlayedVideoItem
import com.pulse.player.domain.model.TrashedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoFolder
import com.pulse.player.domain.model.VideoHistoryEntry
import com.pulse.player.domain.model.VideoSortDirection
import com.pulse.player.domain.model.VideoSortField
import com.pulse.player.domain.model.VideoSortPreference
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

@Immutable
data class VideosUiState(
    val permissionState: VideoPermissionState = VideoPermissionState.RATIONALE,
    val isPartialMediaAccess: Boolean = false,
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

internal data class VideoLibraryCombinedSnapshot(
    val rawVideos: List<Video>,
    val prefs: VideoPreferences,
    val favoriteIdsOrdered: List<Long>,
    val historyEntries: List<VideoHistoryEntry>,
    val networkStreams: List<NetworkStreamItem>
)

fun sortVideos(
    videos: List<Video>,
    preference: VideoSortPreference
): List<Video> = VideosCatalogPipeline.sortVideosFast(videos, preference)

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

internal fun VideosUiState.withComputedCatalog(
    computed: ComputedVideoCatalog,
    hasReceivedFirstDbEmission: Boolean,
    hasCompletedInitialScan: Boolean
): VideosUiState {
    val prunedSelection = selectedVideoIds.intersect(computed.visibleIdSet)
    val keepSelectionMode = isSelectionMode && computed.visibleVideos.isNotEmpty()

    return copy(
        hasCompletedInitialLoad = hasCompletedInitialLoad ||
            (hasReceivedFirstDbEmission && hasCompletedInitialScan),
        sortPreference = computed.prefs.sortPreference,
        videoPreferences = computed.prefs,
        debouncedSearchQuery = computed.debouncedSearchQuery,
        visibleVideos = computed.visibleVideos,
        recentVideos = computed.recentVideos,
        recentPlayedVideos = computed.recentPlayedVideos,
        favoriteVideos = computed.favoriteVideos,
        folders = computed.folders,
        hiddenFolders = computed.hiddenFolders,
        searchResults = computed.searchResults,
        favoriteVideoIds = computed.favoriteVideoIds,
        networkStreams = computed.networkStreams,
        isSelectionMode = keepSelectionMode,
        selectedVideoIds = if (keepSelectionMode) prunedSelection else emptySet()
    )
}

internal fun VideosUiState.withSelectionEntered(initialVideoId: Long?): VideosUiState {
    val updated = if (initialVideoId != null) selectedVideoIds + initialVideoId else selectedVideoIds
    return copy(isSelectionMode = true, selectedVideoIds = updated)
}

internal fun VideosUiState.withVideoSelectionToggled(videoId: Long): VideosUiState {
    val nextSet = if (videoId in selectedVideoIds) selectedVideoIds - videoId else selectedVideoIds + videoId
    return copy(isSelectionMode = true, selectedVideoIds = nextSet)
}

internal fun VideosUiState.withAllVideosSelected(scopeIds: Set<Long>): VideosUiState {
    val allAlreadySelected = scopeIds.all { it in selectedVideoIds }
    return copy(
        isSelectionMode = true,
        selectedVideoIds = if (allAlreadySelected) emptySet() else scopeIds
    )
}

internal fun VideosUiState.withTrashSelectionEntered(initialVideoId: Long?): VideosUiState {
    val updated = if (initialVideoId != null) selectedTrashedVideoIds + initialVideoId else selectedTrashedVideoIds
    return copy(isTrashSelectionMode = true, selectedTrashedVideoIds = updated)
}

internal fun VideosUiState.withTrashedVideoSelectionToggled(videoId: Long): VideosUiState {
    val nextSet = if (videoId in selectedTrashedVideoIds) {
        selectedTrashedVideoIds - videoId
    } else {
        selectedTrashedVideoIds + videoId
    }
    return copy(isTrashSelectionMode = true, selectedTrashedVideoIds = nextSet)
}

internal fun VideosUiState.withAllTrashedVideosSelected(allIds: Set<Long>): VideosUiState {
    val allSelected = allIds.all { it in selectedTrashedVideoIds }
    return copy(
        isTrashSelectionMode = true,
        selectedTrashedVideoIds = if (allSelected) emptySet() else allIds
    )
}
