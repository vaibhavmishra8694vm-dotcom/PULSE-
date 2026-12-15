package com.pulse.player.ui.settings

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.ApiKeyValidationError
import com.pulse.player.domain.model.OnlineAudioSource
import com.pulse.player.domain.model.OnlineConnectionTestResult
import com.pulse.player.domain.model.OnlineProviderConfigState
import com.pulse.player.domain.repository.SaveApiKeyResult
import com.pulse.player.ui.components.AmbientGlassBackground
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme
import kotlinx.coroutines.launch

internal fun defaultOnlineProviderConfigs(): Map<OnlineAudioSource, OnlineProviderConfigState> =
    OnlineAudioSource.entries.associateWith { OnlineProviderConfigState(source = it) }

@Composable
fun ConnectApiScreen(
    providerConfigs: Map<OnlineAudioSource, OnlineProviderConfigState>,
    isOnline: Boolean,
    onSaveApiKey: suspend (OnlineAudioSource, String) -> SaveApiKeyResult,
    onClearApiKey: suspend (OnlineAudioSource) -> Unit,
    onTestConnection: suspend (OnlineAudioSource, String) -> OnlineConnectionTestResult = { source, _ ->
        OnlineConnectionTestResult.Failure("Connection test unavailable for ${source.displayName}")
    },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var editingSource by rememberSaveable { mutableStateOf<OnlineAudioSource?>(null) }
    var verifiedConnectedSources by remember { mutableStateOf<Set<OnlineAudioSource>>(emptySet()) }
    var testingCardSource by remember { mutableStateOf<OnlineAudioSource?>(null) }

    BackHandler {
        if (editingSource != null) {
            editingSource = null
        } else {
            onBack()
        }
    }

    val openPortal: (OnlineAudioSource) -> Unit = { source ->
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source.portalUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!launched) {
            scope.launch {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.connect_api_browser_unavailable)
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("connect_api_screen")
    ) {
        AmbientGlassBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            ConnectApiTopBar(
                isOnline = isOnline,
                onBack = onBack
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    horizontal = PulseSpacing.ScreenHorizontal,
                    vertical = PulseSpacing.Md
                ),
                verticalArrangement = Arrangement.spacedBy(PulseSpacing.Lg)
            ) {
                item(key = "connect_api_intro") {
                    Text(
                        text = stringResource(R.string.connect_api_intro),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }

                items(
                    items = OnlineAudioSource.entries,
                    key = { it.id }
                ) { source ->
                    val config = providerConfigs[source] ?: OnlineProviderConfigState(source = source)
                    OnlineProviderConfigCard(
                        config = config,
                        isOnline = isOnline,
                        isVerifiedConnected = source in verifiedConnectedSources && config.isReadyForRequests,
                        isTestingConnection = testingCardSource == source,
                        onAddOrUpdateKey = { editingSource = source },
                        onGetApiKey = { openPortal(source) },
                        onTestSavedUrl = if (source.usesBaseUrlConfig && !config.savedBaseUrl.isNullOrBlank()) {
                            {
                                val savedUrl = config.savedBaseUrl
                                if (testingCardSource == null && !savedUrl.isNullOrBlank()) {
                                    testingCardSource = source
                                    scope.launch {
                                        val result = onTestConnection(source, savedUrl)
                                        testingCardSource = null
                                        when (result) {
                                            is OnlineConnectionTestResult.Success -> {
                                                verifiedConnectedSources = verifiedConnectedSources + source
                                                snackbarHostState.showSnackbar(
                                                    context.getString(
                                                        R.string.connect_api_test_success,
                                                        result.normalizedBaseUrl.removePrefix("https://")
                                                    )
                                                )
                                            }
                                            is OnlineConnectionTestResult.Failure -> {
                                                verifiedConnectedSources = verifiedConnectedSources - source
                                                snackbarHostState.showSnackbar(result.message)
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            null
                        },
                        onClearKey = {
                            scope.launch {
                                onClearApiKey(source)
                                verifiedConnectedSources = verifiedConnectedSources - source
                                snackbarHostState.showSnackbar(
                                    context.getString(
                                        if (source.usesBaseUrlConfig) {
                                            R.string.connect_api_url_cleared_snackbar
                                        } else {
                                            R.string.connect_api_key_cleared_snackbar
                                        },
                                        source.displayName
                                    )
                                )
                            }
                        }
                    )
                }

                item(key = "connect_api_privacy_note") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(PulseShapes.Medium)
                            .background(colors.surface)
                            .padding(PulseSpacing.Lg),
                        verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
                    ) {
                        Text(
                            text = stringResource(R.string.connect_api_storage_note_title),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.connect_api_storage_note_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                item(key = "connect_api_bottom_spacer") {
                    Spacer(modifier = Modifier.height(PulseSpacing.Xl))
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(PulseSpacing.Md)
        )
    }

    val activeEditingSource = editingSource
    if (activeEditingSource != null) {
        val currentConfig = providerConfigs[activeEditingSource]
            ?: OnlineProviderConfigState(source = activeEditingSource)
        ConnectApiCredentialDialog(
            config = currentConfig,
            isOnline = isOnline,
            onTestConnection = { rawUrl ->
                val result = onTestConnection(activeEditingSource, rawUrl)
                if (result is OnlineConnectionTestResult.Success) {
                    verifiedConnectedSources = verifiedConnectedSources + activeEditingSource
                }
                result
            },
            onSave = { rawValue ->
                val result = onSaveApiKey(activeEditingSource, rawValue)
                if (result is SaveApiKeyResult.Saved) {
                    editingSource = null
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(
                                if (activeEditingSource.usesBaseUrlConfig) {
                                    R.string.connect_api_url_saved_snackbar
                                } else {
                                    R.string.connect_api_key_saved_snackbar
                                },
                                activeEditingSource.displayName
                            )
                        )
                    }
                }
                result
            },
            onClear = {
                scope.launch {
                    onClearApiKey(activeEditingSource)
                    verifiedConnectedSources = verifiedConnectedSources - activeEditingSource
                    editingSource = null
                    snackbarHostState.showSnackbar(
                        context.getString(
                            if (activeEditingSource.usesBaseUrlConfig) {
                                R.string.connect_api_url_cleared_snackbar
                            } else {
                                R.string.connect_api_key_cleared_snackbar
                            },
                            activeEditingSource.displayName
                        )
                    )
                }
            },
            onDismiss = { editingSource = null }
        )
    }
}

@Composable
private fun ConnectApiTopBar(
    isOnline: Boolean,
    onBack: () -> Unit
) {
    val colors = PulseTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(PulseIconSize.TouchTarget)
                .testTag("connect_api_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.back_button_desc),
                tint = colors.textPrimary
            )
        }

        Text(
            text = stringResource(R.string.connect_api_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = PulseSpacing.Sm)
        )

        val pillBg = if (isOnline) {
            colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
        } else {
            colors.surfaceElevated
        }
        val pillFg = if (isOnline) colors.accent else colors.textSecondary

        Row(
            modifier = Modifier
                .clip(PulseShapes.Pill)
                .background(pillBg)
                .padding(horizontal = PulseSpacing.Md, vertical = 6.dp)
                .testTag("connect_api_network_pill"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = pillFg,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(
                    if (isOnline) R.string.connect_api_network_online else R.string.connect_api_network_offline
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = pillFg
            )
        }
    }
}

@Composable
private fun OnlineProviderConfigCard(
    config: OnlineProviderConfigState,
    isOnline: Boolean,
    isVerifiedConnected: Boolean,
    isTestingConnection: Boolean,
    onAddOrUpdateKey: () -> Unit,
    onGetApiKey: () -> Unit,
    onTestSavedUrl: (() -> Unit)?,
    onClearKey: () -> Unit
) {
    val colors = PulseTheme.colors
    val view = LocalView.current
    val source = config.source
    val isUrlSource = source.usesBaseUrlConfig

    val statusText = when {
        isUrlSource && isVerifiedConnected -> stringResource(R.string.connect_api_status_connected)
        isUrlSource && config.hasUserApiKey -> stringResource(R.string.connect_api_status_url_saved)
        isUrlSource && config.hasBuildDefaultKey -> stringResource(R.string.connect_api_status_build_key)
        isUrlSource -> stringResource(R.string.connect_api_status_setup_required)
        config.hasUserApiKey -> stringResource(R.string.connect_api_status_key_saved)
        config.hasBuildDefaultKey -> stringResource(R.string.connect_api_status_build_key)
        config.usesPublicAccessWithoutKey -> stringResource(R.string.connect_api_status_public_ready)
        else -> stringResource(R.string.connect_api_status_key_required)
    }

    val statusPositive = config.isReadyForRequests
    val statusBg = if (statusPositive) {
        colors.accent.copy(alpha = if (colors.isDark) 0.18f else 0.12f)
    } else {
        colors.surfaceElevated
    }
    val statusFg = if (statusPositive) colors.accent else colors.textSecondary

    val description = when (source) {
        OnlineAudioSource.JIOSAAVN -> stringResource(R.string.connect_api_jiosaavn_desc)
        OnlineAudioSource.JAMENDO -> stringResource(R.string.connect_api_jamendo_desc)
    }
    val providerIcon = when (source) {
        OnlineAudioSource.JIOSAAVN -> Icons.Rounded.MusicNote
        OnlineAudioSource.JAMENDO -> Icons.Rounded.LibraryMusic
    }
    val hostCaption = when {
        isUrlSource && !config.maskedKeyPreview.isNullOrBlank() -> config.maskedKeyPreview
        isUrlSource -> stringResource(R.string.connect_api_jiosaavn_unconfigured_host)
        else -> source.baseUrl.removePrefix("https://")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PulseShapes.Medium)
            .background(colors.surface)
            .padding(PulseSpacing.Lg)
            .testTag("connect_api_card_${source.id}"),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(PulseShapes.Small)
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = providerIcon,
                    contentDescription = null,
                    tint = if (statusPositive) colors.accent else colors.textSecondary,
                    modifier = Modifier.size(PulseIconSize.Standard)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = hostCaption,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .clip(PulseShapes.Pill)
                    .background(statusBg)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("connect_api_status_${source.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = when {
                        statusPositive -> Icons.Rounded.CheckCircle
                        isUrlSource -> Icons.Rounded.Link
                        else -> Icons.Rounded.VpnKey
                    },
                    contentDescription = null,
                    tint = statusFg,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = statusFg,
                    maxLines = 1
                )
            }
        }

        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        if (config.hasUserApiKey && !config.maskedKeyPreview.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PulseShapes.Small)
                    .background(colors.surfaceElevated)
                    .padding(horizontal = PulseSpacing.Md, vertical = PulseSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isUrlSource) Icons.Rounded.Link else Icons.Rounded.Key,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(
                            if (isUrlSource) {
                                R.string.connect_api_saved_url_preview
                            } else {
                                R.string.connect_api_saved_key_preview
                            },
                            config.maskedKeyPreview
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onTestSavedUrl != null) {
                    TextButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onTestSavedUrl()
                        },
                        enabled = isOnline && !isTestingConnection,
                        modifier = Modifier
                            .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                            .testTag("connect_api_test_${source.id}")
                    ) {
                        if (isTestingConnection) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = colors.accent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.NetworkCheck,
                                contentDescription = null,
                                tint = if (isOnline) colors.accent else colors.textTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                if (isTestingConnection) {
                                    R.string.connect_api_testing_connection
                                } else {
                                    R.string.connect_api_test_connection_button
                                }
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isOnline) colors.accent else colors.textTertiary
                        )
                    }
                }

                IconButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onClearKey()
                    },
                    modifier = Modifier
                        .size(PulseIconSize.TouchTarget)
                        .testTag("connect_api_clear_${source.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(
                            if (isUrlSource) {
                                R.string.connect_api_remove_url_desc
                            } else {
                                R.string.connect_api_remove_key_desc
                            },
                            source.displayName
                        ),
                        tint = colors.destructive,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
        ) {
            Button(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onAddOrUpdateKey()
                },
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                    .testTag("connect_api_add_key_${source.id}")
            ) {
                Icon(
                    imageVector = if (isUrlSource) Icons.Rounded.Link else Icons.Rounded.VpnKey,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        when {
                            isUrlSource && config.hasUserApiKey -> R.string.connect_api_edit_url_button
                            isUrlSource -> R.string.connect_api_add_url_button
                            config.hasUserApiKey -> R.string.connect_api_update_key_button
                            else -> R.string.connect_api_add_key_button
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OutlinedButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onGetApiKey()
                },
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = colors.textPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                    .testTag("connect_api_get_key_${source.id}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (isUrlSource) {
                            R.string.connect_api_setup_guide_button
                        } else {
                            R.string.connect_api_get_key_button
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ConnectApiCredentialDialog(
    config: OnlineProviderConfigState,
    isOnline: Boolean,
    onTestConnection: suspend (String) -> OnlineConnectionTestResult,
    onSave: suspend (String) -> SaveApiKeyResult,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val source = config.source
    val isUrlSource = source.usesBaseUrlConfig

    var inputValue by rememberSaveable(source.id) {
        mutableStateOf(if (isUrlSource) config.savedBaseUrl.orEmpty() else "")
    }
    var isSecretVisible by rememberSaveable(source.id) { mutableStateOf(isUrlSource) }
    var validationError by remember(source.id) { mutableStateOf<ApiKeyValidationError?>(null) }
    var isSaving by remember(source.id) { mutableStateOf(false) }
    var isTesting by remember(source.id) { mutableStateOf(false) }
    var testResult by remember(source.id) { mutableStateOf<OnlineConnectionTestResult?>(null) }

    val errorMessage = when (validationError) {
        ApiKeyValidationError.EMPTY -> stringResource(
            if (isUrlSource) R.string.connect_api_error_url_empty else R.string.connect_api_error_empty
        )
        ApiKeyValidationError.CONTAINS_WHITESPACE -> stringResource(R.string.connect_api_error_whitespace)
        ApiKeyValidationError.CONTAINS_INVALID_CHARACTERS -> stringResource(R.string.connect_api_error_invalid_chars)
        ApiKeyValidationError.TOO_LONG -> stringResource(R.string.connect_api_error_too_long)
        ApiKeyValidationError.INVALID_BASE_URL -> stringResource(R.string.connect_api_error_invalid_url)
        ApiKeyValidationError.UNSAFE_HOST -> stringResource(R.string.connect_api_error_unsafe_host)
        null -> null
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving && !isTesting) onDismiss() },
        shape = PulseShapes.Dialog,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(
                    when {
                        isUrlSource && config.hasUserApiKey -> R.string.connect_api_dialog_update_url_title
                        isUrlSource -> R.string.connect_api_dialog_add_url_title
                        config.hasUserApiKey -> R.string.connect_api_dialog_update_title
                        else -> R.string.connect_api_dialog_add_title
                    },
                    source.displayName
                ),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md)) {
                Text(
                    text = stringResource(
                        when (source) {
                            OnlineAudioSource.JIOSAAVN -> R.string.connect_api_jiosaavn_dialog_hint
                            OnlineAudioSource.JAMENDO -> R.string.connect_api_jamendo_dialog_hint
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )

                OutlinedTextField(
                    value = inputValue,
                    onValueChange = {
                        inputValue = it
                        validationError = null
                        testResult = null
                    },
                    label = {
                        Text(
                            text = stringResource(
                                when (source) {
                                    OnlineAudioSource.JIOSAAVN -> R.string.connect_api_jiosaavn_url_label
                                    OnlineAudioSource.JAMENDO -> R.string.connect_api_jamendo_key_label
                                }
                            )
                        )
                    },
                    placeholder = if (isUrlSource) {
                        {
                            Text(
                                text = stringResource(R.string.connect_api_jiosaavn_url_placeholder),
                                color = colors.textTertiary
                            )
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg ->
                        {
                            Text(
                                text = msg,
                                color = colors.destructive,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    visualTransformation = if (isUrlSource || isSecretVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isUrlSource) KeyboardType.Uri else KeyboardType.Ascii,
                        imeAction = ImeAction.Done
                    ),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                        as? ClipboardManager
                                    val pasted = clipboard?.primaryClip
                                        ?.takeIf { it.itemCount > 0 }
                                        ?.getItemAt(0)
                                        ?.coerceToText(context)
                                        ?.toString()
                                        ?.trim()
                                    if (!pasted.isNullOrEmpty()) {
                                        inputValue = pasted
                                        validationError = null
                                        testResult = null
                                    }
                                },
                                modifier = Modifier.testTag("connect_api_paste_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = stringResource(R.string.videos_network_paste),
                                    tint = colors.textSecondary
                                )
                            }
                            if (!isUrlSource) {
                                IconButton(
                                    onClick = { isSecretVisible = !isSecretVisible },
                                    modifier = Modifier.testTag("connect_api_toggle_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (isSecretVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = stringResource(
                                            if (isSecretVisible) {
                                                R.string.connect_api_hide_key_desc
                                            } else {
                                                R.string.connect_api_show_key_desc
                                            }
                                        ),
                                        tint = colors.textSecondary
                                    )
                                }
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.textTertiary.copy(alpha = 0.4f),
                        focusedLabelColor = colors.accent,
                        unfocusedLabelColor = colors.textSecondary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.accent,
                        errorBorderColor = colors.destructive,
                        errorLabelColor = colors.destructive
                    ),
                    shape = PulseShapes.Medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_api_key_input")
                )

                if (isUrlSource) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (isTesting || isSaving) return@OutlinedButton
                                isTesting = true
                                testResult = null
                                scope.launch {
                                    testResult = onTestConnection(inputValue)
                                    isTesting = false
                                }
                            },
                            enabled = isOnline && inputValue.isNotBlank() && !isTesting && !isSaving,
                            shape = PulseShapes.Pill,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accent),
                            modifier = Modifier
                                .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                                .testTag("connect_api_dialog_test_button")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = colors.accent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (isTesting) {
                                        R.string.connect_api_testing_connection
                                    } else {
                                        R.string.connect_api_test_connection_button
                                    }
                                )
                            )
                        }
                    }

                    val activeTestResult = testResult
                    if (activeTestResult != null) {
                        val isSuccess = activeTestResult is OnlineConnectionTestResult.Success
                        val bannerColor = if (isSuccess) colors.accent else colors.destructive
                        val bannerText = when (activeTestResult) {
                            is OnlineConnectionTestResult.Success -> stringResource(
                                R.string.connect_api_test_success,
                                activeTestResult.normalizedBaseUrl.removePrefix("https://")
                            )
                            is OnlineConnectionTestResult.Failure -> activeTestResult.message
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PulseShapes.Small)
                                .background(bannerColor.copy(alpha = 0.14f))
                                .padding(horizontal = PulseSpacing.Md, vertical = PulseSpacing.Sm)
                                .testTag("connect_api_test_result"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                        ) {
                            Icon(
                                imageVector = if (isSuccess) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = bannerColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodySmall,
                                color = bannerColor
                            )
                        }
                    }
                }

                if (config.hasUserApiKey) {
                    TextButton(
                        onClick = onClear,
                        enabled = !isSaving && !isTesting,
                        modifier = Modifier.testTag("connect_api_dialog_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = colors.destructive,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isUrlSource) {
                                    R.string.connect_api_remove_saved_url_button
                                } else {
                                    R.string.connect_api_remove_saved_key_button
                                }
                            ),
                            color = colors.destructive
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (isSaving || isTesting) return@Button
                    isSaving = true
                    scope.launch {
                        when (val result = onSave(inputValue)) {
                            SaveApiKeyResult.Saved -> {
                                isSaving = false
                            }
                            is SaveApiKeyResult.Invalid -> {
                                validationError = result.error
                                isSaving = false
                            }
                        }
                    }
                },
                enabled = !isSaving && !isTesting,
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("connect_api_save_button")
            ) {
                Text(text = stringResource(R.string.save_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving && !isTesting,
                modifier = Modifier.testTag("connect_api_cancel_button")
            ) {
                Text(
                    text = stringResource(R.string.cancel_button),
                    color = colors.textSecondary
                )
            }
        }
    )
}
