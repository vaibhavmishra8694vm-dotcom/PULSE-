package com.pulse.player.player

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.pulse.player.data.local.PlaybackSnapshotEntity
import com.pulse.player.data.local.QueueDao
import com.pulse.player.data.local.toQueueEntity
import com.pulse.player.data.local.QueueItemEntity
import com.pulse.player.domain.model.PlayerState
import com.pulse.player.domain.model.QueueItem
import com.pulse.player.domain.model.RemovedQueueItem
import com.pulse.player.domain.model.RepeatMode
import com.pulse.player.domain.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal data class RestoredQueuePlan(
    val songs: List<Song>,
    val startIndex: Int,
    val startPositionMs: Long,
    val playbackSource: String,
    val shuffleEnabled: Boolean,
    val repeatMode: RepeatMode,
    val playWhenReady: Boolean = false
)

internal object QueueRestorePlanner {
    fun buildPlan(
        savedItems: List<QueueItemEntity>,
        snapshot: PlaybackSnapshotEntity?,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode
    ): RestoredQueuePlan? {
        if (savedItems.isEmpty()) return null
        val sortedSongs = savedItems.sortedBy { it.position }.map { it.toDomain() }
        val rawIndex = (snapshot?.currentIndex ?: 0).coerceIn(0, sortedSongs.lastIndex)
        val targetSongId = sortedSongs.getOrNull(rawIndex)?.id
        val songs = AudioPlaybackUrlGuard.filterPlayableQueue(sortedSongs)
        if (songs.isEmpty()) return null
        val startIndex = targetSongId?.let { id ->
            songs.indexOfFirst { it.id == id }.takeIf { it >= 0 }
        } ?: rawIndex.coerceIn(0, songs.lastIndex)
        val preservedTarget = targetSongId != null && songs.getOrNull(startIndex)?.id == targetSongId
        val startPositionMs = if (preservedTarget) {
            (snapshot?.positionMs ?: 0L).coerceAtLeast(0L)
        } else {
            0L
        }
        val restoredSource = snapshot?.playbackSource
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: PlayerState.DEFAULT_PLAYBACK_SOURCE
        return RestoredQueuePlan(
            songs = songs,
            startIndex = startIndex,
            startPositionMs = startPositionMs,
            playbackSource = restoredSource,
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
            playWhenReady = false
        )
    }
}

internal data class QueueEntry(
    val queueId: Long,
    val song: Song
)

