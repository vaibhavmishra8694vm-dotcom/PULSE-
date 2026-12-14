package com.pulse.player.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Dao
interface QueueDao {
    @Query("SELECT * FROM saved_queue_items ORDER BY position ASC")
    suspend fun getSavedQueueItems(): List<QueueItemEntity>

    @Query("SELECT * FROM playback_snapshot WHERE id = 0 LIMIT 1")
    suspend fun getSnapshot(): PlaybackSnapshotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItems(items: List<QueueItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: PlaybackSnapshotEntity)

    @Query("DELETE FROM saved_queue_items")
    suspend fun clearQueueItems()

    @Query("DELETE FROM playback_snapshot")
    suspend fun clearSnapshot()

    @Transaction
    suspend fun saveQueueState(
        items: List<QueueItemEntity>,
        snapshot: PlaybackSnapshotEntity
    ) {
        clearQueueItems()
        if (items.isNotEmpty()) {
            insertQueueItems(items)
            upsertSnapshot(snapshot)
        } else {
            clearSnapshot()
        }
    }

    @Transaction
    suspend fun removeSongFromSavedQueue(songId: Long) {
        val existing = getSavedQueueItems()
        if (existing.none { it.songId == songId }) return
        val snapshot = getSnapshot()
        val removedBeforeCurrent = if (snapshot != null) {
            existing.count { it.songId == songId && it.position < snapshot.currentIndex }
        } else {
            0
        }
        val wasCurrentRemoved = snapshot != null &&
            existing.getOrNull(snapshot.currentIndex)?.songId == songId
        val remaining = existing
            .filterNot { it.songId == songId }
            .mapIndexed { index, item -> item.copy(position = index) }
        clearQueueItems()
        if (remaining.isEmpty()) {
            clearSnapshot()
        } else {
            insertQueueItems(remaining)
            if (snapshot != null) {
                val adjustedIndex = (snapshot.currentIndex - removedBeforeCurrent)
                    .coerceIn(0, remaining.lastIndex)
                val adjustedPos = if (wasCurrentRemoved) 0L else snapshot.positionMs
                upsertSnapshot(
                    snapshot.copy(
                        currentIndex = adjustedIndex,
                        positionMs = adjustedPos
                    )
                )
            }
        }
    }

    @Transaction
    suspend fun clearAllQueueState() {
        clearQueueItems()
        clearSnapshot()
    }
}
