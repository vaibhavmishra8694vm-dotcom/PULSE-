package com.vgm.player.ui.videos

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vgm.player.R
import com.vgm.player.domain.model.NetworkStreamItem
import com.vgm.player.domain.model.StreamUrlValidationError
import com.vgm.player.domain.model.StreamUrlValidationResult
import com.vgm.player.security.FilenameSanitizer
import com.vgm.player.security.UrlValidator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoNetworkTabContent(
    recentStreams: List<NetworkStreamItem>,
    allowInsecureHttpStreams: Boolean = false,
    listState: LazyListState,
    bottomOverlayPadding: Dp,
    onPlayStream: (url: String, title: String) -> Unit,
    onRenameStream: (url: String, newTitle: String) -> Unit,
    onDeleteStream: (url: String) -> Unit,
    onClearAllStreams: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var urlInput by rememberSaveable { mutableStateOf("") }
    var titleInput by rememberSaveable { mutableStateOf("") }
    var validationError by remember { mutableStateOf<StreamUrlValidationError?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var renamingStream by remember { mutableStateOf<NetworkStreamItem?>(null) }
    var pendingCredentialsPlay by remember { mutableStateOf<Pair<String, String?>?>(null) }

    val liveValidation = remember(urlInput, allowInsecureHttpStreams) {
        if (urlInput.isBlank()) {
            null
        } else {
            UrlValidator.validate(
                rawInput = urlInput,
                allowInsecureHttp = allowInsecureHttpStreams,
                allowEmbeddedCredentials = false
            )
        }
    }
    val showNotSecureChip =
        (liveValidation as? StreamUrlValidationResult.Valid)?.isInsecureHttp == true ||
            (liveValidation as? StreamUrlValidationResult.Invalid)?.error == StreamUrlValidationError.INSECURE_HTTP_BLOCKED

    fun attemptPlayUrl(
        rawUrl: String,
        preferredTitle: String?,
        allowEmbeddedCredentials: Boolean,
        fromFormInput: Boolean
    ) {
        when (
            val result = UrlValidator.validate(
                rawInput = rawUrl,
                allowInsecureHttp = allowInsecureHttpStreams,
                allowEmbeddedCredentials = allowEmbeddedCredentials
            )
        ) {
            is StreamUrlValidationResult.Valid -> {
                if (fromFormInput) validationError = null
                val finalTitle = FilenameSanitizer.sanitize(preferredTitle) ?: result.suggestedTitle
                onPlayStream(result.normalizedUrl, finalTitle)
            }

            is StreamUrlValidationResult.Invalid -> {
                if (result.error == StreamUrlValidationError.EMBEDDED_CREDENTIALS) {
                    if (fromFormInput) validationError = null
                    pendingCredentialsPlay = rawUrl to preferredTitle
                } else if (fromFormInput) {
                    validationError = result.error
                } else {
                    val messageRes = when (result.error) {
                        StreamUrlValidationError.INSECURE_HTTP_BLOCKED -> R.string.videos_network_error_http_blocked
                        StreamUrlValidationError.TOO_LONG -> R.string.videos_network_error_too_long
                        else -> R.string.videos_network_error_malformed
                    }
                    onShowMessage(context.getString(messageRes))
                }
            }
        }
    }

    fun submitPlay() {
        attemptPlayUrl(
            rawUrl = urlInput,
            preferredTitle = titleInput,
            allowEmbeddedCredentials = false,
            fromFormInput = true
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .testTag("videos_network_list"),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomOverlayPadding + 16.dp)
        ) {
            item(key = "network_input_form", contentType = "network_form") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { next ->
                            urlInput = next
                            if (validationError != null) validationError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("network_stream_url_input"),
                        label = { Text(stringResource(R.string.videos_network_url_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.videos_network_url_placeholder),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        singleLine = true,
                        isError = validationError != null,
                        supportingText = validationError?.let { err ->
                            {
                                Text(
                                    text = streamValidationErrorMessage(err),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        trailingIcon = if (urlInput.isNotEmpty()) {
                            {
                                IconButton(
                                    onClick = {
                                        urlInput = ""
                                        validationError = null
                                    },
                                    modifier = Modifier.testTag("network_clear_url_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = stringResource(R.string.clear_search_desc)
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(onGo = { submitPlay() }),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent
                        )
                    )

                    if (showNotSecureChip) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x33FFB74D))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("network_not_secure_chip"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = null,
                                tint = Color(0xFFFFB74D),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.videos_network_not_secure),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFFFFB74D)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("network_stream_title_input"),
                        label = { Text(stringResource(R.string.videos_network_title_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.videos_network_title_placeholder),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitPlay() }),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                // Read clipboard ONLY when user explicitly taps Paste
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = clipboard?.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                                    ?.trim()
                                if (pasted.isNullOrEmpty()) {
                                    onShowMessage(context.getString(R.string.videos_network_clipboard_empty))
                                } else {
                                    urlInput = pasted
                                    validationError = null
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("network_paste_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.videos_network_paste),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = { submitPlay() },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1.2f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("network_play_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.videos_network_play),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.videos_network_supported_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (recentStreams.isEmpty()) {
                item(key = "network_recent_empty", contentType = "network_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudQueue,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.videos_network_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.videos_network_empty_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                item(key = "network_recent_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.videos_network_recent_header),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = { showClearAllDialog = true },
                            modifier = Modifier.testTag("network_clear_all_button")
                        ) {
                            Text(
                                text = stringResource(R.string.videos_network_clear_all),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                items(
                    items = recentStreams,
                    key = { "stream_${it.url}" },
                    contentType = { "stream_row" }
                ) { stream ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                onDeleteStream(stream.url)
                                true
                            } else {
                                false
                            }
                        }
                    )

                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = true,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f))
                                    .padding(horizontal = 24.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteSweep,
                                    contentDescription = stringResource(R.string.menu_delete),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    ) {
                        Box(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                            RecentNetworkStreamRow(
                                stream = stream,
                                onPlay = {
                                    attemptPlayUrl(
                                        rawUrl = stream.url,
                                        preferredTitle = stream.title,
                                        allowEmbeddedCredentials = false,
                                        fromFormInput = false
                                    )
                                },
                                onRename = { renamingStream = stream },
                                onDelete = { onDeleteStream(stream.url) }
                            )
                        }
                    }
                }
            }
        }
    }

    renamingStream?.let { stream ->
        RenameNetworkStreamDialog(
            stream = stream,
            onConfirm = { newTitle ->
                renamingStream = null
                onRenameStream(stream.url, newTitle)
            },
            onDismiss = { renamingStream = null }
        )
    }

    pendingCredentialsPlay?.let { (rawUrl, preferredTitle) ->
        AlertDialog(
            onDismissRequest = { pendingCredentialsPlay = null },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.videos_network_credentials_dialog_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.videos_network_credentials_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingCredentialsPlay = null
                        attemptPlayUrl(
                            rawUrl = rawUrl,
                            preferredTitle = preferredTitle,
                            allowEmbeddedCredentials = true,
                            fromFormInput = rawUrl == urlInput
                        )
                    },
                    modifier = Modifier.testTag("network_credentials_confirm_button")
                ) {
                    Text(stringResource(R.string.videos_network_credentials_play_anyway))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingCredentialsPlay = null },
                    modifier = Modifier.testTag("network_credentials_cancel_button")
                ) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = stringResource(R.string.videos_network_clear_all_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.videos_network_clear_all_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllStreams()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("network_clear_all_confirm_button")
                ) {
                    Text(stringResource(R.string.clear_confirm_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text(stringResource(R.string.cancel_button))
                }
            }
        )
    }
}

