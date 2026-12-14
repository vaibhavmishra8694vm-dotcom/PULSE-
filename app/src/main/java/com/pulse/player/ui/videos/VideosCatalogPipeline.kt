package com.pulse.player.ui.videos

import com.pulse.player.data.preferences.VideoPreferences
import com.pulse.player.domain.model.HiddenFolderItem
import com.pulse.player.domain.model.NetworkStreamItem
import com.pulse.player.domain.model.RecentPlayedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoFolder
import com.pulse.player.domain.model.VideoHistoryEntry
import com.pulse.player.domain.model.VideoSortDirection
import com.pulse.player.domain.model.VideoSortField
import com.pulse.player.domain.model.VideoSortPreference
import com.pulse.player.domain.model.buildFavoriteVideos
import com.pulse.player.domain.model.buildRecentPlayedVideos
import com.pulse.player.domain.model.buildRecentlyAddedVideos
import java.util.Locale

data class ComputedVideoCatalog(
    val prefs: VideoPreferences,
    val visibleVideos: List<Video>,
    val visibleIdSet: Set<Long>,
    val recentVideos: List<Video>,
    val recentPlayedVideos: List<RecentPlayedVideoItem>,
    val favoriteVideos: List<Video>,
    val favoriteVideoIds: Set<Long>,
    val folders: List<VideoFolder>,
    val hiddenFolders: List<HiddenFolderItem>,
    val searchResults: List<Video>,
    val debouncedSearchQuery: String,
    val networkStreams: List<NetworkStreamItem>
)

/**
 * Cached off-main-thread transformation pipeline for large video libraries (1,000+ videos).
 * Independently caches sorted visible videos, folder grouping, hidden folders, and search matches
 * so typing in search or toggling a favorite does not re-sort or re-group all folders.
 */
