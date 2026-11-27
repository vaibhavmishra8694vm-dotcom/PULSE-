package com.vgm.player.ui.videos.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vgm.player.R
import com.vgm.player.domain.model.VideoAspectRatioMode
import com.vgm.player.domain.model.formatVideoTimestamp
import kotlin.math.abs
import kotlin.math.roundToLong

sealed interface VideoGestureFeedback {
    data class Brightness(val percent: Int) : VideoGestureFeedback
    data class Volume(val percent: Int) : VideoGestureFeedback
    data class Seek(val targetMs: Long, val durationMs: Long, val deltaMs: Long) : VideoGestureFeedback
    data class DoubleTapRewind(val seconds: Int = 10) : VideoGestureFeedback
    data class DoubleTapForward(val seconds: Int = 10) : VideoGestureFeedback
    data class PlayPauseToggle(val isPlaying: Boolean) : VideoGestureFeedback
    data class StatusBadge(val label: String) : VideoGestureFeedback
}

private enum class ActiveDragAxis {
    NONE,
    HORIZONTAL_SEEK,
    VERTICAL_LEFT_BRIGHTNESS,
    VERTICAL_RIGHT_VOLUME,
    PINCH_ZOOM
}

/**
 * Full-screen gesture capture layer above the video surface.
 *
 * - Locked mode: absorbs all drags/pinches/double-taps and only forwards single taps
 *   to reveal the single unlock button.
 * - Unlocked mode:
 *   - Single tap toggles controls.
 *   - Double tap left (< 35%) rewinds 10s; right (> 65%) forwards 10s; center toggles play/pause.
 *   - Vertical drag left half adjusts window brightness; right half adjusts media volume.
 *   - Horizontal drag previews seek position live and commits seekTo ONLY on release.
 *   - Two-finger pinch switches between Zoom (crop) and Fit.
 */
