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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.pulse.player.R
import com.pulse.player.domain.model.ListeningStats
import com.pulse.player.domain.model.MostPlayedSongStat
import com.pulse.player.domain.model.TopArtistStat
import com.pulse.player.ui.components.AmbientGlassBackground
import com.pulse.player.ui.components.PulseQuietEmptyState
import com.pulse.player.ui.components.PulseSectionHeader
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme
import java.util.Locale

@Composable
fun ListeningStatsScreen(
    stats: ListeningStats,
    isPrivateSession: Boolean,
    onBack: () -> Unit,
    onPlayMostPlayedSong: (MostPlayedSongStat) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = PulseTheme.colors

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("listening_stats_screen")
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
                        .testTag("stats_back_button")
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
                        text = stringResource(R.string.stats_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.stats_subtitle_offline),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = PulseSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
            ) {
                if (isPrivateSession) {
                    item(key = "private_session_notice", contentType = "notice_banner") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Xs)
                                .clip(PulseShapes.Medium)
                                .background(colors.surface)
                                .padding(PulseSpacing.Md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                            Text(
                                text = stringResource(R.string.stats_private_session_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                item(key = "stats_kpi_row", contentType = "kpi_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm),
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                    ) {
                        StatKpiTile(
                            icon = Icons.Rounded.LibraryMusic,
                            label = stringResource(R.string.stats_total_tracks),
                            value = stats.totalTracksInLibrary.toString(),
                            accent = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        StatKpiTile(
                            icon = Icons.Rounded.Headphones,
                            label = stringResource(R.string.stats_total_time),
                            value = formatListeningDuration(stats.totalListeningMs),
                            accent = colors.accent,
                            modifier = Modifier.weight(1f)
                        )
                        StatKpiTile(
                            icon = Icons.Rounded.GraphicEq,
                            label = stringResource(R.string.stats_total_plays),
                            value = stats.totalPlays.toString(),
                            accent = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (stats.mostPlayedSongs.isEmpty() && stats.topArtists.isEmpty()) {
                    item(key = "stats_empty", contentType = "empty_state") {
                        PulseQuietEmptyState(
                            icon = Icons.Rounded.Insights,
                            message = stringResource(R.string.stats_empty_title),
                            supportingText = stringResource(R.string.stats_empty_body),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = PulseSpacing.Xl)
                        )
                    }
                }

                if (stats.topArtists.isNotEmpty()) {
                    item(key = "stats_top_artists_header", contentType = "section_header") {
                        PulseSectionHeader(
                            title = stringResource(R.string.stats_top_artists),
                            modifier = Modifier.padding(top = PulseSpacing.Sm)
                        )
                    }
                    itemsIndexed(
                        items = stats.topArtists,
                        key = { _, item -> "artist_${item.artist}" },
                        contentType = { _, _ -> "top_artist_row" }
                    ) { idx, artistStat ->
                        TopArtistStatRow(rank = idx + 1, stat = artistStat)
                    }
                }

                if (stats.mostPlayedSongs.isNotEmpty()) {
                    item(key = "stats_most_played_header", contentType = "section_header") {
                        PulseSectionHeader(
                            title = stringResource(R.string.stats_most_played),
                            modifier = Modifier.padding(top = PulseSpacing.Lg)
                        )
                    }
                    itemsIndexed(
                        items = stats.mostPlayedSongs,
                        key = { _, item -> "song_${item.songId}" },
                        contentType = { _, _ -> "most_played_song_row" }
                    ) { idx, songStat ->
                        MostPlayedSongRow(
                            rank = idx + 1,
                            stat = songStat,
                            onClick = { onPlayMostPlayedSong(songStat) }
                        )
                    }
                }

                item(key = "stats_bottom_spacer", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(PulseSpacing.Xl))
                }
            }
        }
    }
}

@Composable
private fun StatKpiTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    Column(
        modifier = modifier
            .clip(PulseShapes.Medium)
            .background(colors.surface)
            .padding(horizontal = PulseSpacing.Md, vertical = 14.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(PulseIconSize.Compact)
        )
        Spacer(modifier = Modifier.height(PulseSpacing.Sm))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TopArtistStatRow(
    rank: Int,
    stat: TopArtistStat
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "#$rank",
            style = PulseTextStyles.TabularBadge.copy(fontWeight = FontWeight.SemiBold),
            color = if (rank == 1) colors.accent else colors.textTertiary,
            modifier = Modifier.width(30.dp)
        )

        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(colors.surface),
            contentAlignment = Alignment.Center
        ) {
            if (!stat.sampleArtUri.isNullOrBlank()) {
                val request = remember(stat.sampleArtUri) {
                    ImageRequest.Builder(context)
                        .data(stat.sampleArtUri)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .crossfade(false)
                        .size(144)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = stat.artist,
                    contentScale = ContentScale.Crop,
                    error = {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.textTertiary)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Rounded.Person, contentDescription = null, tint = colors.textTertiary)
            }
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stat.artist,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val playsLabel = pluralStringResource(R.plurals.stats_play_count, stat.playCount, stat.playCount)
            Text(
                text = "$playsLabel • ${formatListeningDuration(stat.totalListenedMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MostPlayedSongRow(
    rank: Int,
    stat: MostPlayedSongStat,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "#$rank",
            style = PulseTextStyles.TabularBadge.copy(fontWeight = FontWeight.SemiBold),
            color = if (rank == 1) colors.accent else colors.textTertiary,
            modifier = Modifier.width(30.dp)
        )

        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(PulseShapes.Small)
                .background(colors.surface),
            contentAlignment = Alignment.Center
        ) {
            if (!stat.albumArtUri.isNullOrBlank()) {
                val request = remember(stat.albumArtUri) {
                    ImageRequest.Builder(context)
                        .data(stat.albumArtUri)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .crossfade(false)
                        .size(144)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = stat.title,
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
                text = stat.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val playsLabel = pluralStringResource(R.plurals.stats_play_count, stat.playCount, stat.playCount)
            Text(
                text = "${stat.artist} • $playsLabel",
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
private fun formatListeningDuration(ms: Long): String {
    if (ms <= 0L) return stringResource(R.string.duration_short_zero)
    val totalMinutes = (ms / 60_000L).toInt()
    if (totalMinutes < 1) {
        val secs = (ms / 1000L).toInt().coerceAtLeast(1)
        return stringResource(R.string.duration_short_sec, secs)
    }
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hours > 0) {
        stringResource(R.string.duration_short_hr_min, hours, mins)
    } else {
        stringResource(R.string.duration_short_min, mins)
    }
}
