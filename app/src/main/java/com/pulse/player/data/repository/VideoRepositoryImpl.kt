package com.pulse.player.data.repository

import android.content.Context
import com.pulse.player.data.local.NetworkStreamEntity
import com.pulse.player.data.local.VideoBookmarkEntity
import com.pulse.player.data.local.VideoDao
import com.pulse.player.data.local.VideoFavoriteEntity
import com.pulse.player.data.local.VideoHistoryEntity
import com.pulse.player.data.local.VideoProgressEntity
import com.pulse.player.data.local.toDomain
import com.pulse.player.data.local.toEntity
import com.pulse.player.data.scanner.MediaStoreAudioScanner
import com.pulse.player.data.scanner.MediaStoreVideoScanner
import com.pulse.player.data.scanner.ScanFingerprint
import com.pulse.player.data.scanner.computeIncrementalScanDiff
import com.pulse.player.domain.model.NetworkStreamItem
import com.pulse.player.domain.model.TrashedVideoItem
import com.pulse.player.domain.model.Video
import com.pulse.player.domain.model.VideoBookmark
import com.pulse.player.domain.model.VideoHistoryEntry
import com.pulse.player.domain.model.VideoTrackPrefs
import com.pulse.player.domain.model.findOrphanVideoMetadataIds
import com.pulse.player.domain.repository.VideoRepository
import com.pulse.player.security.FilenameSanitizer
import com.pulse.player.security.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class VideoRepositoryImpl(
    private val videoDao: VideoDao,
    private val mediaStoreVideoScanner: MediaStoreVideoScanner,
    private val appContext: Context? = null
) : VideoRepository {

    @Volatile
    private var lastSyncedGeneration: Long? = null

    @Volatile
    private var hasCleanedOrphansOnce: Boolean = false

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

    override suspend fun rescanDeviceVideos(): Int = rescanDeviceVideos(forceRescan = false)

    override suspend fun rescanDeviceVideos(forceRescan: Boolean): Int = withContext(Dispatchers.IO) {
        val currentGeneration = appContext?.let { MediaStoreAudioScanner.getExternalMediaGeneration(it) }
        if (!forceRescan && currentGeneration != null && currentGeneration == lastSyncedGeneration) {
            val cachedCount = videoDao.getVideoCount()
            if (cachedCount > 0) {
                return@withContext cachedCount
            }
        }

        val scanned = mediaStoreVideoScanner.scanDeviceVideos()
        val existingMeta = videoDao.getAllScanMeta().associate { meta ->
            meta.id to ScanFingerprint(
                dateModifiedSeconds = meta.dateModifiedSeconds,
                sizeBytes = meta.sizeBytes
            )
        }
        val diff = computeIncrementalScanDiff(
            existing = existingMeta,
            scanned = scanned,
            idSelector = { it.id },
            dateModifiedSelector = { it.dateModifiedSeconds },
            sizeBytesSelector = { it.sizeBytes }
        )

        if (diff.hasChanges) {
            videoDao.applyIncrementalSync(
                toUpsert = diff.toUpsert.map { it.toEntity() },
                toDeleteIds = diff.toDeleteIds
            )
        }

        // Clean up favorites and history for videos permanently deleted outside the app,
        // while preserving metadata for videos still in system Trash.
        // Only perform the extra trash query when deletions occurred or on initial sync.
        if (!hasCleanedOrphansOnce || diff.toDeleteIds.isNotEmpty()) {
            hasCleanedOrphansOnce = true
            val visibleIds = scanned.map { it.id }.toSet()
            val trashedIds = runCatchingCancellable {
                mediaStoreVideoScanner.scanTrashedVideos().map { it.id }.toSet()
            }.getOrDefault(emptySet())

            val storedFavoriteIds = videoDao.getAllFavoriteVideoIds()
            val orphanFavoriteIds = findOrphanVideoMetadataIds(
                storedIds = storedFavoriteIds,
                visibleVideoIds = visibleIds,
                trashedVideoIds = trashedIds
            )
            if (orphanFavoriteIds.isNotEmpty()) {
                orphanFavoriteIds.chunked(500).forEach { chunk ->
                    videoDao.deleteFavoritesByVideoIds(chunk)
                }
            }

            val storedHistoryIds = videoDao.getAllHistoryVideoIds()
            val orphanHistoryIds = findOrphanVideoMetadataIds(
                storedIds = storedHistoryIds,
                visibleVideoIds = visibleIds,
                trashedVideoIds = trashedIds
            )
            if (orphanHistoryIds.isNotEmpty()) {
                orphanHistoryIds.chunked(500).forEach { chunk ->
                    videoDao.deleteHistoryByVideoIds(chunk)
                }
            }
        }

        lastSyncedGeneration = currentGeneration
        scanned.size
    }

    override suspend fun purgeDeletedVideos(videoIds: List<Long>) {
        if (videoIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            lastSyncedGeneration = null
            videoDao.purgeDeletedVideos(videoIds)
        }
    }

    override suspend fun removeTrashedVideosFromCache(videoIds: List<Long>) {
        if (videoIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            lastSyncedGeneration = null
            // Remove only from visible video cache; preserve favorites, history, progress, bookmarks & track prefs
            videoIds.chunked(500).forEach { chunk ->
                videoDao.deleteVideosByIds(chunk)
            }
        }
    }

    override suspend fun loadTrashedVideos(): List<TrashedVideoItem> = withContext(Dispatchers.IO) {
        mediaStoreVideoScanner.scanTrashedVideos()
    }

    override suspend fun updateVideoName(videoId: Long, newTitle: String, newDisplayName: String) {
        val cleanTitle = FilenameSanitizer.sanitize(newTitle) ?: return
        val cleanDisplayName = FilenameSanitizer.sanitize(newDisplayName) ?: return
        withContext(Dispatchers.IO) {
            videoDao.updateVideoName(
                videoId = videoId,
                title = cleanTitle,
                displayName = cleanDisplayName
            )
        }
    }

    override suspend fun saveWatchProgress(videoId: Long, positionMs: Long) {
        if (videoId < 0L) return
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
        if (videoId < 0L) return@withContext 0L
        videoDao.getProgressForVideo(videoId) ?: 0L
    }

    override suspend fun clearAllWatchProgress() {
        withContext(Dispatchers.IO) {
            videoDao.clearAllWatchProgress()
        }
    }

    override fun observeBookmarks(videoId: Long): Flow<List<VideoBookmark>> {
        return videoDao.observeBookmarks(videoId).map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun addBookmark(videoId: Long, positionMs: Long, label: String): Long =
        withContext(Dispatchers.IO) {
            val cleanLabel = FilenameSanitizer.sanitize(label).orEmpty()
            videoDao.insertBookmark(
                VideoBookmarkEntity(
                    videoId = videoId,
                    positionMs = positionMs.coerceAtLeast(0L),
                    label = cleanLabel,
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

    override fun observeFavoriteVideoIdsOrdered(): Flow<List<Long>> {
        return videoDao.observeFavoriteVideoIds()
    }

    override suspend fun toggleFavoriteVideo(videoId: Long): Boolean = withContext(Dispatchers.IO) {
        if (videoId < 0L) return@withContext false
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

    override suspend fun addFavoriteVideos(videoIds: Collection<Long>) {
        val validIds = videoIds.filter { it >= 0L }.distinct()
        if (validIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val entities = validIds.mapIndexed { idx, id ->
                VideoFavoriteEntity(
                    videoId = id,
                    favoritedAtMs = now + idx
                )
            }
            videoDao.insertFavoriteVideos(entities)
        }
    }

    override fun observeVideoHistory(): Flow<List<VideoHistoryEntry>> {
        return videoDao.observeVideoHistory().map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun recordVideoPlayed(videoId: Long, playedAtMs: Long) {
        if (videoId < 0L) return
        withContext(Dispatchers.IO) {
            videoDao.upsertVideoHistory(
                VideoHistoryEntity(
                    videoId = videoId,
                    lastPlayedAt = playedAtMs
                )
            )
        }
    }

    override suspend fun removeVideoFromHistory(videoId: Long) {
        withContext(Dispatchers.IO) {
            videoDao.removeVideoHistory(videoId)
        }
    }

    override suspend fun clearVideoHistory() {
        withContext(Dispatchers.IO) {
            videoDao.clearVideoHistory()
        }
    }

    override fun observeNetworkStreams(): Flow<List<NetworkStreamItem>> {
        return videoDao.observeNetworkStreams().map { list ->
            list.map { it.toDomain() }
        }
    }

    override suspend fun saveNetworkStream(url: String, title: String, playedAtMs: Long) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val cleanTitle = FilenameSanitizer.sanitizeOrFallback(title, cleanUrl)
        withContext(Dispatchers.IO) {
            videoDao.upsertNetworkStream(
                NetworkStreamEntity(
                    url = cleanUrl,
                    title = cleanTitle,
                    lastPlayedAt = playedAtMs
                )
            )
        }
    }

    override suspend fun updateNetworkStreamTitle(url: String, title: String) {
        val cleanTitle = FilenameSanitizer.sanitize(title) ?: return
        withContext(Dispatchers.IO) {
            videoDao.updateNetworkStreamTitle(url = url, title = cleanTitle)
        }
    }

    override suspend fun deleteNetworkStream(url: String) {
        withContext(Dispatchers.IO) {
            videoDao.deleteNetworkStream(url)
        }
    }

    override suspend fun clearNetworkStreams() {
        withContext(Dispatchers.IO) {
            videoDao.clearNetworkStreams()
        }
    }

    override suspend fun getTrackPrefs(videoId: Long): VideoTrackPrefs? = withContext(Dispatchers.IO) {
        if (videoId < 0L) return@withContext null
        videoDao.getTrackPrefs(videoId)?.toDomain()
    }

    override suspend fun saveTrackPrefs(prefs: VideoTrackPrefs) {
        if (prefs.videoId < 0L) return
        withContext(Dispatchers.IO) {
            videoDao.upsertTrackPrefs(prefs.toEntity())
        }
    }
}
