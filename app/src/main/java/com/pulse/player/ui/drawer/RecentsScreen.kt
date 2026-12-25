package com.pulse.player.ui.drawer

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.pulse.player.R
import com.pulse.player.domain.model.RecentPlayRecord
import com.pulse.player.ui.components.AmbientGlassBackground
import com.pulse.player.ui.components.PulseQuietEmptyState
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecentsScreen(
    recentPlays: List<RecentPlayRecord>,
    onBack: () -> Unit,
    onPlayRecent: (RecentPlayRecord) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = PulseTheme.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("recents_screen")
    ) {
        AmbientGlassBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("recents_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(PulseSpacing.Xs))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.recents_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.recents_count,
                            recentPlays.size,
                            recentPlays.size
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }

                if (recentPlays.isNotEmpty()) {
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("recents_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = colors.destructive,
                            modifier = Modifier.size(PulseIconSize.Compact)
                        )
                        Spacer(modifier = Modifier.width(PulseSpacing.Xs))
                        Text(
                            text = stringResource(R.string.recents_clear_button),
                            color = colors.destructive
                        )
                    }
                }
            }

            if (recentPlays.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    PulseQuietEmptyState(
                        icon = Icons.Rounded.History,
                        message = stringResource(R.string.recents_empty_title),
                        supportingText = stringResource(R.string.recents_empty_body)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = PulseSpacing.Sm,
                        vertical = PulseSpacing.Sm
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(
                        items = recentPlays,
                        key = { it.historyId },
                        contentType = { "recent_play_row" }
                    ) { record ->
                        RecentPlayRow(
                            record = record,
                            onClick = { onPlayRecent(record) }
                        )
                    }
                    item(key = "recents_bottom_spacer", contentType = "spacer") {
                        Spacer(modifier = Modifier.height(PulseSpacing.Xl))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentPlayRow(
    record: RecentPlayRecord,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PulseShapes.Medium)
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.Md, vertical = 10.dp)
            .testTag("recent_item_${record.historyId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(PulseShapes.Small)
                .background(colors.surface),
            contentAlignment = Alignment.Center
        ) {
            if (!record.albumArtUri.isNullOrBlank()) {
                val request = remember(record.albumArtUri) {
                    ImageRequest.Builder(context)
                        .data(record.albumArtUri)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .crossfade(false)
                        .size(144)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = record.title,
                    contentScale = ContentScale.Crop,
                    error = {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.textTertiary)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.textTertiary)
            }
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = record.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${record.artist} • ${formatPlayedTimestamp(record.playedAtMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = stringResource(R.string.mini_player_play_desc),
            tint = colors.textSecondary,
            modifier = Modifier.size(PulseIconSize.Small)
        )
    }
}

@Composable
private fun formatPlayedTimestamp(timestampMs: Long): String {
    val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val mins = diff / 60_000L
    val hours = mins / 60L
    val locale = Locale.getDefault()
    val dateFormat = remember(locale) { SimpleDateFormat("MMM d, HH:mm", locale) }
    return when {
        mins < 1 -> stringResource(R.string.recents_just_now)
        mins < 60 -> stringResource(R.string.recents_minutes_ago, mins.toInt())
        hours < 24 -> stringResource(R.string.recents_hours_ago, hours.toInt())
        else -> dateFormat.format(Date(timestampMs))
    }
}
