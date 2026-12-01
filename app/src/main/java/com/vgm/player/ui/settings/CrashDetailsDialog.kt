package com.vgm.player.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vgm.player.R
import com.vgm.player.security.LocalCrashReporter
import com.vgm.player.ui.theme.VgmShapes
import com.vgm.player.ui.theme.VgmSpacing
import com.vgm.player.ui.theme.VgmTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CrashDetailsDialog(
    onCrashNoteCleared: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = VgmTheme.colors
    val scope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(true) }
    var crashNote by remember { mutableStateOf<String?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            LocalCrashReporter.readCrashNote(context)
        }
        crashNote = loaded
        isLoading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("crash_details_dialog"),
        shape = VgmShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.crash_details_dialog_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(VgmSpacing.Md)
            ) {
                Text(
                    text = stringResource(R.string.crash_details_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = VgmSpacing.Lg),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = colors.accent)
                        }
                    }

                    crashNote.isNullOrBlank() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(VgmShapes.Medium)
                                .background(colors.surface)
                                .padding(VgmSpacing.Md)
                        ) {
                            Text(
                                text = stringResource(R.string.crash_details_empty_message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                modifier = Modifier.testTag("crash_details_empty_text")
                            )
                        }
                    }

                    else -> {
                        val noteText = crashNote.orEmpty()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 280.dp)
                                .clip(VgmShapes.Medium)
                                .background(colors.surface)
                                .verticalScroll(rememberScrollState())
                                .padding(VgmSpacing.Md)
                        ) {
                            Text(
                                text = noteText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 17.sp
                                ),
                                color = colors.textPrimary,
                                modifier = Modifier.testTag("crash_details_content")
                            )
                        }

                        if (copiedFeedback) {
                            Text(
                                text = stringResource(R.string.crash_details_copied_message),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(VgmSpacing.Xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val note = crashNote
                if (!isLoading && !note.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("VGM Player crash note", note)
                            )
                            copiedFeedback = true
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("crash_details_copy_button")
                    ) {
                        Text(
                            text = stringResource(R.string.crash_details_copy_button),
                            color = colors.accent
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("crash_details_close_button")
                ) {
                    Text(
                        text = stringResource(R.string.crash_details_close_button),
                        color = colors.textPrimary
                    )
                }
            }
        },
        dismissButton = {
            if (!isLoading && !crashNote.isNullOrBlank()) {
                TextButton(
                    onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                LocalCrashReporter.clearCrashNote(context)
                            }
                            crashNote = null
                            copiedFeedback = false
                            onCrashNoteCleared()
                        }
                    },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("crash_details_clear_button")
                ) {
                    Text(
                        text = stringResource(R.string.crash_details_clear_button),
                        color = colors.destructive
                    )
                }
            }
        }
    )
}
