package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.R
import com.example.domain.model.Song
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassElevated

@Composable
fun SongInfoDialog(
    song: Song,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("song_info_dialog"),
            shape = RoundedCornerShape(28.dp),
            containerColor = VgmGlassElevated,
            containerAlpha = 0.88f,
            shadowElevation = 20.dp,
            enableBackdropBlur = true,
            blurRadiusDp = 18f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlassSurface(
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    containerAlpha = 0.55f,
                    accentBorderColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LibraryMusic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.song_info_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    InfoMetadataRow(
                        icon = Icons.Default.MusicNote,
                        label = stringResource(R.string.song_info_title_label),
                        value = song.title
                    )
                    InfoMetadataRow(
                        icon = Icons.Default.Person,
                        label = stringResource(R.string.song_info_artist_label),
                        value = song.artist
                    )
                    InfoMetadataRow(
                        icon = Icons.Default.Album,
                        label = stringResource(R.string.song_info_album_label),
                        value = song.album
                    )
                    InfoMetadataRow(
                        icon = Icons.Default.Schedule,
                        label = stringResource(R.string.song_info_duration_label),
                        value = song.formattedDuration
                    )
                    InfoMetadataRow(
                        icon = Icons.Default.Storage,
                        label = stringResource(R.string.song_info_file_size_label),
                        value = song.formattedFileSize
                    )
                    InfoMetadataRow(
                        icon = Icons.Default.AudioFile,
                        label = stringResource(R.string.song_info_format_label),
                        value = song.formattedFormat
                    )
                    InfoMetadataRow(
                        icon = Icons.Default.GraphicEq,
                        label = stringResource(R.string.song_info_bitrate_label),
                        value = song.formattedBitrate
                    )
                    InfoMetadataRow(
                        icon = Icons.Default.Folder,
                        label = stringResource(R.string.song_info_file_path_label),
                        value = song.filePath ?: song.contentUri
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("close_song_info_button")
                ) {
                    Text(
                        text = stringResource(R.string.close_button),
                        style = MaterialTheme.typography.labelLarge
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
    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        containerColor = VgmGlassBase,
        containerAlpha = 0.54f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(16.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
