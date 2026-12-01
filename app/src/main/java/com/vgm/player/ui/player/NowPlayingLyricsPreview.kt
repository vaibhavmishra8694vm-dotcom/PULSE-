package com.vgm.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.vgm.player.ui.components.vgmPressClickable
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTheme
import kotlinx.coroutines.flow.StateFlow

@Composable
internal fun LyricsPreviewCard(
    lyrics: SongLyrics,
    fallbackPositionMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playbackPositionMsFlow: StateFlow<Long>? = null
) {
    val colors = VgmTheme.colors

    Box(
        modifier = modifier
            .clip(VgmShapes.Large)
            .background(colors.surface)
            .vgmPressClickable(pressedScale = 0.98f, onClick = onClick)
            .testTag("now_playing_lyrics_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = VgmSpacing.Lg, vertical = VgmSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(VgmSpacing.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.lyrics_preview_title),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary
                )

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = stringResource(R.string.lyrics_expand_desc),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            when (lyrics) {
                SongLyrics.Loading -> {
                    Text(
                        text = "…",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textSecondary
                    )
                }

                SongLyrics.None -> {
                    Text(
                        text = stringResource(R.string.lyrics_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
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
                        color = colors.textPrimary,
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
    val colors = VgmTheme.colors
    val livePositionMs = playbackPositionMsFlow?.collectAsStateWithLifecycle()?.value ?: fallbackPositionMs
    val activeIndex = LrcParser.findActiveLineIndex(lyrics.lines, livePositionMs)
    val primaryIndex = if (activeIndex >= 0) activeIndex else 0
    val primaryLine = lyrics.lines.getOrNull(primaryIndex)?.text.orEmpty()
    val nextLine = lyrics.lines.getOrNull(primaryIndex + 1)?.text

    Text(
        text = primaryLine,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.SemiBold,
            lineHeight = 22.sp
        ),
        color = colors.textPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag("now_playing_lyrics_active_line")
    )

    if (!nextLine.isNullOrBlank()) {
        Text(
            text = nextLine,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