@Composable
fun VideoGestureSurface(
    isLocked: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    onSingleTap: () -> Unit,
    onLockedTap: () -> Unit,
    onDoubleTapRewind: () -> Unit,
    onDoubleTapForward: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    onDragStartBrightness: () -> Float,
    onAdjustBrightness: (newFraction: Float) -> Unit,
    onDragStartVolume: () -> Float,
    onAdjustVolume: (newFraction: Float) -> Unit,
    onHorizontalSeekPreview: (targetMs: Long, deltaMs: Long) -> Unit,
    onHorizontalSeekCommit: (targetMs: Long) -> Unit,
    onPinchAspectRatio: (VideoAspectRatioMode) -> Unit,
    onGestureEnded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val latestPositionMs by rememberUpdatedState(currentPositionMs)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnLockedTap by rememberUpdatedState(onLockedTap)
    val latestOnDoubleTapRewind by rememberUpdatedState(onDoubleTapRewind)
    val latestOnDoubleTapForward by rememberUpdatedState(onDoubleTapForward)
    val latestOnDoubleTapCenter by rememberUpdatedState(onDoubleTapCenter)
    val latestOnDragStartBrightness by rememberUpdatedState(onDragStartBrightness)
    val latestOnAdjustBrightness by rememberUpdatedState(onAdjustBrightness)
    val latestOnDragStartVolume by rememberUpdatedState(onDragStartVolume)
    val latestOnAdjustVolume by rememberUpdatedState(onAdjustVolume)
    val latestOnHorizontalSeekPreview by rememberUpdatedState(onHorizontalSeekPreview)
    val latestOnHorizontalSeekCommit by rememberUpdatedState(onHorizontalSeekCommit)
    val latestOnPinchAspectRatio by rememberUpdatedState(onPinchAspectRatio)
    val latestOnGestureEnded by rememberUpdatedState(onGestureEnded)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("video_player_gesture_surface")
            .pointerInput(isLocked) {
                if (isLocked) {
                    detectTapGestures(
                        onTap = { latestOnLockedTap() }
                    )
                } else {
                    detectTapGestures(
                        onTap = { latestOnSingleTap() },
                        onDoubleTap = { offset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            val fractionX = offset.x / width
                            when {
                                fractionX < 0.35f -> latestOnDoubleTapRewind()
                                fractionX > 0.65f -> latestOnDoubleTapForward()
                                else -> latestOnDoubleTapCenter()
                            }
                        }
                    )
                }
            }
            .pointerInput(isLocked) {
                if (isLocked) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop

                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val startX = firstDown.position.x
                    val startY = firstDown.position.y

                    var activeAxis = ActiveDragAxis.NONE
                    var startBrightness = 0.5f
                    var startVolume = 0.5f
                    var seekStartPositionMs = 0L
                    var pendingSeekTargetMs = 0L
                    var cumulativeZoom = 1f
                    var pinchTriggered = false
                    var lastPosition = firstDown.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }

                        if (pressedChanges.isEmpty()) {
                            // All fingers lifted
                            if (activeAxis == ActiveDragAxis.HORIZONTAL_SEEK) {
                                latestOnHorizontalSeekCommit(pendingSeekTargetMs)
                            }
                            if (activeAxis != ActiveDragAxis.NONE) {
                                latestOnGestureEnded()
                            }
                            break
                        }

                        // Multi-touch pinch zoom detection
                        if (pressedChanges.size >= 2) {
                            if (activeAxis != ActiveDragAxis.PINCH_ZOOM) {
                                activeAxis = ActiveDragAxis.PINCH_ZOOM
                                cumulativeZoom = 1f
                                pinchTriggered = false
                            }
                            val zoomChange = event.calculateZoom()
                            if (zoomChange != 1f) {
                                cumulativeZoom *= zoomChange
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                                if (!pinchTriggered) {
                                    when {
                                        cumulativeZoom >= 1.15f -> {
                                            pinchTriggered = true
                                            latestOnPinchAspectRatio(VideoAspectRatioMode.ZOOM)
                                        }
                                        cumulativeZoom <= 0.85f -> {
                                            pinchTriggered = true
                                            latestOnPinchAspectRatio(VideoAspectRatioMode.FIT)
                                        }
                                    }
                                }
                            }
                            continue
                        }

                        // If we were pinching and lifted down to 1 finger, keep waiting until all fingers lift
                        if (activeAxis == ActiveDragAxis.PINCH_ZOOM) {
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                            continue
                        }

                        val primary = pressedChanges.first()
                        val totalDx = primary.position.x - startX
                        val totalDy = primary.position.y - startY

                        if (activeAxis == ActiveDragAxis.NONE) {
                            if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                val surfaceWidth = size.width.toFloat().coerceAtLeast(1f)
                                activeAxis = if (abs(totalDx) > abs(totalDy)) {
                                    seekStartPositionMs = latestPositionMs.coerceAtLeast(0L)
                                    pendingSeekTargetMs = seekStartPositionMs
                                    ActiveDragAxis.HORIZONTAL_SEEK
                                } else if (startX < surfaceWidth / 2f) {
                                    startBrightness = latestOnDragStartBrightness()
                                    ActiveDragAxis.VERTICAL_LEFT_BRIGHTNESS
                                } else {
                                    startVolume = latestOnDragStartVolume()
                                    ActiveDragAxis.VERTICAL_RIGHT_VOLUME
                                }
                            }
                        }

                        if (activeAxis != ActiveDragAxis.NONE) {
                            val surfaceWidth = size.width.toFloat().coerceAtLeast(1f)
                            val surfaceHeight = size.height.toFloat().coerceAtLeast(1f)
                            val verticalSpan = (surfaceHeight * 0.65f).coerceAtLeast(120f)

                            when (activeAxis) {
                                ActiveDragAxis.VERTICAL_LEFT_BRIGHTNESS -> {
                                    val deltaFraction = -totalDy / verticalSpan
                                    val target = (startBrightness + deltaFraction).coerceIn(0.01f, 1f)
                                    latestOnAdjustBrightness(target)
                                    primary.consume()
                                }

                                ActiveDragAxis.VERTICAL_RIGHT_VOLUME -> {
                                    val deltaFraction = -totalDy / verticalSpan
                                    val target = (startVolume + deltaFraction).coerceIn(0f, 1f)
                                    latestOnAdjustVolume(target)
                                    primary.consume()
                                }

                                ActiveDragAxis.HORIZONTAL_SEEK -> {
                                    val duration = latestDurationMs.coerceAtLeast(0L)
                                    val scrubSpanMs = if (duration > 0L) {
                                        minOf(duration, 120_000L).coerceAtLeast(15_000L)
                                    } else {
                                        90_000L
                                    }
                                    val rawDeltaMs = ((totalDx / surfaceWidth) * scrubSpanMs).roundToLong()
                                    val clampedTarget = if (duration > 0L) {
                                        (seekStartPositionMs + rawDeltaMs).coerceIn(0L, duration)
                                    } else {
                                        (seekStartPositionMs + rawDeltaMs).coerceAtLeast(0L)
                                    }
                                    pendingSeekTargetMs = clampedTarget
                                    latestOnHorizontalSeekPreview(
                                        clampedTarget,
                                        clampedTarget - seekStartPositionMs
                                    )
                                    primary.consume()
                                }

                                ActiveDragAxis.NONE,
                                ActiveDragAxis.PINCH_ZOOM -> Unit
                            }
                        }

                        lastPosition = primary.position
                    }
                }
            }
    )
}

