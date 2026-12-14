package com.pulse.player.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder
import java.util.Arrays

/**
 * Deterministic [ShuffleOrder] allowing exact user drag-and-drop, Play Next,
 * and Add to Queue ordering while Media3 shuffle mode is active.
 */
@OptIn(UnstableApi::class)
class ExplicitShuffleOrder(
    shuffledIndices: IntArray
) : ShuffleOrder {

    private val shuffled: IntArray = shuffledIndices.copyOf()
    private val indexInShuffled: IntArray = IntArray(shuffledIndices.size).apply {
        Arrays.fill(this, C.INDEX_UNSET)
        for (pos in shuffled.indices) {
            val itemIndex = shuffled[pos]
            if (itemIndex in indices) {
                this[itemIndex] = pos
            }
        }
    }

    override fun getLength(): Int = shuffled.size

    override fun getNextIndex(index: Int): Int {
        if (index !in indexInShuffled.indices) return C.INDEX_UNSET
        val pos = indexInShuffled[index]
        if (pos == C.INDEX_UNSET) return C.INDEX_UNSET
        val nextPos = pos + 1
        return if (nextPos < shuffled.size) shuffled[nextPos] else C.INDEX_UNSET
    }

    override fun getPreviousIndex(index: Int): Int {
        if (index !in indexInShuffled.indices) return C.INDEX_UNSET
        val pos = indexInShuffled[index]
        if (pos == C.INDEX_UNSET) return C.INDEX_UNSET
        val prevPos = pos - 1
        return if (prevPos >= 0) shuffled[prevPos] else C.INDEX_UNSET
    }

    override fun getLastIndex(): Int {
        return if (shuffled.isNotEmpty()) shuffled[shuffled.lastIndex] else C.INDEX_UNSET
    }

    override fun getFirstIndex(): Int {
        return if (shuffled.isNotEmpty()) shuffled[0] else C.INDEX_UNSET
    }

    override fun cloneAndInsert(insertionIndex: Int, insertionCount: Int): ShuffleOrder {
        val result = IntArray(shuffled.size + insertionCount)
        var outPos = 0
        for (value in shuffled) {
            result[outPos++] = if (value >= insertionIndex) value + insertionCount else value
        }
        for (i in 0 until insertionCount) {
            result[outPos++] = insertionIndex + i
        }
        return ExplicitShuffleOrder(result)
    }

    override fun cloneAndRemove(indexFrom: Int, indexToExclusive: Int): ShuffleOrder {
        val numberOfElementsToRemove = indexToExclusive - indexFrom
        val newLength = (shuffled.size - numberOfElementsToRemove).coerceAtLeast(0)
        val result = IntArray(newLength)
        var foundRemoved = 0
        for (i in shuffled.indices) {
            val value = shuffled[i]
            if (value in indexFrom until indexToExclusive) {
                foundRemoved++
            } else {
                result[i - foundRemoved] =
                    if (value >= indexFrom) value - numberOfElementsToRemove else value
            }
        }
        return ExplicitShuffleOrder(result)
    }

    override fun cloneAndClear(): ShuffleOrder {
        return ExplicitShuffleOrder(IntArray(0))
    }

    companion object {
        const val ACTION_SET_SHUFFLE_ORDER = "com.pulse.player.player.SET_SHUFFLE_ORDER"
        const val EXTRA_SHUFFLE_ORDER = "extra_shuffle_order"

        fun createShuffledKeepingCurrentFirst(
            count: Int,
            currentIndex: Int
        ): IntArray {
            if (count <= 0) return IntArray(0)
            val safeCurrent = currentIndex.coerceIn(0, count - 1)
            val remaining = (0 until count).filter { it != safeCurrent }.shuffled()
            return (listOf(safeCurrent) + remaining).toIntArray()
        }
    }
}
