package com.pulse.player.domain.repository

import com.pulse.player.domain.model.NetworkStreamItem
import com.pulse.player.domain.model.TrashedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoBookmark
import com.pulse.player.domain.model.VideoHistoryEntry
import com.pulse.player.domain.model.VideoTrackPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface VideoRepository {
    fun observeVideos(): Flow<List<Video>>
    suspend fun getCachedVideoCount(): Int
    suspend fun rescanDeviceVideos(): Int
    suspend fun rescanDeviceVideos(forceRescan: Boolean): Int = rescanDeviceVideos()
    suspend fun purgeDeletedVideos(videoIds: List<Long>)
    suspend fun removeTrashedVideosFromCache(videoIds: List<Long>) = Unit
    suspend fun loadTrashedVideos(): List<TrashedVideoItem> = emptyList()
    suspend fun updateVideoName(videoId: Long, newTitle: String, newDisplayName: String)
    suspend fun saveWatchProgress(videoId: Long, positionMs: Long)
    suspend fun getWatchProgress(videoId: Long): Long = 0L
    suspend fun clearAllWatchProgress() = Unit

    // V3 Bookmarks
    fun observeBookmarks(videoId: Long): Flow<List<VideoBookmark>> = flowOf(emptyList())
    suspend fun addBookmark(videoId: Long, positionMs: Long, label: String): Long = 0L
    suspend fun deleteBookmark(bookmarkId: Long) = Unit

    // V3 / F1 Favorites
    fun observeFavoriteVideoIds(): Flow<Set<Long>> = flowOf(emptySet())
    fun observeFavoriteVideoIdsOrdered(): Flow<List<Long>> = flowOf(emptyList())
    suspend fun toggleFavoriteVideo(videoId: Long): Boolean = false
    suspend fun addFavoriteVideos(videoIds: Collection<Long>) = Unit

    // F1 Watch History
    fun observeVideoHistory(): Flow<List<VideoHistoryEntry>> = flowOf(emptyList())
    suspend fun recordVideoPlayed(videoId: Long, playedAtMs: Long = System.currentTimeMillis()) = Unit
    suspend fun removeVideoFromHistory(videoId: Long) = Unit
    suspend fun clearVideoHistory() = Unit

    // F1 Network Streams
    fun observeNetworkStreams(): Flow<List<NetworkStreamItem>> = flowOf(emptyList())
    suspend fun saveNetworkStream(url: String, title: String, playedAtMs: Long = System.currentTimeMillis()) = Unit
    suspend fun updateNetworkStreamTitle(url: String, title: String) = Unit
    suspend fun deleteNetworkStream(url: String) = Unit
    suspend fun clearNetworkStreams() = Unit

    // V3 Per-video subtitle & audio track/delay prefs
    suspend fun getTrackPrefs(videoId: Long): VideoTrackPrefs? = null
    suspend fun saveTrackPrefs(prefs: VideoTrackPrefs) = Unit
}
