package com.vgm.player.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOn
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vgm.player.R
import com.vgm.player.domain.model.RepeatMode
import com.vgm.player.ui.components.GlassIconButton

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
    onDelete: () -> Unit = {}
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val repeatActive = repeatMode != RepeatMode.OFF
    val repeatIcon = when (repeatMode) {
        RepeatMode.OFF -> Icons.Default.Repeat
        RepeatMode.ALL -> Icons.Default.RepeatOn
        RepeatMode.ONE -> Icons.Default.RepeatOne
    }
    val repeatDescRes = when (repeatMode) {
        RepeatMode.OFF -> R.string.now_playing_repeat_off_desc
        RepeatMode.ALL -> R.string.now_playing_repeat_all_desc
        RepeatMode.ONE -> R.string.now_playing_repeat_one_desc
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            onClick = onClose,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_collapse_button")
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.now_playing_collapse_desc),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.playing_from_overline),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.2.sp,
                    fontSize = 10.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                maxLines = 1
            )
            Text(
                text = playbackSource.ifBlank { stringResource(R.string.playback_source_library) },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("now_playing_header_title")
            )
        }

        GlassIconButton(
            onClick = onCycleRepeatMode,
            isActive = repeatActive,
            activeColor = accentColor,
            size = 42.dp,
            modifier = Modifier.testTag("now_playing_repeat_button")
        ) {
            Icon(
                imageVector = repeatIcon,
                contentDescription = stringResource(repeatDescRes),
                tint = if (repeatActive) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
            )
        }

        Box {
            GlassIconButton(
                onClick = { menuExpanded = true },
                size = 42.dp,
                modifier = Modifier.testTag("now_playing_more_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.now_playing_menu_desc),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_song_info)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = accentColor
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onShowSongInfo()
                    },
                    modifier = Modifier.testTag("now_playing_menu_song_info")
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_add_to_playlist)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                            contentDescription = null,
                            tint = accentColor
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onAddToPlaylist()
                    },
                    modifier = Modifier.testTag("now_playing_menu_add_to_playlist")
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_go_to_album)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Album,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onGoToAlbum()
                    },
                    modifier = Modifier.testTag("now_playing_menu_go_to_album")
                )

                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_go_to_artist)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onGoToArtist()
                    },
                    modifier = Modifier.testTag("now_playing_menu_go_to_artist")
                )

                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(R.string.menu_delete),
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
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
