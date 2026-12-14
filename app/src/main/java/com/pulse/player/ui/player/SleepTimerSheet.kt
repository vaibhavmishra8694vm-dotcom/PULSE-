package com.pulse.player.ui.player

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.SleepTimerMode
import com.pulse.player.domain.model.SleepTimerState
import com.pulse.player.ui.components.PulseSheetDragHandle
import com.pulse.player.ui.components.pulseQuietRowClickable
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    sleepTimer: SleepTimerState,
    accentColor: Color,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PulseTheme.colors
    val effectiveAccent = colors.accent
    val view = LocalView.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presetMinutes = listOf(10, 15, 30, 45, 60)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = PulseShapes.SheetTop,
        containerColor = colors.surfaceElevated,
        contentColor = colors.textPrimary,
        dragHandle = { PulseSheetDragHandle() },
        modifier = Modifier.testTag("sleep_timer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = PulseSpacing.ScreenHorizontal)
                .padding(bottom = PulseSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(PulseSpacing.Xs)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PulseSpacing.Xs, vertical = PulseSpacing.Sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = effectiveAccent,
                        modifier = Modifier.size(PulseIconSize.Standard)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.sleep_timer_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.sleep_timer_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }

                if (sleepTimer.isActive) {
                    val badgeText = if (sleepTimer.mode == SleepTimerMode.END_OF_TRACK) {
                        stringResource(R.string.sleep_timer_end_of_track)
                    } else {
                        val totalSeconds = ((sleepTimer.remainingMs + 999L) / 1000L).coerceAtLeast(1L)
                        val minsLeft = (totalSeconds / 60L).toInt()
                        if (minsLeft >= 1) {
                            pluralStringResource(R.plurals.sleep_timer_min_left, minsLeft, minsLeft)
                        } else {
                            val secsLeft = totalSeconds.toInt().coerceAtLeast(1)
                            pluralStringResource(R.plurals.sleep_timer_sec_left, secsLeft, secsLeft)
                        }
                    }
                    Surface(
                        color = effectiveAccent.copy(alpha = 0.14f),
                        shape = PulseShapes.Pill
                    ) {
                        Text(
                            text = badgeText,
                            style = PulseTextStyles.TabularBadge.copy(fontWeight = FontWeight.SemiBold),
                            color = effectiveAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(PulseSpacing.Xs))

            SleepTimerOptionRow(
                label = stringResource(R.string.sleep_timer_off),
                icon = Icons.Rounded.TimerOff,
                selected = !sleepTimer.isActive,
                accentColor = effectiveAccent,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onCancelTimer()
                    onDismiss()
                },
                modifier = Modifier.testTag("sleep_timer_option_off")
            )

            presetMinutes.forEach { minutes ->
                val expectedTotalMs = minutes * 60_000L
                val isSelected = sleepTimer.mode == SleepTimerMode.DURATION &&
                    sleepTimer.totalDurationMs == expectedTotalMs
                SleepTimerOptionRow(
                    label = pluralStringResource(R.plurals.sleep_timer_minutes_count, minutes, minutes),
                    icon = Icons.Rounded.Timer,
                    selected = isSelected,
                    accentColor = effectiveAccent,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectMinutes(minutes)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("sleep_timer_option_$minutes")
                )
            }

            SleepTimerOptionRow(
                label = stringResource(R.string.sleep_timer_end_of_track),
                icon = Icons.Rounded.MusicNote,
                selected = sleepTimer.mode == SleepTimerMode.END_OF_TRACK,
                accentColor = effectiveAccent,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onSelectEndOfTrack()
                    onDismiss()
                },
                modifier = Modifier.testTag("sleep_timer_option_end_of_track")
            )

            Spacer(modifier = Modifier.height(PulseSpacing.Xs))
        }
    }
}

@Composable
private fun SleepTimerOptionRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(PulseShapes.Medium)
            .background(if (selected) accentColor.copy(alpha = 0.12f) else Color.Transparent)
            .pulseQuietRowClickable(onClick = onClick)
            .padding(horizontal = PulseSpacing.Lg, vertical = PulseSpacing.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accentColor else colors.textSecondary,
                modifier = Modifier.size(PulseIconSize.Small)
            )
            Spacer(modifier = Modifier.width(PulseSpacing.Lg))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) accentColor else colors.textPrimary
            )
        }

        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(PulseIconSize.Small)
            )
        }
    }
}
