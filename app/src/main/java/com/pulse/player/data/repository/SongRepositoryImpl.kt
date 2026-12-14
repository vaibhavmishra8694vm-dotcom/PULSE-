package com.pulse.player.data.repository

import android.content.Context
import com.pulse.player.data.local.HistoryDao
import com.pulse.player.data.local.LikedSongEntity
import com.pulse.player.data.local.PlaylistDao
import com.pulse.player.data.local.QueueDao
import com.pulse.player.data.local.SongDao
import com.pulse.player.data.local.toEntity
import com.pulse.player.data.preferences.SettingsPreferencesRepository
import com.pulse.player.data.scanner.MediaStoreAudioScanner
import com.pulse.player.data.scanner.ScanFingerprint
import com.pulse.player.data.scanner.computeIncrementalScanDiff
import com.pulse.player.domain.model.DeviceFolder
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.repository.SongRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SongRepositoryImpl(
    private val appContext: Context,
    private val songDao: SongDao,
    private val mediaStoreScanner: MediaStoreAudioScanner,
    private val settingsPreferencesRepository: SettingsPreferencesRepository? = null,
    private val playlistDao: PlaylistDao? = null,
    private val historyDao: HistoryDao? = null,
    private val queueDao: QueueDao? = null
) : SongRepository {

    @Volatile
    private var lastSyncedGeneration: Long? = null

    @Volatile
    private var lastFilterSignature: Pair<Long, Set<String>>? = null

    override fun observeSongs(): Flow<List<Song>> {
        return songDao.observeAllSongs().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeLikedSongIds(): Flow<Set<Long>> {
        return songDao.observeLikedSongIds().map { it.toSet() }
    }

    override suspend fun getCachedSongCount(): Int = withContext(Dispatchers.IO) {
        songDao.getSongCount()
    }

    override suspend fun rescanDeviceAudio(): Result<Int> = rescanDeviceAudio(forceRescan = false)

    override suspend fun rescanDeviceAudio(forceRescan: Boolean): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val settings = settingsPreferencesRepository?.getSettings()
            val minDurationMs = (settings?.minTrackDurationSeconds ?: 10).toLong() * 1_000L
            val excludedFolders = settings?.excludedFolders ?: emptySet()
            val filterSignature = minDurationMs to excludedFolders

            val currentGeneration = MediaStoreAudioScanner.getExternalMediaGeneration(appContext)
            if (!forceRescan &&
                currentGeneration != null &&
                currentGeneration == lastSyncedGeneration &&
                filterSignature == lastFilterSignature
            ) {
                val cachedCount = songDao.getSongCount()
                if (cachedCount > 0) {
                    return@withContext Result.success(cachedCount)
                }
            }

            val scannedSongs = mediaStoreScanner.scanAudioFiles(
                minDurationMs = minDurationMs,
                excludedFolders = excludedFolders
            )
            val existingMeta = songDao.getAllScanMeta().associate { meta ->
                meta.id to ScanFingerprint(
                    dateModifiedSeconds = meta.dateModifiedSeconds,
                    sizeBytes = meta.sizeBytes
                )
            }
            val diff = computeIncrementalScanDiff(
                existing = existingMeta,
                scanned = scannedSongs,
                idSelector = { it.id },
                dateModifiedSelector = { it.dateModifiedSeconds },
                sizeBytesSelector = { it.sizeBytes }
            )

            if (diff.hasChanges) {
                val timestamp = System.currentTimeMillis()
                val entitiesToUpsert = diff.toUpsert.map { it.toEntity(timestamp) }
                songDao.applyIncrementalSync(
                    toUpsert = entitiesToUpsert,
                    toDeleteIds = diff.toDeleteIds
                )
                if (diff.toDeleteIds.isNotEmpty()) {
                    playlistDao?.deleteOrphanedPlaylistSongs()
                }
            }

            lastSyncedGeneration = currentGeneration
            lastFilterSignature = filterSignature
            Result.success(scannedSongs.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun clearCacheAndRescan(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            lastSyncedGeneration = null
            lastFilterSignature = null
            songDao.clearAllSongs()
            rescanDeviceAudio()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun scanDeviceFolders(): Result<List<DeviceFolder>> = withContext(Dispatchers.IO) {
        try {
            val excluded = settingsPreferencesRepository?.getSettings()?.excludedFolders ?: emptySet()
            val folders = mediaStoreScanner.scanDeviceFolders(excluded)
            Result.success(folders)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun toggleLikeSong(songId: Long): Boolean = withContext(Dispatchers.IO) {
        val currentlyLiked = songDao.isSongLiked(songId)
        if (currentlyLiked) {
            songDao.unlikeSong(songId)
            false
        } else {
            songDao.likeSong(LikedSongEntity(songId = songId))
            true
        }
    }

    override suspend fun enrichSongMetadata(song: Song): Song {
        return mediaStoreScanner.enrichSongMetadata(appContext, song)
    }

    override suspend fun purgeDeletedSong(songId: Long) {
        withContext(Dispatchers.IO) {
            lastSyncedGeneration = null
            songDao.deleteSongById(songId)
            songDao.unlikeSong(songId)
            historyDao?.deleteSongHistoryAndStats(songId)
            playlistDao?.removeSongFromAllPlaylists(songId)
            queueDao?.removeSongFromSavedQueue(songId)
        }
    }
}
