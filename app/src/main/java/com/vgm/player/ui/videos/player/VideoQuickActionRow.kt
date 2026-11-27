package com.vgm.player.ui.videos.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.AbRepeatState
import com.vgm.player.domain.model.VideoOrientationMode
import com.vgm.player.domain.model.formatVideoSpeed

/**
 * Horizontally scrollable quick-action row displayed top-left under the video title bar.
 * Active states highlight in the app's primary accent green (#1DB954).
 */
@Composable
fun VideoQuickActionRow(
    nightModeEnabled: Boolean,
    abRepeatState: AbRepeatState,
    isPipActive: Boolean,
    equalizerEnabled: Boolean,
    isMirrored: Boolean,
    orientationMode: VideoOrientationMode,
    isMuted: Boolean,
    backgroundPlayEnabled: Boolean,
    playbackSpeed: Float,
    onNightModeClick: () -> Unit,
    onAbRepeatClick: () -> Unit,
    onPopupPlayClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onMirrorClick: () -> Unit,
    onLandscapeClick: () -> Unit,
    onMuteClick: () -> Unit,
    onBackgroundPlayClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val abLabel = when {
        abRepeatState.isLooping -> "A–B"
        abRepeatState.hasPointA -> "A…"
        else -> stringResource(R.string.video_quick_ab_repeat)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuickActionChip(
            icon = Icons.Rounded.Bedtime,
            label = stringResource(R.string.video_quick_night_mode),
            active = nightModeEnabled,
            onClick = onNightModeClick,
            testTag = "video_quick_night_mode"
        )

        QuickActionChip(
            icon = Icons.Rounded.Repeat,
            label = abLabel,
            active = abRepeatState.hasPointA,
            onClick = onAbRepeatClick,
            testTag = "video_quick_ab_repeat"
        )

        QuickActionChip(
            icon = Icons.Rounded.PictureInPictureAlt,
            label = stringResource(R.string.video_quick_popup),
            active = isPipActive,
            onClick = onPopupPlayClick,
            testTag = "video_quick_popup"
        )

        QuickActionChip(
            icon = Icons.Rounded.Equalizer,
            label = stringResource(R.string.video_quick_equalizer),
            active = equalizerEnabled,
            onClick = onEqualizerClick,
            testTag = "video_quick_equalizer"
        )

        QuickActionChip(
            icon = Icons.Rounded.Flip,
            label = stringResource(R.string.video_quick_mirror),
            active = isMirrored,
            onClick = onMirrorClick,
            testTag = "video_quick_mirror"
        )

        QuickActionChip(
            icon = Icons.Rounded.StayCurrentLandscape,
            label = stringResource(R.string.video_quick_landscape),
            active = orientationMode == VideoOrientationMode.LANDSCAPE,
            onClick = onLandscapeClick,
            testTag = "video_quick_landscape"
        )

        QuickActionChip(
            icon = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
            label = stringResource(R.string.video_quick_mute),
            active = isMuted,
            onClick = onMuteClick,
            testTag = "video_quick_mute"
        )

        QuickActionChip(
            icon = Icons.Rounded.Headphones,
            label = stringResource(R.string.video_quick_background),
            active = false,
            enabled = backgroundPlayEnabled,
            onClick = onBackgroundPlayClick,
            testTag = "video_quick_background"
        )

        QuickActionChip(
            icon = Icons.Rounded.Speed,
            label = if (playbackSpeed != 1.0f) {
                formatVideoSpeed(playbackSpeed)
            } else {
                stringResource(R.string.video_quick_speed)
            },
            active = playbackSpeed != 1.0f,
            onClick = onSpeedClick,
            testTag = "video_quick_speed"
        )

        // "More" arrow expanding the full video tools drawer
        QuickActionChip(
            icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            label = stringResource(R.string.video_quick_more),
            active = false,
            onClick = onMoreClick,
            testTag = "video_quick_more"
        )
    }
}

@Composable
private fun QuickActionChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    val primary = MaterialTheme.colorScheme.primary
    val bgColor = when {
        active -> primary
        else -> Color.Black.copy(alpha = 0.52f)
    }
    val contentColor = when {
        active -> MaterialTheme.colorScheme.onPrimary
        enabled -> Color.White
        else -> Color.White.copy(alpha = 0.42f)
    }
    val borderColor = when {
        active -> primary
        else -> Color.White.copy(alpha = 0.18f)
    }

    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(bgColor)
                .border(width = 1.dp, color = borderColor, shape = CircleShape)
                .padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
