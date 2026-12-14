package com.pulse.player.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.pulse.player.R
import com.pulse.player.domain.model.Song
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@Composable
fun SongInfoDialog(
    song: Song,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("song_info_dialog"),
            shape = PulseShapes.Dialog,
            color = colors.surfaceElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Xl)
            ) {
                Text(
                    text = stringResource(R.string.song_info_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )

                Spacer(modifier = Modifier.height(PulseSpacing.Lg))

                Column(
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    InfoMetadataRow(
                        icon = Icons.Rounded.MusicNote,
                        label = stringResource(R.string.song_info_title_label),
                        value = song.title
                    )
                    InfoMetadataRow(
                        icon = Icons.Rounded.Person,
                        label = stringResource(R.string.song_info_artist_label),
                        value = song.artist
                    )
                    InfoMetadataRow(
                        icon = Icons.Rounded.Album,
                        label = stringResource(R.string.song_info_album_label),
                        value = song.album
                    )
                    InfoMetadataRow(
                        icon = Icons.Rounded.Schedule,
                        label = stringResource(R.string.song_info_duration_label),
                        value = song.formattedDuration
                    )
                    InfoMetadataRow(
                        icon = Icons.Rounded.Storage,
                        label = stringResource(R.string.song_info_file_size_label),
                        value = song.formattedFileSize
                    )
                    InfoMetadataRow(
                        icon = Icons.Rounded.AudioFile,
                        label = stringResource(R.string.song_info_format_label),
                        value = song.formattedFormat
                    )
                    InfoMetadataRow(
                        icon = Icons.Rounded.GraphicEq,
                        label = stringResource(R.string.song_info_bitrate_label),
                        value = song.formattedBitrate
                    )
                    InfoMetadataRow(
                        icon = Icons.Rounded.Folder,
                        label = stringResource(R.string.song_info_file_path_label),
                        value = song.filePath ?: song.contentUri
                    )
                }

                Spacer(modifier = Modifier.height(PulseSpacing.Xl))

                Button(
                    onClick = onDismiss,
                    shape = PulseShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PulseIconSize.TouchTarget)
                        .testTag("close_song_info_button")
                ) {
                    Text(
                        text = stringResource(R.string.close_button),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoMetadataRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    val colors = PulseTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Spacer(modifier = Modifier.width(PulseSpacing.Md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
        }
    }
}
