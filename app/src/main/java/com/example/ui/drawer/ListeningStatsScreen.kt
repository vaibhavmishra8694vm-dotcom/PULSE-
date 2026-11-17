package com.example.ui.drawer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.domain.model.ListeningStats
import com.example.domain.model.MostPlayedSongStat
import com.example.domain.model.TopArtistStat
import com.example.ui.components.AmbientGlassBackground
import com.example.ui.components.GlassIconButton
import com.example.ui.components.GlassSurface
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated
import com.example.ui.theme.VgmTealAccent
import com.example.ui.theme.VgmVioletSecondary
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("listening_stats_screen")
    ) {
        AmbientGlassBackground(
            dynamicGlowColor = VgmTealAccent,
            secondaryGlowColor = VgmVioletSecondary
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            // Glass Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassIconButton(
                    onClick = onBack,
                    size = 42.dp,
                    modifier = Modifier.testTag("stats_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.stats_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Local offline playback insights",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isPrivateSession) {
                    item {
                        GlassSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            containerColor = VgmVioletSecondary.copy(alpha = 0.18f),
                            containerAlpha = 0.85f,
                            accentBorderColor = VgmVioletSecondary
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = VgmVioletSecondary
                                )
                                Text(
                                    text = stringResource(R.string.stats_private_session_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // KPI Summary Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatKpiCard(
                            icon = Icons.Rounded.LibraryMusic,
                            label = stringResource(R.string.stats_total_tracks),
                            value = stats.totalTracksInLibrary.toString(),
                            accent = VgmTealAccent,
                            modifier = Modifier.weight(1f)
                        )
                        StatKpiCard(
                            icon = Icons.Rounded.Headphones,
                            label = stringResource(R.string.stats_total_time),
                            value = formatListeningDuration(stats.totalListeningMs),
                            accent = VgmVioletSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        StatKpiCard(
                            icon = Icons.Rounded.GraphicEq,
                            label = stringResource(R.string.stats_total_plays),
                            value = stats.totalPlays.toString(),
                            accent = VgmTealAccent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (stats.mostPlayedSongs.isEmpty() && stats.topArtists.isEmpty()) {
                    item {
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            shape = RoundedCornerShape(26.dp),
                            containerColor = VgmGlassElevated,
                            containerAlpha = 0.62f
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Insights,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.stats_empty_title),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.stats_empty_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                if (stats.topArtists.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.stats_top_artists),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(stats.topArtists, key = { _, item -> "artist_${item.artist}" }) { idx, artistStat ->
                        TopArtistStatCard(rank = idx + 1, stat = artistStat)
                    }
                }

                if (stats.mostPlayedSongs.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.stats_most_played),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(stats.mostPlayedSongs, key = { _, item -> "song_${item.songId}" }) { idx, songStat ->
                        MostPlayedSongCard(
                            rank = idx + 1,
                            stat = songStat,
                            onClick = { onPlayMostPlayedSong(songStat) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun StatKpiCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        containerColor = VgmGlassElevated,
        containerAlpha = 0.64f,
        tintColor = accent,
        accentBorderColor = accent.copy(alpha = 0.42f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TopArtistStatCard(
    rank: Int,
    stat: TopArtistStat
) {
    val context = LocalContext.current
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        containerColor = VgmGlassBase,
        containerAlpha = 0.60f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (rank == 1) VgmTealAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(30.dp)
            )

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(VgmGlassElevated),
                contentAlignment = Alignment.Center
            ) {
                if (!stat.sampleArtUri.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context).data(stat.sampleArtUri).crossfade(true).build(),
                        contentDescription = stat.artist,
                        contentScale = ContentScale.Crop,
                        error = {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = VgmVioletSecondary)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = VgmVioletSecondary)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stat.artist,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${stat.playCount} plays • ${formatListeningDuration(stat.totalListenedMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun MostPlayedSongCard(
    rank: Int,
    stat: MostPlayedSongStat,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        containerColor = VgmGlassBase,
        containerAlpha = 0.60f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (rank == 1) VgmTealAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(30.dp)
            )

            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(VgmGlassElevated),
                contentAlignment = Alignment.Center
            ) {
                if (!stat.albumArtUri.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context).data(stat.albumArtUri).crossfade(true).build(),
                        contentDescription = stat.title,
                        contentScale = ContentScale.Crop,
                        error = {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VgmTealAccent)
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = VgmTealAccent)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stat.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${stat.artist} • ${stat.playCount} plays",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = stringResource(R.string.mini_player_play_desc),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

private fun formatListeningDuration(ms: Long): String {
    if (ms <= 0L) return "0m"
    val totalMinutes = (ms / 60_000L).toInt()
    if (totalMinutes < 1) {
        val secs = (ms / 1000L).toInt().coerceAtLeast(1)
        return "${secs}s"
    }
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60
    return if (hours > 0) {
        String.format(Locale.US, "%dh %dm", hours, mins)
    } else {
        String.format(Locale.US, "%dm", mins)
    }
}
