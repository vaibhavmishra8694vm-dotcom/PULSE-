package com.pulse.player.domain.repository

import com.pulse.player.domain.model.DeviceFolder
import com.pulse.player.domain.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface SongRepository {
    /**
     * Reactive stream of songs cached in the local Room database.
     */
    fun observeSongs(): Flow<List<Song>>

    /**
     * Reactive stream of liked/favorite song IDs.
     */
    fun observeLikedSongIds(): Flow<Set<Long>> = flowOf(emptySet())

    /**
     * Returns the current count of cached songs in Room.
     */
    suspend fun getCachedSongCount(): Int

    /**
     * Scans device audio files via MediaStore and updates the local Room cache.
     * Returns the number of scanned tracks.
     */
    suspend fun rescanDeviceAudio(): Result<Int>

    suspend fun rescanDeviceAudio(forceRescan: Boolean): Result<Int> = rescanDeviceAudio()

    /**
     * Clears cached songs in Room and performs a fresh MediaStore scan.
     */
    suspend fun clearCacheAndRescan(): Result<Int> = rescanDeviceAudio()

    /**
     * Scans non-system audio folders on the device for folder blacklist configuration.
     */
    suspend fun scanDeviceFolders(): Result<List<DeviceFolder>> = Result.success(emptyList())

    /**
     * Toggles the favorite state of [songId]. Returns true if now liked, false if unliked.
     */
    suspend fun toggleLikeSong(songId: Long): Boolean = false

    /**
     * Enriches missing metadata (such as bitrate or MIME type) on demand.
     */
    suspend fun enrichSongMetadata(song: Song): Song = song

    /**
     * Purges all local database records for a song after its audio file was deleted from device storage.
     */
    suspend fun purgeDeletedSong(songId: Long) = Unit
}
