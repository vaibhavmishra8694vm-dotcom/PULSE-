package com.vgm.player.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgm.player.R
import com.vgm.player.data.lyrics.LrcParser
import com.vgm.player.domain.model.SongLyrics
import com.vgm.player.ui.components.GlassSurface
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun LyricsPreviewCard(
    lyrics: SongLyrics,
    fallbackPositionMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playbackPositionMsFlow: StateFlow<Long>? = null
) {
    val cardShape = RoundedCornerShape(20.dp)

    GlassSurface(
        modifier = modifier
            .clip(cardShape)
            .clickable(onClick = onClick)
            .testTag("now_playing_lyrics_preview_card"),
        shape = cardShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        containerAlpha = 0.96f,
        borderWidth = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.lyrics_preview_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInFull,
                            contentDescription = stringResource(R.string.lyrics_expand_desc),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            when (lyrics) {
                SongLyrics.Loading -> {
                    Text(
                        text = "…",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                SongLyrics.None -> {
                    Text(
                        text = stringResource(R.string.lyrics_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("now_playing_lyrics_unavailable")
                    )
                }

                is SongLyrics.Plain -> {
                    Text(
                        text = lyrics.text,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("now_playing_lyrics_plain_preview")
                    )
                }

                is SongLyrics.Synced -> {
                    SyncedLyricsPreviewText(
                        lyrics = lyrics,
                        fallbackPositionMs = fallbackPositionMs,
                        playbackPositionMsFlow = playbackPositionMsFlow
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsPreviewText(
    lyrics: SongLyrics.Synced,
    fallbackPositionMs: Long,
    playbackPositionMsFlow: StateFlow<Long>?
) {
    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val activeIndex = LrcParser.findActiveLineIndex(lyrics.lines, livePositionMs)
    val primaryIndex = if (activeIndex >= 0) activeIndex else 0
    val primaryLine = lyrics.lines.getOrNull(primaryIndex)?.text.orEmpty()
    val nextLine = lyrics.lines.getOrNull(primaryIndex + 1)?.text

    Text(
        text = primaryLine,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            lineHeight = 22.sp
        ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("now_playing_lyrics_active_line")
    )

    if (!nextLine.isNullOrBlank()) {
        Text(
            text = nextLine,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
