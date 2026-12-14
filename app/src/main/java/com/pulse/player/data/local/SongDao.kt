package com.pulse.player.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongs(): Flow<List<SongEntity>>

    @Query("SELECT id, dateModifiedSeconds, sizeBytes FROM songs")
    suspend fun getAllScanMeta(): List<SongScanMeta>

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun getSongCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSongs(songs: List<SongEntity>)

    @Query("DELETE FROM songs WHERE id = :songId")
    suspend fun deleteSongById(songId: Long)

    @Query("DELETE FROM songs WHERE id IN (:songIds)")
    suspend fun deleteSongsByIds(songIds: List<Long>)

    @Query("DELETE FROM songs")
    suspend fun clearAllSongs()

    @Transaction
    suspend fun replaceAllSongs(songs: List<SongEntity>) {
        clearAllSongs()
        if (songs.isNotEmpty()) {
            songs.chunked(BATCH_SIZE).forEach { batch ->
                insertSongs(batch)
            }
        }
    }

    @Transaction
    suspend fun applyIncrementalSync(
        toUpsert: List<SongEntity>,
        toDeleteIds: List<Long>
    ) {
        if (toDeleteIds.isNotEmpty()) {
            toDeleteIds.chunked(BATCH_SIZE).forEach { batch ->
                deleteSongsByIds(batch)
            }
        }
        if (toUpsert.isNotEmpty()) {
            toUpsert.chunked(BATCH_SIZE).forEach { batch ->
                insertSongs(batch)
            }
        }
    }

    @Query("SELECT songId FROM liked_songs ORDER BY likedAt DESC")
    fun observeLikedSongIds(): Flow<List<Long>>

    @Query("SELECT EXISTS(SELECT 1 FROM liked_songs WHERE songId = :songId)")
    suspend fun isSongLiked(songId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun likeSong(entity: LikedSongEntity)

    @Query("DELETE FROM liked_songs WHERE songId = :songId")
    suspend fun unlikeSong(songId: Long)

    companion object {
        private const val BATCH_SIZE = 500
    }
}
