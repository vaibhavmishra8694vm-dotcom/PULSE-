package com.pulse.player.data.repository

import com.pulse.player.data.local.PlaylistDao
import com.pulse.player.data.local.PlaylistEntity
import com.pulse.player.domain.model.AddToPlaylistOutcome
import com.pulse.player.domain.model.AddToPlaylistResult
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.RemovedPlaylistSong
import com.pulse.player.domain.model.Song
import com.pulse.player.domain.repository.PlaylistRepository
import com.pulse.player.security.FilenameSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

class RoomPlaylistRepository(
    private val playlistDao: PlaylistDao
) : PlaylistRepository {

    override fun observePlaylists(songsFlow: Flow<List<Song>>): Flow<List<Playlist>> {
        return combine(
            playlistDao.observeAllPlaylists(),
            playlistDao.observeAllPlaylistSongs(),
            songsFlow
        ) { playlistEntities, playlistSongEntities, librarySongs ->
            val songsById = librarySongs.associateBy { it.id }
            val entriesByPlaylist = playlistSongEntities.groupBy { it.playlistId }
            playlistEntities.map { entity ->
                val resolvedSongs = entriesByPlaylist[entity.id]
                    .orEmpty()
                    .sortedBy { it.position }
                    .mapNotNull { entry -> songsById[entry.songId] }
                Playlist(
                    id = entity.id,
                    name = entity.name,
                    createdAt = entity.createdAt,
                    songs = resolvedSongs
                )
            }
        }
    }

    override suspend fun createPlaylist(name: String): Long? = withContext(Dispatchers.IO) {
        val sanitized = FilenameSanitizer.sanitize(name) ?: return@withContext null
        playlistDao.insertPlaylist(PlaylistEntity(name = sanitized))
    }

    override suspend fun renamePlaylist(playlistId: Long, newName: String): Boolean =
        withContext(Dispatchers.IO) {
            val sanitized = FilenameSanitizer.sanitize(newName) ?: return@withContext false
            playlistDao.renamePlaylist(playlistId, sanitized)
            true
        }

    override suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        playlistDao.deletePlaylistById(playlistId)
    }

    override suspend fun addSongToPlaylist(
        playlistId: Long,
        songId: Long
    ): AddToPlaylistResult? = withContext(Dispatchers.IO) {
        val playlist = playlistDao.getPlaylistById(playlistId)
            ?: return@withContext AddToPlaylistResult(
                playlistId = playlistId,
                playlistName = "",
                outcome = AddToPlaylistOutcome.PLAYLIST_NOT_FOUND
            )
        val added = playlistDao.addSongToPlaylist(playlistId, songId)
        AddToPlaylistResult(
            playlistId = playlist.id,
            playlistName = playlist.name,
            outcome = if (added) AddToPlaylistOutcome.ADDED else AddToPlaylistOutcome.ALREADY_EXISTS
        )
    }

    override suspend fun createPlaylistAndAddSong(name: String, songId: Long): Long? =
        withContext(Dispatchers.IO) {
            val sanitized = FilenameSanitizer.sanitize(name) ?: return@withContext null
            val playlistId = playlistDao.insertPlaylist(PlaylistEntity(name = sanitized))
            playlistDao.addSongToPlaylist(playlistId, songId)
            playlistId
        }

    override suspend fun removeSongFromPlaylist(
        playlistId: Long,
        song: Song
    ): RemovedPlaylistSong? = withContext(Dispatchers.IO) {
        val playlist = playlistDao.getPlaylistById(playlistId) ?: return@withContext null
        val removedPos = playlistDao.removeSongFromPlaylist(playlistId, song.id)
            ?: return@withContext null
        RemovedPlaylistSong(
            playlistId = playlist.id,
            playlistName = playlist.name,
            song = song,
            originalPosition = removedPos
        )
    }

    override suspend fun restoreSongToPlaylist(removed: RemovedPlaylistSong) =
        withContext(Dispatchers.IO) {
            playlistDao.restoreSongToPlaylist(
                playlistId = removed.playlistId,
                songId = removed.song.id,
                position = removed.originalPosition
            )
        }

    override suspend fun reorderPlaylistSongs(playlistId: Long, orderedSongIds: List<Long>) =
        withContext(Dispatchers.IO) {
            playlistDao.updatePlaylistOrder(playlistId, orderedSongIds)
        }

    override suspend fun cleanupOrphanedSongs(): Int = withContext(Dispatchers.IO) {
        playlistDao.deleteOrphanedPlaylistSongs()
    }
}
