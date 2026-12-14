package com.pulse.player.ui.player

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOn
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.player.R
import com.pulse.player.domain.model.RepeatMode
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@Composable
internal fun NowPlayingTopBar(
    playbackSource: String,
    repeatMode: RepeatMode,
    accentColor: Color,
    onClose: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onShowSongInfo: () -> Unit,
    onGoToAlbum: () -> Unit,
    onGoToArtist: () -> Unit,
    onAddToPlaylist: () -> Unit = {},
    onDelete: () -> Unit = {},
    isOnlineTrack: Boolean = false
) {
    val colors = PulseTheme.colors
    val view = LocalView.current
    var menuExpanded by remember { mutableStateOf(false) }

    val repeatActive = repeatMode != RepeatMode.OFF
    val repeatIcon = when (repeatMode) {
        RepeatMode.OFF -> Icons.Rounded.Repeat
        RepeatMode.ALL -> Icons.Rounded.RepeatOn
        RepeatMode.ONE -> Icons.Rounded.RepeatOne
    }
    val repeatDescRes = when (repeatMode) {
        RepeatMode.OFF -> R.string.now_playing_repeat_off_desc
        RepeatMode.ALL -> R.string.now_playing_repeat_all_desc
        RepeatMode.ONE -> R.string.now_playing_repeat_one_desc
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .testTag("now_playing_collapse_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.now_playing_collapse_desc),
                tint = colors.textPrimary,
                modifier = Modifier.size(PulseIconSize.Large)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = PulseSpacing.Sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.playing_from_overline),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 0.8.sp,
                    fontSize = 10.sp
                ),
                color = colors.textSecondary,
                maxLines = 1
            )
            Text(
                text = playbackSource.ifBlank { stringResource(R.string.playback_source_library) },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("now_playing_header_title")
            )
        }

        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onCycleRepeatMode()
            },
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .testTag("now_playing_repeat_button")
        ) {
            Icon(
                imageVector = repeatIcon,
                contentDescription = stringResource(repeatDescRes),
                tint = if (repeatActive) accentColor else colors.textSecondary,
                modifier = Modifier.size(22.dp)
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier
                    .size(PulseIconSize.TouchTarget)
                    .testTag("now_playing_more_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.now_playing_menu_desc),
                    tint = colors.textPrimary,
                    modifier = Modifier.size(PulseIconSize.Standard)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = PulseShapes.Medium,
                containerColor = colors.surfaceElevated
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_song_info), color = colors.textPrimary) },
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
                        onShowSongInfo()
                    },
                    modifier = Modifier.testTag("now_playing_menu_song_info")
                )

                if (!isOnlineTrack) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_add_to_playlist), color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        },
                        modifier = Modifier.testTag("now_playing_menu_add_to_playlist")
                    )
                }

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_go_to_album), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(PulseIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onGoToAlbum()
                    },
                    modifier = Modifier.testTag("now_playing_menu_go_to_album")
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_go_to_artist), color = colors.textPrimary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.PersonOutline,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(PulseIconSize.Small)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onGoToArtist()
                    },
                    modifier = Modifier.testTag("now_playing_menu_go_to_artist")
                )

                if (!isOnlineTrack) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.menu_delete),
                                color = colors.destructive
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = colors.destructive,
                                modifier = Modifier.size(PulseIconSize.Small)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("now_playing_menu_delete")
                    )
                }
            }
        }
    }
}
