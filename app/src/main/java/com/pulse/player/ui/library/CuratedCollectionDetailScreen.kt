package com.pulse.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.R
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.components.SongListItemCard
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

/**
 * Drill-down track list screen for any curated Home mix / radio / discovery playlist.
 */
@Composable
internal fun CuratedCollectionDetailScreen(
    collection: HomeCuratedMix?,
    currentSongId: Long?,
    isPlaying: Boolean,
    bottomOverlayPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: (List<Song>, String) -> Unit,
    onShuffleAll: (List<Song>, String) -> Unit,
    onSongClick: (Song, List<Song>, String) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onSongInfo: (Song) -> Unit,
    onShare: (Song) -> Unit,
    onAddToPlaylist: (Song) -> Unit = {},
    onDeleteSong: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    var hadCollection by remember { mutableStateOf(collection != null) }
    LaunchedEffect(collection) {
        if (collection != null) {
            hadCollection = true
        } else if (hadCollection) {
            onBack()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("collection_detail_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("collection_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = colors.textPrimary,
                        modifier = Modifier.size(PulseIconSize.Standard)
                    )
                }
                Spacer(modifier = Modifier.width(PulseSpacing.Xs))
                Text(
                    text = collection?.title ?: stringResource(R.string.home_type_mix),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = PulseSpacing.Md)
                )
            }
        }

        if (collection == null || collection.songs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.home_collection_empty_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
            return
        }

        val totalDuration = remember(collection.songs) {
            Song.formatDuration(collection.songs.sumOf { it.durationMs })
        }
        val badgeText = when (collection.category) {
            HomeMixCategory.TRENDING -> stringResource(R.string.home_collection_badge_trending)
            HomeMixCategory.REGIONAL -> stringResource(R.string.home_collection_badge_regional)
            HomeMixCategory.MOOD_GENRE -> stringResource(R.string.home_collection_badge_online)
            HomeMixCategory.LOCAL_MIX -> stringResource(R.string.home_collection_badge_device)
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .testTag("collection_detail_list"),
                contentPadding = PaddingValues(bottom = bottomOverlayPadding + PulseSpacing.Xl),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "collection_hero", contentType = "collection_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        colors.surfaceElevated.copy(alpha = 0.65f),
                                        Color.Transparent
                                    )
                                )
                            )
                            .padding(
                                horizontal = PulseSpacing.ScreenHorizontal,
                                vertical = PulseSpacing.Md
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HomeCollectionArtwork(
                            artworkUris = collection.artworkUris,
                            kind = HomeCollectionKind.CURATED_MIX,
                            contentDescription = stringResource(R.string.album_art_desc, collection.title),
                            size = 200.dp,
                            shape = PulseShapes.Large,
                            pixelSize = 512
                        )

                        Spacer(modifier = Modifier.height(PulseSpacing.Md))

                        Box(
                            modifier = Modifier
                                .clip(PulseShapes.Pill)
                                .background(colors.surfaceElevated)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = colors.accent
                            )
                        }

                        Spacer(modifier = Modifier.height(PulseSpacing.Sm))

                        Text(
                            text = collection.title,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (collection.subtitle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = collection.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        val countLabel = pluralStringResource(
                            R.plurals.song_count,
                            collection.songs.size,
                            collection.songs.size
                        )
                        Text(
                            text = "$countLabel · $totalDuration",
                            style = PulseTextStyles.TabularDuration,
                            color = colors.textTertiary
                        )

                        Spacer(modifier = Modifier.height(PulseSpacing.Md))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { onPlayAll(collection.songs, collection.title) },
                                shape = PulseShapes.Pill,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                                modifier = Modifier.testTag("collection_play_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.home_collection_play_button),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }

                            OutlinedButton(
                                onClick = { onShuffleAll(collection.songs, collection.title) },
                                shape = PulseShapes.Pill,
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                                modifier = Modifier.testTag("collection_shuffle_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.home_collection_shuffle_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }

                items(
                    items = collection.songs,
                    key = { it.id },
                    contentType = { "collection_song_row" }
                ) { song ->
                    val isCurrent = currentSongId == song.id
                    SongListItemCard(
                        song = song,
                        isCurrentSong = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        onClick = { onSongClick(song, collection.songs, collection.title) },
                        onPlayNext = { onPlayNext(song) },
                        onAddToQueue = { onAddToQueue(song) },
                        onSongInfo = { onSongInfo(song) },
                        onShare = { onShare(song) },
                        onAddToPlaylist = if (song.isOnlineTrack) null else ({ onAddToPlaylist(song) }),
                        onDelete = if (song.isOnlineTrack) null else ({ onDeleteSong(song) })
                    )
                }
            }
        }
    }
}
