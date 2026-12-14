package com.pulse.player.domain.repository

import com.pulse.player.domain.model.AddToPlaylistResult
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RemovedPlaylistSong
import com.pulse.player.domain.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface PlaylistRepository {
    fun observePlaylists(songsFlow: Flow<List<Song>>): Flow<List<Playlist>> = flowOf(emptyList())

    suspend fun createPlaylist(name: String): Long? = null

    suspend fun renamePlaylist(playlistId: Long, newName: String): Boolean = false

    suspend fun deletePlaylist(playlistId: Long) {}

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long): AddToPlaylistResult? = null

    suspend fun createPlaylistAndAddSong(name: String, songId: Long): Long? = null

    suspend fun removeSongFromPlaylist(playlistId: Long, song: Song): RemovedPlaylistSong? = null

    suspend fun restoreSongToPlaylist(removed: RemovedPlaylistSong) {}

    suspend fun reorderPlaylistSongs(playlistId: Long, orderedSongIds: List<Long>) {}

    suspend fun cleanupOrphanedSongs(): Int = 0
}
