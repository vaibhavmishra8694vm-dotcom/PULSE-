package com.example.domain.repository

import com.example.domain.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

interface SongRepository {
    /**
     * Reactive stream of songs cached in the local Room database.
     */
    fun observeSongs(): Flow<List<Song>>

    /**
     * Reactive stream of liked/favorite song IDs.
     */
    fun observeLikedSongIds(): Flow<Set<Long>> = emptyFlow()

    /**
     * Returns the current count of cached songs in Room.
     */
    suspend fun getCachedSongCount(): Int

    /**
     * Scans device audio files via MediaStore and updates the local Room cache.
     * Returns the number of scanned tracks.
     */
    suspend fun rescanDeviceAudio(): Result<Int>

    /**
     * Toggles the favorite state of [songId]. Returns true if now liked, false if unliked.
     */
    suspend fun toggleLikeSong(songId: Long): Boolean = false

    /**
     * Enriches missing metadata (such as bitrate or MIME type) on demand.
     */
    suspend fun enrichSongMetadata(song: Song): Song = song
}