@Composable
private fun RecentNetworkStreamRow(
    stream: NetworkStreamItem,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isInsecure = remember(stream.url) {
        stream.url.trim().startsWith("http://", ignoreCase = true)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .defaultMinSize(minHeight = 68.dp)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .testTag("network_stream_row_${stream.url.hashCode()}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stream.title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isInsecure) {
                    Text(
                        text = "HTTP",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color(0xFFFFB74D),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0x28FFB74D))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = stream.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box {
            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = stringResource(R.string.videos_options_desc, stream.title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.videos_menu_play)) },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onPlay()
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.videos_menu_rename)) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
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
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun RenameNetworkStreamDialog(
    stream: NetworkStreamItem,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(stream.url) { mutableStateOf(stream.title) }
    var showError by remember(stream.url) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = stringResource(R.string.videos_network_rename_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (showError && it.trim().isNotEmpty()) showError = false
                },
                label = { Text(stringResource(R.string.videos_network_title_label)) },
                singleLine = true,
                isError = showError,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("network_rename_input")
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val sanitized = FilenameSanitizer.sanitize(title)
                    if (sanitized == null) {
                        showError = true
                    } else {
                        onConfirm(sanitized)
                    }
                },
                modifier = Modifier.testTag("network_rename_confirm_button")
            ) {
                Text(stringResource(R.string.save_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel_button))
            }
        }
    )
}

@Composable
private fun streamValidationErrorMessage(error: StreamUrlValidationError): String = when (error) {
    StreamUrlValidationError.EMPTY -> stringResource(R.string.videos_network_error_empty)
    StreamUrlValidationError.TOO_LONG -> stringResource(R.string.videos_network_error_too_long)
    StreamUrlValidationError.CONTAINS_WHITESPACE -> stringResource(R.string.videos_network_error_whitespace)
    StreamUrlValidationError.MISSING_SCHEME -> stringResource(R.string.videos_network_error_missing_scheme)
    StreamUrlValidationError.UNSUPPORTED_SCHEME -> stringResource(R.string.videos_network_error_unsupported_scheme)
    StreamUrlValidationError.MISSING_HOST -> stringResource(R.string.videos_network_error_missing_host)
    StreamUrlValidationError.EMBEDDED_CREDENTIALS -> stringResource(R.string.videos_network_error_credentials)
    StreamUrlValidationError.INSECURE_HTTP_BLOCKED -> stringResource(R.string.videos_network_error_http_blocked)
    StreamUrlValidationError.MALFORMED_URL -> stringResource(R.string.videos_network_error_malformed)
}
