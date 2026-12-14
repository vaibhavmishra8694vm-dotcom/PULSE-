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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

/**
 * Compact, flat true-black tonal status banner rendered inline when Home falls back
 * from online streaming to offline device audio (either offline or online load failure).
 */
@Composable
internal fun OnlineFallbackStatusBanner(
    reason: OnlineFallbackReason,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (reason == OnlineFallbackReason.NONE) return

    val colors = PulseTheme.colors
    val icon = when (reason) {
        OnlineFallbackReason.OFFLINE -> Icons.Rounded.WifiOff
        OnlineFallbackReason.REQUEST_FAILED,
        OnlineFallbackReason.EMPTY_CATALOG -> Icons.Rounded.CloudOff
        OnlineFallbackReason.NONE -> Icons.Rounded.CloudOff
    }
    val message = when (reason) {
        OnlineFallbackReason.OFFLINE -> stringResource(R.string.online_fallback_offline_message)
        OnlineFallbackReason.REQUEST_FAILED -> stringResource(R.string.online_fallback_error_message)
        OnlineFallbackReason.EMPTY_CATALOG -> stringResource(R.string.online_fallback_empty_message)
        OnlineFallbackReason.NONE -> ""
    }
    val showRetry = reason == OnlineFallbackReason.REQUEST_FAILED || reason == OnlineFallbackReason.EMPTY_CATALOG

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
            .testTag("online_fallback_banner"),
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
                    .testTag("online_fallback_retry_button")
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
