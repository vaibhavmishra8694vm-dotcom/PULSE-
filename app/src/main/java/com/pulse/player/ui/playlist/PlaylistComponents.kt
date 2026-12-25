package com.pulse.player.ui.playlist

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.pulse.player.R
import com.pulse.player.domain.model.Playlist
import com.pulse.player.domain.model.Song
import com.pulse.player.security.FilenameSanitizer
import com.pulse.player.ui.components.PulseSheetDragHandle
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@Composable
fun PlaylistCollageCover(
    artUris: List<String>,
    contentDescription: String?,
    cornerRadius: Dp = 8.dp,
    imageSizePx: Int = 256,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center
    ) {
        when {
            artUris.isEmpty() -> {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = contentDescription,
                    tint = colors.textTertiary,
                    modifier = Modifier.fillMaxSize(0.46f)
                )
            }

            artUris.size == 1 -> {
                CollageTileImage(
                    artUri = artUris.first(),
                    contentDescription = contentDescription,
                    imageSizePx = imageSizePx,
                    modifier = Modifier.fillMaxSize()
                )
            }

            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        CollageTileSlot(
                            artUri = artUris.getOrNull(0),
                            contentDescription = contentDescription,
                            imageSizePx = (imageSizePx / 2).coerceAtLeast(96),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        CollageTileSlot(
                            artUri = artUris.getOrNull(1),
                            contentDescription = null,
                            imageSizePx = (imageSizePx / 2).coerceAtLeast(96),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        CollageTileSlot(
                            artUri = artUris.getOrNull(2),
                            contentDescription = null,
                            imageSizePx = (imageSizePx / 2).coerceAtLeast(96),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        CollageTileSlot(
                            artUri = artUris.getOrNull(3),
                            contentDescription = null,
                            imageSizePx = (imageSizePx / 2).coerceAtLeast(96),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollageTileSlot(
    artUri: String?,
    contentDescription: String?,
    imageSizePx: Int,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    if (artUri.isNullOrBlank()) {
        Box(
            modifier = modifier.background(colors.surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = contentDescription,
                tint = colors.textTertiary,
                modifier = Modifier.fillMaxSize(0.42f)
            )
        }
    } else {
        CollageTileImage(
            artUri = artUri,
            contentDescription = contentDescription,
            imageSizePx = imageSizePx,
            modifier = modifier
        )
    }
}

@Composable
private fun CollageTileImage(
    artUri: String,
    contentDescription: String?,
    imageSizePx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val placeholderPainter = painterResource(id = R.drawable.ic_music_note_placeholder)
    val request = remember(artUri, imageSizePx) {
        ImageRequest.Builder(context)
            .data(artUri)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(false)
            .size(imageSizePx)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        placeholder = placeholderPainter,
        error = placeholderPainter,
        fallback = placeholderPainter,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialName: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
    var hasEdited by remember { mutableStateOf(false) }
    val sanitizedName = FilenameSanitizer.sanitize(nameInput)
    val isValid = sanitizedName != null
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            OutlinedTextField(
                value = nameInput,
                onValueChange = {
                    nameInput = it
                    hasEdited = true
                },
                label = { Text(stringResource(R.string.playlist_name_label)) },
                placeholder = { Text(stringResource(R.string.playlist_name_placeholder)) },
                singleLine = true,
                shape = PulseShapes.Medium,
                isError = hasEdited && !isValid,
                supportingText = if (hasEdited && !isValid) {
                    { Text(stringResource(R.string.playlist_name_empty_error)) }
                } else {
                    null
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accent
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (sanitizedName != null) {
                            onConfirm(sanitizedName)
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("playlist_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (sanitizedName != null) {
                        onConfirm(sanitizedName)
                    }
                },
                enabled = isValid,
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("playlist_name_confirm_button")
            ) {
                Text(text = confirmLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("playlist_name_cancel_button")
            ) {
                Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun DeletePlaylistDialog(
    playlist: Playlist,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.playlist_delete_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Text(
                text = stringResource(R.string.playlist_delete_body, playlist.name),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.destructive,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("playlist_delete_confirm_button")
            ) {
                Text(stringResource(R.string.delete_button), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("playlist_delete_cancel_button")
            ) {
                Text(stringResource(R.string.cancel_button), color = colors.textSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistBottomSheet(
    song: Song,
    playlists: List<Playlist>,
    onSelectPlaylist: (Playlist) -> Unit,
    onNewPlaylistClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = PulseShapes.SheetTop,
        containerColor = colors.surfaceElevated,
        contentColor = colors.textPrimary,
        dragHandle = { PulseSheetDragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = PulseSpacing.Lg)
                .testTag("add_to_playlist_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Xs)
            ) {
                Text(
                    text = stringResource(R.string.add_to_playlist_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${song.title} • ${song.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(PulseSpacing.Md))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .pulseQuietRowClickable(onClick = onNewPlaylistClick)
                    .padding(horizontal = PulseSpacing.Xl, vertical = 10.dp)
                    .testTag("add_to_playlist_new_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(PulseShapes.Small)
                        .background(colors.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(PulseIconSize.Standard)
                    )
                }

                Spacer(modifier = Modifier.width(PulseSpacing.Md))

                Text(
                    text = stringResource(R.string.playlist_new_button),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent
                )
            }

            Spacer(modifier = Modifier.height(PulseSpacing.Xs))

            if (playlists.isEmpty()) {
                Text(
                    text = stringResource(R.string.add_to_playlist_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Lg)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    contentPadding = PaddingValues(vertical = PulseSpacing.Xs)
                ) {
                    items(
                        items = playlists,
                        key = { playlist -> "sheet_playlist_${playlist.id}" },
                        contentType = { "sheet_playlist_row" }
                    ) { playlist ->
                        val alreadyAdded = playlist.songs.any { it.id == song.id }
                        val countLabel = pluralStringResource(
                            R.plurals.song_count,
                            playlist.songCount,
                            playlist.songCount
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .pulseQuietRowClickable { onSelectPlaylist(playlist) }
                                .padding(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Sm)
                                .testTag("add_to_playlist_row_${playlist.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PlaylistCollageCover(
                                artUris = playlist.collageArtUris,
                                contentDescription = null,
                                cornerRadius = 8.dp,
                                imageSizePx = 140,
                                modifier = Modifier.size(44.dp)
                            )

                            Spacer(modifier = Modifier.width(PulseSpacing.Md))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = countLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (alreadyAdded) {
                                Spacer(modifier = Modifier.width(PulseSpacing.Sm))
                                Box(
                                    modifier = Modifier
                                        .clip(PulseShapes.Pill)
                                        .background(colors.accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = stringResource(R.string.playlist_in_playlist_badge),
                                            tint = colors.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.playlist_in_playlist_badge),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
