package com.pulse.player.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.OnlineCatalogError
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

/**
 * Compact, flat true-black tonal status banner rendered inline when Home falls back
 * from online streaming to offline device audio (offline, missing/invalid API key,
 * network error, or empty catalog).
 */
@Composable
internal fun OnlineFallbackStatusBanner(
    reason: OnlineFallbackReason,
    error: OnlineCatalogError? = null,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (reason == OnlineFallbackReason.NONE) return

    val isApiKeyRejected = error is OnlineCatalogError.HttpError &&
        (error.statusCode == 401 || error.statusCode == 403)
    val isApiKeyMissing = error is OnlineCatalogError.MissingApiKey

    val icon = when {
        reason == OnlineFallbackReason.OFFLINE || error is OnlineCatalogError.Offline -> Icons.Rounded.WifiOff
        isApiKeyMissing || isApiKeyRejected -> Icons.Rounded.Key
        else -> Icons.Rounded.CloudOff
    }
    val message = when {
        reason == OnlineFallbackReason.OFFLINE || error is OnlineCatalogError.Offline ->
            stringResource(R.string.online_fallback_offline_message)
        isApiKeyMissing -> stringResource(R.string.online_fallback_api_key_missing_message)
        isApiKeyRejected -> stringResource(R.string.online_fallback_api_key_invalid_message)
        reason == OnlineFallbackReason.EMPTY_CATALOG ->
            stringResource(R.string.online_fallback_empty_message)
        else -> stringResource(R.string.online_fallback_error_message)
    }
    val showRetry = reason == OnlineFallbackReason.REQUEST_FAILED || reason == OnlineFallbackReason.EMPTY_CATALOG

    OnlineStatusBannerContainer(
        icon = icon,
        message = message,
        showRetry = showRetry,
        onRetry = onRetry,
        bannerTestTag = "online_fallback_banner",
        retryTestTag = "online_fallback_retry_button",
        modifier = modifier
    )
}

/**
 * Compact inline banner displayed when an online search query fails while online,
 * allowing the user to retry immediately without losing loaded tracks.
 */
@Composable
internal fun OnlineSearchErrorBanner(
    error: OnlineCatalogError?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (error == null) return
    val isApiKeyRejected = error is OnlineCatalogError.HttpError &&
        (error.statusCode == 401 || error.statusCode == 403)
    val message = when {
        error is OnlineCatalogError.Offline -> stringResource(R.string.online_fallback_offline_message)
        error is OnlineCatalogError.MissingApiKey -> stringResource(R.string.online_fallback_api_key_missing_message)
        isApiKeyRejected -> stringResource(R.string.online_fallback_api_key_invalid_message)
        else -> stringResource(R.string.online_search_error_message)
    }
    val icon = when {
        error is OnlineCatalogError.Offline -> Icons.Rounded.WifiOff
        error is OnlineCatalogError.MissingApiKey || isApiKeyRejected -> Icons.Rounded.Key
        else -> Icons.Rounded.CloudOff
    }
    OnlineStatusBannerContainer(
        icon = icon,
        message = message,
        showRetry = error !is OnlineCatalogError.Offline,
        onRetry = onRetry,
        bannerTestTag = "online_search_error_banner",
        retryTestTag = "online_search_retry_button",
        modifier = modifier
    )
}

@Composable
private fun OnlineStatusBannerContainer(
    icon: ImageVector,
    message: String,
    showRetry: Boolean,
    onRetry: () -> Unit,
    bannerTestTag: String,
    retryTestTag: String,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = PulseSpacing.ScreenHorizontal,
                vertical = PulseSpacing.Xs
            )
            .clip(PulseShapes.Medium)
            .background(colors.surfaceElevated)
            .padding(
                start = PulseSpacing.Md,
                end = if (showRetry) PulseSpacing.Xs else PulseSpacing.Md,
                top = PulseSpacing.Xs,
                bottom = PulseSpacing.Xs
            )
            .defaultMinSize(minHeight = 44.dp)
            .testTag(bannerTestTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(PulseIconSize.Small)
            )
            Spacer(modifier = Modifier.width(PulseSpacing.Sm))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (showRetry) {
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .defaultMinSize(minHeight = PulseIconSize.TouchTarget)
                    .testTag(retryTestTag)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.online_fallback_retry_button),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.accent
                )
            }
        }
    }
}
