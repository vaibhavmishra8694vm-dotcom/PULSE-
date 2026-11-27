package com.vgm.player.domain.repository

import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoBookmark
import com.vgm.player.domain.model.VideoTrackPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface VideoRepository {
    fun observeVideos(): Flow<List<Video>>
    suspend fun getCachedVideoCount(): Int
    suspend fun rescanDeviceVideos(): Int
    suspend fun purgeDeletedVideos(videoIds: List<Long>)
    suspend fun updateVideoName(videoId: Long, newTitle: String, newDisplayName: String)
    suspend fun saveWatchProgress(videoId: Long, positionMs: Long)
    suspend fun getWatchProgress(videoId: Long): Long = 0L

    // V3 Bookmarks
    fun observeBookmarks(videoId: Long): Flow<List<VideoBookmark>> = flowOf(emptyList())
    suspend fun addBookmark(videoId: Long, positionMs: Long, label: String): Long = 0L
    suspend fun deleteBookmark(bookmarkId: Long) = Unit

    // V3 Favorites
    fun observeFavoriteVideoIds(): Flow<Set<Long>> = flowOf(emptySet())
    suspend fun toggleFavoriteVideo(videoId: Long): Boolean = false

    // V3 Per-video subtitle & audio track/delay prefs
    suspend fun getTrackPrefs(videoId: Long): VideoTrackPrefs? = null
    suspend fun saveTrackPrefs(prefs: VideoTrackPrefs) = Unit
}
