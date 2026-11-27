package com.vgm.player.data.repository

import com.vgm.player.data.local.VideoBookmarkEntity
import com.vgm.player.data.local.VideoDao
import com.vgm.player.data.local.VideoFavoriteEntity
import com.vgm.player.data.local.VideoProgressEntity
import com.vgm.player.data.local.toDomain
import com.vgm.player.data.local.toEntity
import com.vgm.player.data.scanner.MediaStoreVideoScanner
import com.vgm.player.domain.model.Video
import com.vgm.player.domain.model.VideoBookmark
import com.vgm.player.domain.model.VideoTrackPrefs
import com.vgm.player.domain.repository.VideoRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class VideoRepositoryImpl(
    private val videoDao: VideoDao,
    private val mediaStoreVideoScanner: MediaStoreVideoScanner
) : VideoRepository {

    override fun observeVideos(): Flow<List<Video>> {
        return combine(
            videoDao.observeAllVideos(),
            videoDao.observeAllProgress()
        ) { videoEntities, progressEntities ->
            val progressMap = progressEntities.associate { it.videoId to it.positionMs }
            videoEntities.map { entity ->
                entity.toDomain(watchedPositionMs = progressMap[entity.id] ?: 0L)
            }
        }
    }

    override suspend fun getCachedVideoCount(): Int = withContext(Dispatchers.IO) {
        videoDao.getVideoCount()
    }

    override suspend fun rescanDeviceVideos(): Int = withContext(Dispatchers.IO) {
        val scanned = mediaStoreVideoScanner.scanDeviceVideos()
        videoDao.replaceAllVideos(scanned.map { it.toEntity() })
        scanned.size
    }

    override suspend fun purgeDeletedVideos(videoIds: List<Long>) {
        if (videoIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            videoDao.purgeDeletedVideos(videoIds)
        }
    }

    override suspend fun updateVideoName(videoId: Long, newTitle: String, newDisplayName: String) {
        withContext(Dispatchers.IO) {
            videoDao.updateVideoName(
                videoId = videoId,
                title = newTitle,
                displayName = newDisplayName
            )
        }
    }

    override suspend fun saveWatchProgress(videoId: Long, positionMs: Long) {
        withContext(Dispatchers.IO) {
            videoDao.upsertProgress(
                VideoProgressEntity(
                    videoId = videoId,
                    positionMs = positionMs.coerceAtLeast(0L)
                )
            )
        }
    }

    override suspend fun getWatchProgress(videoId: Long): Long = withContext(Dispatchers.IO) {
        videoDao.getProgressForVideo(videoId) ?: 0L
    }

    override fun observeBookmarks(videoId: Long): Flow<List<VideoBookmark>> {
        return videoDao.observeBookmarks(videoId).map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun addBookmark(videoId: Long, positionMs: Long, label: String): Long =
        withContext(Dispatchers.IO) {
            videoDao.insertBookmark(
                VideoBookmarkEntity(
                    videoId = videoId,
                    positionMs = positionMs.coerceAtLeast(0L),
                    label = label.trim(),
                    createdAtMs = System.currentTimeMillis()
                )
            )
        }

    override suspend fun deleteBookmark(bookmarkId: Long) {
        withContext(Dispatchers.IO) {
            videoDao.deleteBookmarkById(bookmarkId)
        }
    }

    override fun observeFavoriteVideoIds(): Flow<Set<Long>> {
        return videoDao.observeFavoriteVideoIds().map { it.toSet() }
    }

    override suspend fun toggleFavoriteVideo(videoId: Long): Boolean = withContext(Dispatchers.IO) {
        val currentlyFavorite = videoDao.isFavoriteVideo(videoId)
        if (currentlyFavorite) {
            videoDao.removeFavoriteVideo(videoId)
            false
        } else {
            videoDao.insertFavoriteVideo(
                VideoFavoriteEntity(
                    videoId = videoId,
                    favoritedAtMs = System.currentTimeMillis()
                )
            )
            true
        }
    }

    override suspend fun getTrackPrefs(videoId: Long): VideoTrackPrefs? = withContext(Dispatchers.IO) {
        videoDao.getTrackPrefs(videoId)?.toDomain()
    }

    override suspend fun saveTrackPrefs(prefs: VideoTrackPrefs) {
        withContext(Dispatchers.IO) {
            videoDao.upsertTrackPrefs(prefs.toEntity())
        }
    }
}
