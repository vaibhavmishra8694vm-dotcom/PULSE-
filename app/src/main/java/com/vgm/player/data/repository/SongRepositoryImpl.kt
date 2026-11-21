package com.vgm.player.data.repository

import android.content.Context
import com.vgm.player.data.local.HistoryDao
import com.vgm.player.data.local.LikedSongEntity
import com.vgm.player.data.local.PlaylistDao
import com.vgm.player.data.local.QueueDao
import com.vgm.player.data.local.SongDao
import com.vgm.player.data.local.toEntity
import com.vgm.player.data.preferences.SettingsPreferencesRepository
import com.vgm.player.data.scanner.MediaStoreAudioScanner
import com.vgm.player.domain.model.DeviceFolder
import com.vgm.player.domain.model.Song
import com.vgm.player.domain.repository.SongRepository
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

    override suspend fun rescanDeviceAudio(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val settings = settingsPreferencesRepository?.getSettings()
            val minDurationMs = (settings?.minTrackDurationSeconds ?: 10).toLong() * 1_000L
            val excludedFolders = settings?.excludedFolders ?: emptySet()
            val scannedSongs = mediaStoreScanner.scanAudioFiles(
                minDurationMs = minDurationMs,
                excludedFolders = excludedFolders
            )
            val timestamp = System.currentTimeMillis()
            val entities = scannedSongs.map { it.toEntity(timestamp) }
            songDao.replaceAllSongs(entities)
            playlistDao?.deleteOrphanedPlaylistSongs()
            Result.success(entities.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun clearCacheAndRescan(): Result<Int> = withContext(Dispatchers.IO) {
        try {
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
            songDao.deleteSongById(songId)
            songDao.unlikeSong(songId)
            historyDao?.deleteSongHistoryAndStats(songId)
            playlistDao?.removeSongFromAllPlaylists(songId)
            queueDao?.removeSongFromSavedQueue(songId)
        }
    }
}