internal class PlaybackQueueManager(
    private val scope: CoroutineScope,
    private val queueDao: QueueDao
) {
    private val activeEntries: MutableList<QueueEntry> = mutableListOf()
    private var nextQueueId = 1L

    val entries: List<QueueEntry>
        get() = activeEntries

    val isEmpty: Boolean
        get() = activeEntries.isEmpty()

    val size: Int
        get() = activeEntries.size

    fun replaceAll(songs: List<Song>) {
        activeEntries.clear()
        songs.forEach { song ->
            activeEntries.add(QueueEntry(nextQueueId++, song))
        }
    }

    fun clearEntries() {
        activeEntries.clear()
    }

    fun clearPersistedState() {
        scope.launch(Dispatchers.IO) {
            queueDao.clearAllQueueState()
        }
    }

    fun indexOfQueueId(queueId: Long): Int = activeEntries.indexOfFirst { it.queueId == queueId }

    fun buildOrderedMediaIndices(controller: MediaController): List<Int> {
        val count = controller.mediaItemCount
        if (count == 0) return emptyList()
        val timeline = controller.currentTimeline
        if (timeline.isEmpty || timeline.windowCount != count) {
            return (0 until count).toList()
        }
        val shuffle = controller.shuffleModeEnabled
        val ordered = ArrayList<Int>(count)
        val visited = HashSet<Int>(count)
        var idx = timeline.getFirstWindowIndex(shuffle)
        while (idx != C.INDEX_UNSET && idx in 0 until count && visited.add(idx)) {
            ordered.add(idx)
            idx = timeline.getNextWindowIndex(idx, Player.REPEAT_MODE_OFF, shuffle)
        }
        for (i in 0 until count) {
            if (visited.add(i)) {
                ordered.add(i)
            }
        }
        return ordered
    }

    fun buildOrderedQueueItems(orderedRawIndices: List<Int>): List<QueueItem> {
        return orderedRawIndices.mapNotNull { rawIdx ->
            activeEntries.getOrNull(rawIdx)?.let { entry ->
                QueueItem(
                    queueId = entry.queueId,
                    mediaIndex = rawIdx,
                    song = entry.song
                )
            }
        }
    }

    fun insertPlayNext(
        song: Song,
        insertRawIdx: Int,
        preOrder: List<Int>,
        currentDisplayPos: Int,
        shuffleEnabled: Boolean
    ): IntArray? {
        val clampedIdx = insertRawIdx.coerceIn(0, activeEntries.size)
        activeEntries.add(clampedIdx, QueueEntry(nextQueueId++, song))
        if (!shuffleEnabled) return null
        val updatedOrder = preOrder
            .map { if (it >= clampedIdx) it + 1 else it }
            .toMutableList()
        val targetDisplayPos = if (currentDisplayPos >= 0) currentDisplayPos + 1 else 0
        updatedOrder.add(targetDisplayPos.coerceIn(0, updatedOrder.size), clampedIdx)
        return updatedOrder.toIntArray()
    }

    fun appendToQueue(
        song: Song,
        preOrder: List<Int>,
        shuffleEnabled: Boolean
    ): IntArray? {
        val newRawIdx = activeEntries.size
        activeEntries.add(QueueEntry(nextQueueId++, song))
        if (!shuffleEnabled) return null
        return (preOrder + newRawIdx).toIntArray()
    }

    fun moveItem(
        fromOrderedIndex: Int,
        toOrderedIndex: Int,
        preOrder: List<Int>,
        shuffleEnabled: Boolean,
        onMoveMediaItem: (fromRaw: Int, toRaw: Int) -> Unit
    ): IntArray? {
        if (fromOrderedIndex !in preOrder.indices || toOrderedIndex !in preOrder.indices) {
            return null
        }
        return if (!shuffleEnabled) {
            val moved = activeEntries.removeAt(fromOrderedIndex)
            activeEntries.add(toOrderedIndex, moved)
            onMoveMediaItem(fromOrderedIndex, toOrderedIndex)
            null
        } else {
            val desiredQueueIds = preOrder.map { activeEntries[it].queueId }.toMutableList()
            val movedId = desiredQueueIds.removeAt(fromOrderedIndex)
            desiredQueueIds.add(toOrderedIndex, movedId)

            val fromRaw = preOrder[fromOrderedIndex]
            val toRaw = preOrder[toOrderedIndex]
            val movedEntry = activeEntries.removeAt(fromRaw)
            activeEntries.add(toRaw, movedEntry)
            onMoveMediaItem(fromRaw, toRaw)

            val newRawOrder = desiredQueueIds.mapNotNull { targetId ->
                activeEntries.indexOfFirst { it.queueId == targetId }.takeIf { it >= 0 }
            }.toIntArray()
            newRawOrder.takeIf { it.size == activeEntries.size }
        }
    }

    data class RemovalPlan(
        val removedItem: RemovedQueueItem,
        val rawIndex: Int,
        val nextQueueIdToPlay: Long?,
        val updatedShuffleOrder: IntArray?
    )

    fun removeItem(
        queueId: Long,
        preOrder: List<Int>,
        currentRawIdx: Int,
        currentPositionMs: Long,
        shuffleEnabled: Boolean
    ): RemovalPlan? {
        val orderedIdx = preOrder.indexOfFirst { rawIdx ->
            rawIdx in activeEntries.indices && activeEntries[rawIdx].queueId == queueId
        }
        if (orderedIdx !in preOrder.indices) return null

        val rawIdx = preOrder[orderedIdx]
        val removedEntry = activeEntries[rawIdx]
        val wasCurrent = rawIdx == currentRawIdx
        val prevPositionMs = if (wasCurrent) currentPositionMs.coerceAtLeast(0L) else 0L

        val remainingOrderedQueueIds = preOrder
            .filterIndexed { index, _ -> index != orderedIdx }
            .map { activeEntries[it].queueId }

        val nextQueueIdToPlay = if (wasCurrent && activeEntries.size > 1) {
            val nextOrderedIdx = if (orderedIdx < preOrder.lastIndex) orderedIdx + 1 else 0
            activeEntries[preOrder[nextOrderedIdx]].queueId
        } else {
            null
        }

        activeEntries.removeAt(rawIdx)

        val newShuffleOrder = if (shuffleEnabled && activeEntries.isNotEmpty()) {
            val rawOrder = remainingOrderedQueueIds.mapNotNull { targetId ->
                activeEntries.indexOfFirst { it.queueId == targetId }.takeIf { it >= 0 }
            }.toIntArray()
            rawOrder.takeIf { it.size == activeEntries.size }
        } else {
            null
        }

        return RemovalPlan(
            removedItem = RemovedQueueItem(
                song = removedEntry.song,
                orderedIndex = orderedIdx,
                wasCurrent = wasCurrent,
                previousPositionMs = prevPositionMs
            ),
            rawIndex = rawIdx,
            nextQueueIdToPlay = nextQueueIdToPlay,
            updatedShuffleOrder = newShuffleOrder
        )
    }

    fun restoreItem(
        removed: RemovedQueueItem,
        preOrder: List<Int>,
        shuffleEnabled: Boolean,
        onInsertLinearMediaItem: (insertIdx: Int, song: Song) -> Unit,
        onAppendShuffledMediaItem: (song: Song) -> Unit
    ): IntArray? {
        val newEntry = QueueEntry(nextQueueId++, removed.song)
        return if (!shuffleEnabled) {
            val insertIdx = removed.orderedIndex.coerceIn(0, activeEntries.size)
            activeEntries.add(insertIdx, newEntry)
            onInsertLinearMediaItem(insertIdx, removed.song)
            null
        } else {
            val preOrderQueueIds = preOrder.map { activeEntries[it].queueId }.toMutableList()
            val insertDisplayIdx = removed.orderedIndex.coerceIn(0, preOrderQueueIds.size)
            activeEntries.add(newEntry)
            onAppendShuffledMediaItem(removed.song)
            preOrderQueueIds.add(insertDisplayIdx, newEntry.queueId)
            val newRawOrder = preOrderQueueIds.mapNotNull { targetId ->
                activeEntries.indexOfFirst { it.queueId == targetId }.takeIf { it >= 0 }
            }.toIntArray()
            newRawOrder.takeIf { it.size == activeEntries.size }
        }
    }

    fun resolveCurrentSong(controller: MediaController?): Song? {
        if (controller == null || controller.mediaItemCount == 0) return null
        val index = controller.currentMediaItemIndex
        val mediaId = controller.currentMediaItem?.mediaId?.toLongOrNull()

        if (index in activeEntries.indices) {
            val candidate = activeEntries[index].song
            if (mediaId == null || candidate.id == mediaId) {
                return candidate
            }
        }
        if (mediaId != null) {
            activeEntries.firstOrNull { it.song.id == mediaId }?.song?.let { return it }
        }
        return controller.currentMediaItem?.toSongFallback()
    }

    fun reconcileFromControllerIfNeeded(controller: MediaController) {
        if (activeEntries.size != controller.mediaItemCount) {
            val fallbackSongs = buildList(controller.mediaItemCount) {
                for (i in 0 until controller.mediaItemCount) {
                    controller.getMediaItemAt(i).toSongFallback()?.let { add(it) }
                }
            }
            replaceAll(fallbackSongs)
        }
    }

    fun persistFullQueueState(
        currentIndex: Int,
        positionMs: Long,
        playbackSource: String
    ) {
        val snapshotSongs = activeEntries.map { it.song }
        val safeIndex = if (snapshotSongs.isEmpty()) 0 else currentIndex.coerceIn(0, snapshotSongs.lastIndex)
        val safePos = positionMs.coerceAtLeast(0L)
        scope.launch(Dispatchers.IO) {
            if (snapshotSongs.isEmpty()) {
                queueDao.clearAllQueueState()
            } else {
                val entities = snapshotSongs.mapIndexed { idx, song -> song.toQueueEntity(idx) }
                queueDao.saveQueueState(
                    items = entities,
                    snapshot = PlaybackSnapshotEntity(
                        id = 0,
                        currentIndex = safeIndex,
                        positionMs = safePos,
                        playbackSource = playbackSource
                    )
                )
            }
        }
    }

    fun persistSnapshotOnly(
        currentIndex: Int,
        positionMs: Long,
        playbackSource: String
    ) {
        if (activeEntries.isEmpty()) return
        val safeIndex = currentIndex.coerceIn(0, activeEntries.lastIndex)
        val safePos = positionMs.coerceAtLeast(0L)
        scope.launch(Dispatchers.IO) {
            queueDao.upsertSnapshot(
                PlaybackSnapshotEntity(
                    id = 0,
                    currentIndex = safeIndex,
                    positionMs = safePos,
                    playbackSource = playbackSource
                )
            )
        }
    }
}
