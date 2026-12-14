package com.pulse.player.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

@Composable
fun LibraryEmptyStateView(
    isSearchFiltered: Boolean,
    isRefreshing: Boolean,
    emptyTitle: String,
    emptyBody: String,
    emptyIcon: ImageVector = Icons.Outlined.MusicOff,
    actionLabel: String? = null,
    @Suppress("UNUSED_PARAMETER") actionIcon: ImageVector? = null,
    onRescan: () -> Unit,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Xxl)
            .testTag("empty_state_container"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (isSearchFiltered) Icons.Rounded.Search else emptyIcon,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(36.dp)
            )

            Spacer(modifier = Modifier.height(PulseSpacing.Lg))

            Text(
                text = if (isSearchFiltered) {
                    stringResource(R.string.no_results_title)
                } else {
                    emptyTitle
                },
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("empty_state_title")
            )

            if (!isSearchFiltered && emptyBody.isNotBlank()) {
                Spacer(modifier = Modifier.height(PulseSpacing.Xs))
                Text(
                    text = emptyBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }

            Spacer(modifier = Modifier.height(PulseSpacing.Xl))

            if (isSearchFiltered) {
                Button(
                    onClick = onClearSearch,
                    shape = PulseShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Md),
                    modifier = Modifier
                        .height(PulseIconSize.TouchTarget)
                        .testTag("empty_clear_search_button")
                ) {
                    Text(
                        text = stringResource(R.string.clear_search_desc),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Button(
                    onClick = onRescan,
                    enabled = !isRefreshing,
                    shape = PulseShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    contentPadding = PaddingValues(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Md),
                    modifier = Modifier
                        .height(PulseIconSize.TouchTarget)
                        .testTag("empty_rescan_button")
                ) {
                    Text(
                        text = actionLabel ?: stringResource(R.string.rescan_button),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
fun LibrarySkeletonPlaceholder(
    rowCount: Int = 8,
    modifier: Modifier = Modifier
) {
    PulseSongListSkeleton(
        rowCount = rowCount,
        modifier = modifier.testTag("library_loading_skeleton")
    )
}
