package com.pulse.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.domain.model.Song

private val ALPHABET_INDEX_ASC: List<Char> = listOf('#') + ('A'..'Z').toList()
private val ALPHABET_INDEX_DESC: List<Char> = ('Z' downTo 'A').toList() + listOf('#')

fun buildAlphabetIndexMap(songs: List<Song>): Map<Char, Int> {
    val map = LinkedHashMap<Char, Int>(28)
    songs.forEachIndexed { index, song ->
        val firstChar = song.title.trim().firstOrNull()?.uppercaseChar()
        val key = if (firstChar != null && firstChar in 'A'..'Z') firstChar else '#'
        if (!map.containsKey(key)) {
            map[key] = index
        }
    }
    return map
}

@Composable
fun AlphabetFastScroller(
    songs: List<Song>,
    descending: Boolean,
    activeLetter: Char?,
    onJumpToIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    precomputedIndexMap: Map<Char, Int>? = null
) {
    val letters = remember(descending) {
        if (descending) ALPHABET_INDEX_DESC else ALPHABET_INDEX_ASC
    }
    val letterIndexMap = remember(songs, precomputedIndexMap) {
        if (precomputedIndexMap != null && precomputedIndexMap.isNotEmpty()) {
            precomputedIndexMap
        } else {
            buildAlphabetIndexMap(songs)
        }
    }

    var railHeightPx by remember { mutableIntStateOf(1) }
    var draggingLetter by remember { mutableStateOf<Char?>(null) }

    fun resolveClosestIndex(letter: Char): Int? {
        letterIndexMap[letter]?.let { return it }
        val startIdx = letters.indexOf(letter)
        if (startIdx < 0) return null
        for (offset in 1 until letters.size) {
            val forward = letters.getOrNull(startIdx + offset)?.let { letterIndexMap[it] }
            if (forward != null) return forward
            val backward = letters.getOrNull(startIdx - offset)?.let { letterIndexMap[it] }
            if (backward != null) return backward
        }
        return null
    }

    val latestOnJumpToIndex by rememberUpdatedState(onJumpToIndex)

    fun handleTouchY(yPx: Float) {
        val clamped = yPx.coerceIn(0f, (railHeightPx - 1).coerceAtLeast(1).toFloat())
        val letterPos = ((clamped / railHeightPx.coerceAtLeast(1)) * letters.size)
            .toInt()
            .coerceIn(0, letters.lastIndex)
        val letter = letters[letterPos]
        if (draggingLetter != letter) {
            draggingLetter = letter
            resolveClosestIndex(letter)?.let(latestOnJumpToIndex)
        }
    }

    Row(
        modifier = modifier.fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(
            visible = draggingLetter != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.padding(end = 10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier.size(48.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = draggingLetter?.toString().orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .width(24.dp)
                .fillMaxHeight()
                .padding(vertical = 8.dp)
                .onSizeChanged { size ->
                    railHeightPx = size.height.coerceAtLeast(1)
                }
                .pointerInput(letters, letterIndexMap) {
                    detectTapGestures { offset ->
                        handleTouchY(offset.y)
                        draggingLetter = null
                    }
                }
                .pointerInput(letters, letterIndexMap) {
                    detectVerticalDragGestures(
                        onDragStart = { offset -> handleTouchY(offset.y) },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            handleTouchY(change.position.y)
                        },
                        onDragEnd = { draggingLetter = null },
                        onDragCancel = { draggingLetter = null }
                    )
                }
                .testTag("alphabet_fast_scroller"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            letters.forEach { letter ->
                val hasSongs = letterIndexMap.containsKey(letter)
                val isSelected = draggingLetter == letter || (draggingLetter == null && activeLetter == letter)
                Text(
                    text = letter.toString(),
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        hasSongs -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    }
                )
            }
        }
    }
}