class VideosCatalogPipeline(
    private val nowEpochSecondsProvider: () -> Long = { System.currentTimeMillis() / 1000L }
) {
    private var lastRawVideos: List<Video>? = null
    private var lastHiddenKeys: Set<String>? = null
    private var lastSortPreference: VideoSortPreference? = null
    private var lastSeenIds: Set<Long>? = null
    private var lastHistory: List<VideoHistoryEntry>? = null
    private var lastFavoriteIds: List<Long>? = null
    private var lastSearchQuery: String? = null
    private var lastSearchSource: List<Video>? = null

    private var cachedVisibleUnsorted: List<Video> = emptyList()
    private var cachedSortedVisible: List<Video> = emptyList()
    private var cachedVisibleIdSet: Set<Long> = emptySet()
    private var cachedRecentVideos: List<Video> = emptyList()
    private var cachedRecentPlayed: List<RecentPlayedVideoItem> = emptyList()
    private var cachedFavoriteVideos: List<Video> = emptyList()
    private var cachedFavoriteIdSet: Set<Long> = emptySet()
    private var cachedFolders: List<VideoFolder> = emptyList()
    private var cachedHiddenFolders: List<HiddenFolderItem> = emptyList()
    private var cachedSearchResults: List<Video> = emptyList()

    var sortRecomputeCount: Int = 0
        private set

    var folderRecomputeCount: Int = 0
        private set

    fun compute(
        rawVideos: List<Video>,
        prefs: VideoPreferences,
        favoriteIdsOrdered: List<Long>,
        historyEntries: List<VideoHistoryEntry>,
        networkStreams: List<NetworkStreamItem>,
        debouncedSearchQuery: String
    ): ComputedVideoCatalog {
        val rawChanged = lastRawVideos !== rawVideos && lastRawVideos != rawVideos
        val hiddenChanged = lastHiddenKeys != prefs.hiddenFolderKeys
        val sortChanged = lastSortPreference != prefs.sortPreference
        val seenChanged = lastSeenIds != prefs.seenVideoIds

        if (rawChanged || hiddenChanged) {
            val normalizedHidden = prefs.hiddenFolderKeys
                .map { it.trim().lowercase(Locale.ROOT) }
                .toSet()
            cachedVisibleUnsorted = rawVideos.filter { it.normalizedFolderKey !in normalizedHidden }
            cachedRecentVideos = buildRecentlyAddedVideos(
                visibleVideos = cachedVisibleUnsorted,
                nowEpochSeconds = nowEpochSecondsProvider()
            )
            cachedHiddenFolders = buildHiddenFoldersList(
                rawVideos = rawVideos,
                hiddenFolderKeys = prefs.hiddenFolderKeys
            )
        }

        if (rawChanged || hiddenChanged || sortChanged) {
            cachedSortedVisible = sortVideosFast(cachedVisibleUnsorted, prefs.sortPreference)
            cachedVisibleIdSet = cachedSortedVisible.mapTo(HashSet(cachedSortedVisible.size)) { it.id }
            sortRecomputeCount++
        }

        if (rawChanged || hiddenChanged || sortChanged || seenChanged) {
            cachedFolders = buildVideoFolders(
                videos = rawVideos,
                hiddenFolderKeys = prefs.hiddenFolderKeys,
                seenVideoIds = prefs.seenVideoIds,
                sortPreference = prefs.sortPreference
            )
            folderRecomputeCount++
        }

        if (rawChanged || hiddenChanged || lastHistory != historyEntries) {
            cachedRecentPlayed = buildRecentPlayedVideos(
                visibleVideos = cachedVisibleUnsorted,
                historyEntries = historyEntries
            )
            lastHistory = historyEntries
        }

        if (rawChanged || hiddenChanged || lastFavoriteIds != favoriteIdsOrdered) {
            cachedFavoriteVideos = buildFavoriteVideos(
                visibleVideos = cachedVisibleUnsorted,
                favoriteVideoIdsOrdered = favoriteIdsOrdered
            )
            cachedFavoriteIdSet = favoriteIdsOrdered.toSet()
            lastFavoriteIds = favoriteIdsOrdered
        }

        if (lastSearchQuery != debouncedSearchQuery || lastSearchSource !== cachedSortedVisible) {
            val trimmed = debouncedSearchQuery.trim()
            cachedSearchResults = if (trimmed.isBlank()) {
                cachedSortedVisible
            } else {
                cachedSortedVisible.filter { video ->
                    video.title.contains(trimmed, ignoreCase = true) ||
                        video.displayName.contains(trimmed, ignoreCase = true)
                }
            }
            lastSearchQuery = debouncedSearchQuery
            lastSearchSource = cachedSortedVisible
        }

        lastRawVideos = rawVideos
        lastHiddenKeys = prefs.hiddenFolderKeys
        lastSortPreference = prefs.sortPreference
        lastSeenIds = prefs.seenVideoIds

        return ComputedVideoCatalog(
            prefs = prefs,
            visibleVideos = cachedSortedVisible,
            visibleIdSet = cachedVisibleIdSet,
            recentVideos = cachedRecentVideos,
            recentPlayedVideos = cachedRecentPlayed,
            favoriteVideos = cachedFavoriteVideos,
            favoriteVideoIds = cachedFavoriteIdSet,
            folders = cachedFolders,
            hiddenFolders = cachedHiddenFolders,
            searchResults = cachedSearchResults,
            debouncedSearchQuery = debouncedSearchQuery,
            networkStreams = networkStreams
        )
    }

    companion object {
        private class KeyedVideo(
            val video: Video,
            val titleKey: String,
            val displayNameKey: String = ""
        )

        fun sortVideosFast(
            videos: List<Video>,
            preference: VideoSortPreference
        ): List<Video> {
            if (videos.size <= 1) return videos
            val keyed = when (preference.field) {
                VideoSortField.NAME -> videos.map {
                    KeyedVideo(
                        video = it,
                        titleKey = it.title.lowercase(Locale.ROOT),
                        displayNameKey = it.displayName.lowercase(Locale.ROOT)
                    )
                }
                else -> videos.map {
                    KeyedVideo(video = it, titleKey = it.title.lowercase(Locale.ROOT))
                }
            }
            val comparator = when (preference.field) {
                VideoSortField.NAME -> compareBy<KeyedVideo> { it.titleKey }
                    .thenBy { it.displayNameKey }
                    .thenBy { it.video.id }

                VideoSortField.DATE -> compareBy<KeyedVideo> { it.video.dateAddedSeconds }
                    .thenBy { it.titleKey }
                    .thenBy { it.video.id }

                VideoSortField.SIZE -> compareBy<KeyedVideo> { it.video.sizeBytes }
                    .thenBy { it.titleKey }
                    .thenBy { it.video.id }

                VideoSortField.DURATION -> compareBy<KeyedVideo> { it.video.durationMs }
                    .thenBy { it.titleKey }
                    .thenBy { it.video.id }
            }
            val sorted = when (preference.direction) {
                VideoSortDirection.ASC -> keyed.sortedWith(comparator)
                VideoSortDirection.DESC -> keyed.sortedWith(comparator.reversed())
            }
            return sorted.map { it.video }
        }

        fun buildHiddenFoldersList(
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
    }
}
