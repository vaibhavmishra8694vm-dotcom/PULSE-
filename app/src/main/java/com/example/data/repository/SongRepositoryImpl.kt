package com.example.data.repository

import android.content.Context
import com.example.data.local.LikedSongEntity
import com.example.data.local.SongDao
import com.example.data.local.toEntity
import com.example.data.scanner.MediaStoreAudioScanner
import com.example.domain.model.Song
import com.example.domain.repository.SongRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class SongRepositoryImpl(
    private val appContext: Context,
    private val songDao: SongDao,
    private val mediaStoreScanner: MediaStoreAudioScanner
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
            val scannedSongs = mediaStoreScanner.scanAudioFiles()
            val timestamp = System.currentTimeMillis()
            val entities = scannedSongs.map { it.toEntity(timestamp) }
            songDao.replaceAllSongs(entities)
            Result.success(entities.size)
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
}
