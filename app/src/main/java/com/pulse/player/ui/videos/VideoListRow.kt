package com.pulse.player.ui.videos

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HistoryToggleOff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.video.videoFrameMillis
import com.pulse.player.R
import com.pulse.player.domain.model.Video
import com.pulse.player.ui.components.PulseShimmerBox
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoListRow(
    video: Video,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    onInfo: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    secondaryMetaText: String? = null,
    useTrashDeleteLabel: Boolean = false,
    onRemoveFromHistory: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = PulseTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    val thumbnailRequest = remember(video.id, video.contentUri, video.durationMs) {
        val frameMs = if (video.durationMs > 2_000L) 1_000L else (video.durationMs / 2L).coerceAtLeast(0L)
        ImageRequest.Builder(context)
            .data(video.contentUri)
            .videoFrameMillis(frameMs)
            .size(320, 180)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .build()
    }

    val rowBackground = if (isSelectionMode && isSelected) {
        colors.accent.copy(alpha = 0.12f)
    } else {
        Color.Transparent
    }
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(rowBackground)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.textPrimary.copy(alpha = 0.08f)),
                onClick = onClick,
                onLongClick = onLongClick
            )
            .defaultMinSize(minHeight = 76.dp)
            .padding(start = PulseSpacing.ScreenHorizontal, end = PulseSpacing.Xs, top = PulseSpacing.Sm, bottom = PulseSpacing.Sm)
            .testTag("video_row_${video.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) colors.accent else colors.textSecondary,
                modifier = Modifier
                    .padding(end = PulseSpacing.Md)
                    .size(22.dp)
            )
        }

        Column(
            modifier = Modifier.width(116.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(65.dp)
                    .clip(PulseShapes.Small)
                    .background(colors.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(PulseIconSize.Standard)
                )

                AsyncImage(
                    model = thumbnailRequest,
                    contentDescription = stringResource(R.string.videos_thumbnail_desc, video.title),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                val badgeText = remember(video.durationMs, video.displayName, video.filePath) {
                    if (video.durationMs > 0L) {
                        video.formattedDuration
                    } else {
                        val ext = (video.displayName.ifBlank { video.filePath.orEmpty() })
                            .substringAfterLast('.', "")
                            .uppercase()
                            .take(5)
                        ext.ifBlank { video.formattedDuration }
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(PulseSpacing.Xs)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colors.badgeOverlay)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = PulseTextStyles.TabularBadge,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }

            if (video.hasWatchProgress) {
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.watchProgressFraction)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .testTag("video_progress_${video.id}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(PulseSpacing.Md))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = video.title,
                    style = PulseTextStyles.SongTitle,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isFavorite) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = stringResource(R.string.video_tools_favorited),
                        tint = colors.accent,
                        modifier = Modifier
                            .size(14.dp)
                            .testTag("video_favorite_badge_${video.id}")
                    )
                }
            }
            Text(
                text = secondaryMetaText ?: video.subtitleMeta,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!isSelectionMode) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("video_options_${video.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.videos_options_desc, video.title),
                        tint = colors.textTertiary,
                        modifier = Modifier.size(PulseIconSize.Small)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = PulseShapes.Medium,
                    containerColor = colors.surfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.videos_menu_play), color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onPlay()
                        },
                        modifier = Modifier.testTag("video_menu_play_${video.id}")
                    )
                    if (onToggleFavorite != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (isFavorite) R.string.videos_menu_remove_favorite
                                        else R.string.videos_menu_add_favorite
                                    ),
                                    color = colors.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isFavorite) colors.accent else colors.textSecondary,
                                    modifier = Modifier.size(PulseIconSize.Small)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleFavorite()
                            },
                            modifier = Modifier.testTag("video_menu_favorite_${video.id}")
                        )
                    }
                    if (onRemoveFromHistory != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.videos_menu_remove_history), color = colors.textPrimary) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.HistoryToggleOff,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(PulseIconSize.Small)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromHistory()
                            },
                            modifier = Modifier.testTag("video_menu_remove_history_${video.id}")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.videos_menu_info), color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onInfo()
                        },
                        modifier = Modifier.testTag("video_menu_info_${video.id}")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_share), color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onShare()
                        },
                        modifier = Modifier.testTag("video_menu_share_${video.id}")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.videos_menu_rename), color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                        modifier = Modifier.testTag("video_menu_rename_${video.id}")
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(
                                    if (useTrashDeleteLabel) R.string.videos_menu_move_to_trash
                                    else R.string.menu_delete
                                ),
                                color = colors.destructive
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (useTrashDeleteLabel) Icons.Rounded.DeleteOutline else Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = colors.destructive,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("video_menu_delete_${video.id}")
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.width(PulseSpacing.Md))
        }
    }
}

@Composable
fun VideoListSkeleton(
    bottomOverlayPadding: Dp,
    rowCount: Int = 8,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("videos_loading_skeleton"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(top = PulseSpacing.Sm, bottom = bottomOverlayPadding + PulseSpacing.Lg),
            userScrollEnabled = false
        ) {
            items(
                count = rowCount,
                key = { "video_skeleton_$it" },
                contentType = { "video_skeleton" }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PulseShimmerBox(
                        modifier = Modifier
                            .width(116.dp)
                            .height(65.dp),
                        shape = PulseShapes.Small
                    )
                    Spacer(modifier = Modifier.width(PulseSpacing.Md))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                    ) {
                        PulseShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(14.dp),
                            shape = PulseShapes.Small
                        )
                        PulseShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(11.dp),
                            shape = PulseShapes.Small
                        )
                    }
                }
            }
        }
    }
}
