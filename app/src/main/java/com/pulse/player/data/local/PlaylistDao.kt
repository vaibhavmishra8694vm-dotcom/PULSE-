package com.pulse.player.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC, id DESC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_songs ORDER BY playlistId ASC, position ASC")
    fun observeAllPlaylistSongs(): Flow<List<PlaylistSongEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId")
    suspend fun getPlaylistById(playlistId: Long): PlaylistEntity?

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getSongsForPlaylist(playlistId: Long): List<PlaylistSongEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId)")
    suspend fun isSongInPlaylist(playlistId: Long, songId: Long): Boolean

    @Query("SELECT MAX(position) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int?

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylistById(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistSong(entry: PlaylistSongEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistSongs(entries: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun deletePlaylistSong(playlistId: Long, songId: Long)

    @Query("SELECT DISTINCT playlistId FROM playlist_songs WHERE songId = :songId")
    suspend fun getPlaylistIdsContainingSong(songId: Long): List<Long>

    @Query("DELETE FROM playlist_songs WHERE songId = :songId")
    suspend fun deleteSongFromAllPlaylists(songId: Long)

    @Transaction
    suspend fun removeSongFromAllPlaylists(songId: Long) {
        val affectedPlaylistIds = getPlaylistIdsContainingSong(songId)
        if (affectedPlaylistIds.isEmpty()) return
        deleteSongFromAllPlaylists(songId)
        affectedPlaylistIds.forEach { playlistId ->
            val remaining = getSongsForPlaylist(playlistId)
                .mapIndexed { index, entry -> entry.copy(position = index) }
            if (remaining.isNotEmpty()) {
                upsertPlaylistSongs(remaining)
            }
        }
    }

    @Query("DELETE FROM playlist_songs WHERE songId NOT IN (SELECT id FROM songs)")
    suspend fun deleteOrphanedPlaylistSongs(): Int

    @Transaction
    suspend fun addSongToPlaylist(playlistId: Long, songId: Long): Boolean {
        if (getPlaylistById(playlistId) == null) return false
        if (isSongInPlaylist(playlistId, songId)) return false
        val nextPosition = (getMaxPosition(playlistId) ?: -1) + 1
        insertPlaylistSong(
            PlaylistSongEntity(
                playlistId = playlistId,
                songId = songId,
                position = nextPosition
            )
        )
        return true
    }

    @Transaction
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long): Int? {
        val existing = getSongsForPlaylist(playlistId)
        val removedIndex = existing.indexOfFirst { it.songId == songId }
        if (removedIndex < 0) return null
        deletePlaylistSong(playlistId, songId)
        val remaining = existing
            .filterNot { it.songId == songId }
            .mapIndexed { index, entry -> entry.copy(position = index) }
        if (remaining.isNotEmpty()) {
            upsertPlaylistSongs(remaining)
        }
        return removedIndex
    }

    @Transaction
    suspend fun restoreSongToPlaylist(playlistId: Long, songId: Long, position: Int) {
        if (getPlaylistById(playlistId) == null) return
        val existing = getSongsForPlaylist(playlistId)
            .filterNot { it.songId == songId }
            .map { it.songId }
            .toMutableList()
        val insertIndex = position.coerceIn(0, existing.size)
        existing.add(insertIndex, songId)
        val reindexed = existing.mapIndexed { index, id ->
            PlaylistSongEntity(playlistId = playlistId, songId = id, position = index)
        }
        upsertPlaylistSongs(reindexed)
    }

    @Transaction
    suspend fun updatePlaylistOrder(playlistId: Long, orderedVisibleSongIds: List<Long>) {
        if (getPlaylistById(playlistId) == null) return
        val existing = getSongsForPlaylist(playlistId)
        val visibleSet = orderedVisibleSongIds.toHashSet()
        val hiddenTailIds = existing
            .map { it.songId }
            .filterNot { it in visibleSet }
        val finalOrder = orderedVisibleSongIds + hiddenTailIds
        val updated = finalOrder.mapIndexed { index, id ->
            PlaylistSongEntity(playlistId = playlistId, songId = id, position = index)
        }
        if (updated.isNotEmpty()) {
            upsertPlaylistSongs(updated)
        }
    }
}
