package com.pulse.player.ui.videos.player

import android.os.SystemClock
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.LongPressSeekDirection
import com.pulse.player.domain.model.VideoAspectRatioMode
import com.pulse.player.domain.model.formatVideoSpeed
import com.pulse.player.ui.theme.PulsePrimaryDark
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToLong

sealed interface VideoGestureFeedback {
    data class Brightness(val percent: Int) : VideoGestureFeedback
    data class Volume(val percent: Int) : VideoGestureFeedback
    data class Seek(val targetMs: Long, val durationMs: Long, val deltaMs: Long) : VideoGestureFeedback
    data class DoubleTapRewind(val seconds: Int = 10) : VideoGestureFeedback
    data class DoubleTapForward(val seconds: Int = 10) : VideoGestureFeedback
    data class PlayPauseToggle(val isPlaying: Boolean) : VideoGestureFeedback
    data class StatusBadge(val label: String) : VideoGestureFeedback
    data class LongPressFastForward(val speed: Float) : VideoGestureFeedback
    data class LongPressRewind(val speed: Float) : VideoGestureFeedback
}

private enum class ActiveGestureMode {
    NONE,
    LONG_PRESS,
    HORIZONTAL_SEEK,
    VERTICAL_LEFT_BRIGHTNESS,
    VERTICAL_RIGHT_VOLUME,
    PINCH_ZOOM
}

/**
 * Full-screen unified gesture capture layer above the video surface.
 *
 * - Locked mode: absorbs all drags/pinches/double-taps/long-presses and only forwards single taps
 *   to reveal the single unlock button.
 * - Unlocked mode:
 *   - Single tap toggles controls.
 *   - Double tap left (< 35%) rewinds; right (> 65%) forwards; center toggles play/pause.
 *   - Long press & hold left half (< 50%) steps rewind until release; right half (>= 50%) fast-forwards until release.
 *     Once a long press starts, all other gestures are cancelled until release.
 *   - Vertical drag left half adjusts window brightness; right half adjusts media volume.
 *   - Horizontal drag previews seek position live and commits seekTo ONLY on release.
 *   - Two-finger pinch switches between Zoom (crop) and Fit.
 */