@Composable
fun VideoGestureOverlayHud(
    feedback: VideoGestureFeedback?,
    modifier: Modifier = Modifier
) {
    val hudContainerColor = Color.Black.copy(alpha = 0.72f)
    val accentColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = feedback != null,
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            when (val current = feedback) {
                is VideoGestureFeedback.Brightness -> {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(hudContainerColor)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("video_hud_brightness"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Brightness6,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = stringResource(R.string.video_player_brightness_pct, current.percent),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        LinearProgressIndicator(
                            progress = { (current.percent / 100f).coerceIn(0f, 1f) },
                            color = accentColor,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier
                                .width(120.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    }
                }

                is VideoGestureFeedback.Volume -> {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(hudContainerColor)
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("video_hud_volume"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (current.percent == 0) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = stringResource(R.string.video_player_volume_pct, current.percent),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        LinearProgressIndicator(
                            progress = { (current.percent / 100f).coerceIn(0f, 1f) },
                            color = accentColor,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier
                                .width(120.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    }
                }

                is VideoGestureFeedback.Seek -> {
                    val deltaSeconds = (current.deltaMs / 1000L)
                    val deltaSign = if (deltaSeconds >= 0L) "+" else ""
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(hudContainerColor)
                            .padding(horizontal = 22.dp, vertical = 14.dp)
                            .testTag("video_hud_seek_preview"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${formatVideoTimestamp(current.targetMs)} / ${formatVideoTimestamp(current.durationMs)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "${deltaSign}${deltaSeconds}s",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                    }
                }

                is VideoGestureFeedback.DoubleTapRewind -> {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(hudContainerColor)
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                            .testTag("video_hud_rewind"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FastRewind,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "-${current.seconds}s",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                is VideoGestureFeedback.DoubleTapForward -> {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(hudContainerColor)
                            .padding(horizontal = 18.dp, vertical = 12.dp)
                            .testTag("video_hud_forward"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "+${current.seconds}s",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Icon(
                            imageVector = Icons.Rounded.FastForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                is VideoGestureFeedback.PlayPauseToggle -> {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(hudContainerColor)
                            .testTag("video_hud_play_pause"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (current.isPlaying) {
                                Icons.Rounded.PlayArrow
                            } else {
                                Icons.Rounded.Pause
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                is VideoGestureFeedback.StatusBadge -> {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(hudContainerColor)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("video_hud_status_badge")
                    ) {
                        Text(
                            text = current.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                null -> Spacer(modifier = Modifier.size(0.dp))
            }
        }
    }
}