@Composable
fun VideoGestureSurface(
    isLocked: Boolean,
    isSeekEnabled: Boolean = true,
    currentPositionMsProvider: () -> Long,
    durationMsProvider: () -> Long,
    onSingleTap: () -> Unit,
    onLockedTap: () -> Unit,
    onDoubleTapRewind: () -> Unit,
    onDoubleTapForward: () -> Unit,
    onDoubleTapCenter: () -> Unit,
    onLongPressStart: (LongPressSeekDirection) -> Unit,
    onLongPressEnd: () -> Unit,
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
    val latestIsSeekEnabled by rememberUpdatedState(isSeekEnabled)
    val latestPositionMsProvider by rememberUpdatedState(currentPositionMsProvider)
    val latestDurationMsProvider by rememberUpdatedState(durationMsProvider)
    val latestOnSingleTap by rememberUpdatedState(onSingleTap)
    val latestOnLockedTap by rememberUpdatedState(onLockedTap)
    val latestOnDoubleTapRewind by rememberUpdatedState(onDoubleTapRewind)
    val latestOnDoubleTapForward by rememberUpdatedState(onDoubleTapForward)
    val latestOnDoubleTapCenter by rememberUpdatedState(onDoubleTapCenter)
    val latestOnLongPressStart by rememberUpdatedState(onLongPressStart)
    val latestOnLongPressEnd by rememberUpdatedState(onLongPressEnd)
    val latestOnDragStartBrightness by rememberUpdatedState(onDragStartBrightness)
    val latestOnAdjustBrightness by rememberUpdatedState(onAdjustBrightness)
    val latestOnDragStartVolume by rememberUpdatedState(onDragStartVolume)
    val latestOnAdjustVolume by rememberUpdatedState(onAdjustVolume)
    val latestOnHorizontalSeekPreview by rememberUpdatedState(onHorizontalSeekPreview)
    val latestOnHorizontalSeekCommit by rememberUpdatedState(onHorizontalSeekCommit)
    val latestOnPinchAspectRatio by rememberUpdatedState(onPinchAspectRatio)
    val latestOnGestureEnded by rememberUpdatedState(onGestureEnded)

    val doubleTapSlopPx = with(LocalDensity.current) { 100.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("video_player_gesture_surface")
            .pointerInput(isLocked) {
                if (isLocked) {
                    detectTapGestures(
                        onTap = { latestOnLockedTap() }
                    )
                    return@pointerInput
                }

                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis

                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val startPos = firstDown.position
                    val startX = startPos.x
                    val startY = startPos.y
                    val longPressDeadlineMs = SystemClock.uptimeMillis() + longPressTimeoutMs

                    var activeMode = ActiveGestureMode.NONE
                    var longPressActive = false
                    var liftedCleanlyForTap = false
                    var startBrightness = 0.5f
                    var startVolume = 0.5f
                    var seekStartPositionMs = 0L
                    var pendingSeekTargetMs = 0L
                    var cumulativeZoom = 1f
                    var pinchTriggered = false

                    try {
                        while (true) {
                            val event = if (activeMode == ActiveGestureMode.NONE && latestIsSeekEnabled) {
                                val remainingMs = (longPressDeadlineMs - SystemClock.uptimeMillis()).coerceAtLeast(1L)
                                val timedEvent = withTimeoutOrNull(remainingMs) {
                                    awaitPointerEvent()
                                }
                                if (timedEvent == null) {
                                    // Long-press threshold reached without movement or lift
                                    activeMode = ActiveGestureMode.LONG_PRESS
                                    longPressActive = true
                                    val surfaceWidth = size.width.toFloat().coerceAtLeast(1f)
                                    val direction = if (startX < surfaceWidth / 2f) {
                                        LongPressSeekDirection.REWIND
                                    } else {
                                        LongPressSeekDirection.FAST_FORWARD
                                    }
                                    latestOnLongPressStart(direction)
                                    continue
                                }
                                timedEvent
                            } else {
                                awaitPointerEvent()
                            }

                            val pressedChanges = event.changes.filter { it.pressed }

                            if (pressedChanges.isEmpty()) {
                                // All fingers lifted
                                when (activeMode) {
                                    ActiveGestureMode.LONG_PRESS -> {
                                        if (longPressActive) {
                                            longPressActive = false
                                            latestOnLongPressEnd()
                                        }
                                    }
                                    ActiveGestureMode.HORIZONTAL_SEEK -> {
                                        latestOnHorizontalSeekCommit(pendingSeekTargetMs)
                                        latestOnGestureEnded()
                                    }
                                    ActiveGestureMode.VERTICAL_LEFT_BRIGHTNESS,
                                    ActiveGestureMode.VERTICAL_RIGHT_VOLUME,
                                    ActiveGestureMode.PINCH_ZOOM -> {
                                        latestOnGestureEnded()
                                    }
                                    ActiveGestureMode.NONE -> {
                                        liftedCleanlyForTap = true
                                    }
                                }
                                break
                            }

                            // Once long press has started, cancel/consume all other gestures until finger release
                            if (activeMode == ActiveGestureMode.LONG_PRESS) {
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            // Multi-touch pinch zoom detection
                            if (pressedChanges.size >= 2) {
                                if (activeMode != ActiveGestureMode.PINCH_ZOOM) {
                                    activeMode = ActiveGestureMode.PINCH_ZOOM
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
                            if (activeMode == ActiveGestureMode.PINCH_ZOOM) {
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                                continue
                            }

                            val primary = pressedChanges.first()
                            val totalDx = primary.position.x - startX
                            val totalDy = primary.position.y - startY

                            if (activeMode == ActiveGestureMode.NONE) {
                                if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                    val surfaceWidth = size.width.toFloat().coerceAtLeast(1f)
                                    activeMode = if (abs(totalDx) > abs(totalDy)) {
                                        if (latestIsSeekEnabled) {
                                            seekStartPositionMs = latestPositionMsProvider().coerceAtLeast(0L)
                                            pendingSeekTargetMs = seekStartPositionMs
                                            ActiveGestureMode.HORIZONTAL_SEEK
                                        } else {
                                            ActiveGestureMode.NONE
                                        }
                                    } else if (startX < surfaceWidth / 2f) {
                                        startBrightness = latestOnDragStartBrightness()
                                        ActiveGestureMode.VERTICAL_LEFT_BRIGHTNESS
                                    } else {
                                        startVolume = latestOnDragStartVolume()
                                        ActiveGestureMode.VERTICAL_RIGHT_VOLUME
                                    }
                                } else if (latestIsSeekEnabled && SystemClock.uptimeMillis() >= longPressDeadlineMs) {
                                    activeMode = ActiveGestureMode.LONG_PRESS
                                    longPressActive = true
                                    val surfaceWidth = size.width.toFloat().coerceAtLeast(1f)
                                    val direction = if (startX < surfaceWidth / 2f) {
                                        LongPressSeekDirection.REWIND
                                    } else {
                                        LongPressSeekDirection.FAST_FORWARD
                                    }
                                    primary.consume()
                                    latestOnLongPressStart(direction)
                                    continue
                                }
                            }

                            if (activeMode != ActiveGestureMode.NONE) {
                                val surfaceWidth = size.width.toFloat().coerceAtLeast(1f)
                                val surfaceHeight = size.height.toFloat().coerceAtLeast(1f)
                                val verticalSpan = (surfaceHeight * 0.65f).coerceAtLeast(120f)

                                when (activeMode) {
                                    ActiveGestureMode.VERTICAL_LEFT_BRIGHTNESS -> {
                                        val deltaFraction = -totalDy / verticalSpan
                                        val target = (startBrightness + deltaFraction).coerceIn(0.01f, 1f)
                                        latestOnAdjustBrightness(target)
                                        primary.consume()
                                    }

                                    ActiveGestureMode.VERTICAL_RIGHT_VOLUME -> {
                                        val deltaFraction = -totalDy / verticalSpan
                                        val target = (startVolume + deltaFraction).coerceIn(0f, 1f)
                                        latestOnAdjustVolume(target)
                                        primary.consume()
                                    }

                                    ActiveGestureMode.HORIZONTAL_SEEK -> {
                                        val duration = latestDurationMsProvider().coerceAtLeast(0L)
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

                                    ActiveGestureMode.NONE,
                                    ActiveGestureMode.LONG_PRESS,
                                    ActiveGestureMode.PINCH_ZOOM -> Unit
                                }
                            }
                        }

                        // Handle single-tap vs double-tap cleanly after a short clean tap release
                        if (liftedCleanlyForTap) {
                            val secondDown = withTimeoutOrNull(doubleTapTimeoutMs) {
                                awaitFirstDown(requireUnconsumed = false)
                            }
                            if (secondDown == null) {
                                latestOnSingleTap()
                            } else {
                                val distance = hypot(
                                    (secondDown.position.x - startPos.x).toDouble(),
                                    (secondDown.position.y - startPos.y).toDouble()
                                ).toFloat()
                                val secondTapValid = distance <= doubleTapSlopPx
                                val secondTapDeadlineMs = SystemClock.uptimeMillis() + longPressTimeoutMs
                                var secondMoved = false
                                var secondLongPressed = false

                                while (true) {
                                    val remaining = (secondTapDeadlineMs - SystemClock.uptimeMillis()).coerceAtLeast(1L)
                                    val ev = if (!secondMoved && !secondLongPressed) {
                                        withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                    } else {
                                        awaitPointerEvent()
                                    }

                                    if (ev == null) {
                                        // User tapped once then immediately held a long press on the second touch
                                        secondLongPressed = true
                                        longPressActive = true
                                        val surfaceWidth = size.width.toFloat().coerceAtLeast(1f)
                                        val dir = if (secondDown.position.x < surfaceWidth / 2f) {
                                            LongPressSeekDirection.REWIND
                                        } else {
                                            LongPressSeekDirection.FAST_FORWARD
                                        }
                                        latestOnLongPressStart(dir)
                                        continue
                                    }

                                    val stillDown = ev.changes.filter { it.pressed }
                                    if (stillDown.isEmpty()) {
                                        if (secondLongPressed) {
                                            if (longPressActive) {
                                                longPressActive = false
                                                latestOnLongPressEnd()
                                            }
                                        } else if (secondTapValid && !secondMoved) {
                                            val width = size.width.toFloat().coerceAtLeast(1f)
                                            val fractionX = secondDown.position.x / width
                                            when {
                                                fractionX < 0.35f -> latestOnDoubleTapRewind()
                                                fractionX > 0.65f -> latestOnDoubleTapForward()
                                                else -> latestOnDoubleTapCenter()
                                            }
                                        } else if (!secondMoved) {
                                            latestOnSingleTap()
                                        }
                                        break
                                    }

                                    if (secondLongPressed) {
                                        ev.changes.forEach { it.consume() }
                                        continue
                                    }

                                    val p = stillDown.first()
                                    if (abs(p.position.x - secondDown.position.x) > touchSlop ||
                                        abs(p.position.y - secondDown.position.y) > touchSlop
                                    ) {
                                        secondMoved = true
                                    }
                                }
                            }
                        }
                    } finally {
                        if (longPressActive) {
                            latestOnLongPressEnd()
                        }
                    }
                }
            }
    )
}

@Composable
fun VideoGestureOverlayHud(
    feedback: VideoGestureFeedback?,
    modifier: Modifier = Modifier,
    scrubPreviewSource: ScrubPreviewSource? = null,
    scrubPreviewLoader: VideoScrubPreviewLoader? = null
) {
    val hudContainerColor = Color.Black.copy(alpha = 0.76f)
    val accentColor = PulsePrimaryDark
    val activeSeekFeedback = feedback as? VideoGestureFeedback.Seek
    val nonSeekFeedback = feedback?.takeUnless { it is VideoGestureFeedback.Seek }

    val previewAspectRatio = resolvePreviewAspectRatio(
        videoWidth = scrubPreviewSource?.videoWidth ?: 0,
        videoHeight = scrubPreviewSource?.videoHeight ?: 0
    )
    val (previewWidthDp, previewHeightDp) = remember(previewAspectRatio) {
        resolvePreviewCardDimensionsDp(previewAspectRatio)
    }
    val seekPreviewState = rememberScrubPreviewState(
        isActive = activeSeekFeedback != null,
        targetMs = activeSeekFeedback?.targetMs ?: 0L,
        source = scrubPreviewSource,
        loader = scrubPreviewLoader,
        previewWidthDp = previewWidthDp,
        previewHeightDp = previewHeightDp
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (activeSeekFeedback != null) {
            VideoScrubPreviewCard(
                targetMs = activeSeekFeedback.targetMs,
                durationMs = activeSeekFeedback.durationMs,
                previewState = seekPreviewState,
                previewWidthDp = previewWidthDp,
                previewHeightDp = previewHeightDp,
                primaryColor = accentColor,
                deltaMs = activeSeekFeedback.deltaMs,
                modifier = Modifier.testTag("video_hud_seek_preview")
            )
        }

        AnimatedVisibility(
            visible = nonSeekFeedback != null,
            enter = fadeIn(animationSpec = tween(100)),
            exit = fadeOut(animationSpec = tween(140))
        ) {
            when (val current = nonSeekFeedback) {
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

                is VideoGestureFeedback.Seek -> Spacer(modifier = Modifier.size(0.dp))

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

                is VideoGestureFeedback.LongPressFastForward -> {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(hudContainerColor)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("video_hud_long_press_ff")
                    ) {
                        Text(
                            text = "${formatVideoSpeed(current.speed)} ▶▶",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                is VideoGestureFeedback.LongPressRewind -> {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(hudContainerColor)
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("video_hud_long_press_rw")
                    ) {
                        Text(
                            text = "◀◀ ${formatVideoSpeed(current.speed)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                null -> Spacer(modifier = Modifier.size(0.dp))
            }
        }
    }
}
