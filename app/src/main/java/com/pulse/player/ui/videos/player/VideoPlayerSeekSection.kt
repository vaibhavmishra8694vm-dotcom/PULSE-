package com.pulse.player.ui.videos.player

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pulse.player.R
import com.pulse.player.domain.model.AbRepeatState
import com.pulse.player.domain.model.formatVideoTimestamp
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseTextStyles
import com.pulse.player.ui.theme.PulseTheme
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal val VideoControlTextShadow = Shadow(
    color = Color.Black.copy(alpha = 0.72f),
    offset = Offset(0f, 1.5f),
    blurRadius = 4f
)

/**
 * Maps a horizontal touch X coordinate on the seek track to a clamped media timestamp in ms,
 * aligned with the rendered track span `[thumbRadiusPx, trackWidthPx - thumbRadiusPx]`.
 */
internal fun computeSeekPositionMsForX(
    xPx: Float,
    trackWidthPx: Float,
    thumbRadiusPx: Float,
    durationMs: Long
): Long {
    if (durationMs <= 0L || trackWidthPx <= 0f) return 0L
    val clampedRadius = thumbRadiusPx.coerceAtLeast(0f).coerceAtMost(trackWidthPx / 2f)
    val startX = clampedRadius
    val endX = (trackWidthPx - clampedRadius).coerceAtLeast(startX)
    val span = endX - startX
    val ratio = if (span > 0f) {
        ((xPx - startX) / span).coerceIn(0f, 1f)
    } else {
        (xPx / trackWidthPx).coerceIn(0f, 1f)
    }
    return (ratio * durationMs).roundToLong().coerceIn(0L, durationMs)
}

@Composable
internal fun ShadowedVideoIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Box(contentAlignment = Alignment.Center) {
        Icon(
            imageVector = imageVector,
            contentDescription = null,
            tint = Color.Black.copy(alpha = 0.55f),
            modifier = modifier.offset(y = 1.dp)
        )
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier
        )
    }
}

@Composable
internal fun VideoPlayerTextControlButton(
    label: String,
    isHighlighted: Boolean,
    primaryColor: Color,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val contentColor = if (isHighlighted) primaryColor else Color.White
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = PulseIconSize.TouchTarget, minHeight = PulseIconSize.TouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        if (leadingIcon != null) {
            ShadowedVideoIcon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(shadow = VideoControlTextShadow),
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
internal fun VideoPlayerSeekSection(
    isLiveStream: Boolean,
    positionMsProvider: () -> Long,
    durationMsProvider: () -> Long,
    abRepeatState: AbRepeatState,
    primaryColor: Color,
    onSeekBarDragActive: (Boolean) -> Unit,
    onSeekToCommit: (Long) -> Unit,
    onUserInteraction: () -> Unit,
    scrubPreviewSource: ScrubPreviewSource? = null,
    scrubPreviewLoader: VideoScrubPreviewLoader? = null
) {
    val reduceMotion = PulseTheme.reduceMotion
    val view = LocalView.current
    val density = LocalDensity.current

    if (isLiveStream) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(PulseTheme.colors.destructive)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("video_player_live_chip"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
                Text(
                    text = stringResource(R.string.videos_player_live_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(primaryColor.copy(alpha = 0.72f))
            )
        }
        return
    }

    var isDraggingSeekBar by remember(scrubPreviewSource?.key) { mutableStateOf(false) }
    var seekDragPositionMs by remember(scrubPreviewSource?.key) { mutableLongStateOf(0L) }
    var containerWidthPx by remember { mutableFloatStateOf(0f) }
    var trackLeftInRowPx by remember { mutableFloatStateOf(0f) }
    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    val durationMs = durationMsProvider()
    val positionMs = positionMsProvider()
    val safeDuration = durationMs.coerceAtLeast(1L)
    val displayedPositionMs = if (isDraggingSeekBar) {
        seekDragPositionMs
    } else {
        positionMs.coerceIn(0L, safeDuration)
    }
    val fraction = (displayedPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    val latestSafeDuration by rememberUpdatedState(safeDuration)
    val latestOnSeekBarDragActive by rememberUpdatedState(onSeekBarDragActive)
    val latestOnSeekToCommit by rememberUpdatedState(onSeekToCommit)
    val latestOnUserInteraction by rememberUpdatedState(onUserInteraction)
    val dragThumbRadiusPx = remember(density) { with(density) { 8.dp.toPx() } }

    DisposableEffect(Unit) {
        onDispose {
            if (isDraggingSeekBar) {
                latestOnSeekBarDragActive(false)
            }
        }
    }

    val previewAspectRatio = resolvePreviewAspectRatio(
        videoWidth = scrubPreviewSource?.videoWidth ?: 0,
        videoHeight = scrubPreviewSource?.videoHeight ?: 0
    )
    val (previewWidthDp, previewHeightDp) = remember(previewAspectRatio) {
        resolvePreviewCardDimensionsDp(previewAspectRatio)
    }
    val defaultCardWidthPx = with(density) { previewWidthDp.toPx() }
    var measuredCardWidthPx by remember(previewWidthDp) { mutableFloatStateOf(defaultCardWidthPx) }

    val previewState = rememberScrubPreviewState(
        isActive = isDraggingSeekBar,
        targetMs = seekDragPositionMs,
        source = scrubPreviewSource,
        loader = scrubPreviewLoader,
        previewWidthDp = previewWidthDp,
        previewHeightDp = previewHeightDp
    )

    val thumbRadius by animateDpAsState(
        targetValue = if (isDraggingSeekBar) 8.dp else 5.dp,
        animationSpec = PulseMotion.fastTween(reduceMotion),
        label = "video_seek_thumb"
    )
    val trackHeight by animateDpAsState(
        targetValue = if (isDraggingSeekBar) 4.dp else 3.dp,
        animationSpec = PulseMotion.fastTween(reduceMotion),
        label = "video_seek_track"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged { containerWidthPx = it.width.toFloat() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isDraggingSeekBar) {
            val radiusPx = with(density) { thumbRadius.toPx() }
            val startX = radiusPx
            val endX = (trackWidthPx - radiusPx).coerceAtLeast(startX)
            val span = (endX - startX).coerceAtLeast(1f)
            val thumbCenterInContainerPx = trackLeftInRowPx + startX + span * fraction
            val edgePaddingPx = with(density) { 4.dp.toPx() }
            val effectiveCardWidthPx = measuredCardWidthPx.takeIf { it > 0f } ?: defaultCardWidthPx
            val clampedOffsetXPx = computeClampedPreviewOffsetPx(
                thumbCenterXPx = thumbCenterInContainerPx,
                cardWidthPx = effectiveCardWidthPx,
                containerWidthPx = containerWidthPx,
                edgePaddingPx = edgePaddingPx
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.BottomStart
            ) {
                VideoScrubPreviewCard(
                    targetMs = seekDragPositionMs,
                    durationMs = durationMs,
                    previewState = previewState,
                    previewWidthDp = previewWidthDp,
                    previewHeightDp = previewHeightDp,
                    primaryColor = primaryColor,
                    modifier = Modifier
                        .offset { IntOffset(x = clampedOffsetXPx.roundToInt(), y = 0) }
                        .onSizeChanged { measuredCardWidthPx = it.width.toFloat() }
                        .testTag("video_player_seek_bubble")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = formatVideoTimestamp(displayedPositionMs),
                style = PulseTextStyles.TabularTimer.copy(shadow = VideoControlTextShadow),
                color = if (isDraggingSeekBar) primaryColor else Color.White,
                modifier = Modifier.testTag("video_player_current_time")
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .onGloballyPositioned { coords ->
                        trackLeftInRowPx = coords.positionInParent().x
                        trackWidthPx = coords.size.width.toFloat().coerceAtLeast(1f)
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val startPos = computeSeekPositionMsForX(
                                xPx = down.position.x,
                                trackWidthPx = trackWidthPx,
                                thumbRadiusPx = dragThumbRadiusPx,
                                durationMs = latestSafeDuration
                            )
                            var currentDragPos = startPos
                            var committedByRelease = false
                            isDraggingSeekBar = true
                            seekDragPositionMs = startPos
                            latestOnSeekBarDragActive(true)
                            latestOnUserInteraction()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (change.changedToUpIgnoreConsumed()) {
                                        currentDragPos = computeSeekPositionMsForX(
                                            xPx = change.position.x,
                                            trackWidthPx = trackWidthPx,
                                            thumbRadiusPx = dragThumbRadiusPx,
                                            durationMs = latestSafeDuration
                                        )
                                        seekDragPositionMs = currentDragPos
                                        change.consume()
                                        committedByRelease = true
                                        break
                                    }
                                    if (!change.pressed) {
                                        break
                                    }
                                    currentDragPos = computeSeekPositionMsForX(
                                        xPx = change.position.x,
                                        trackWidthPx = trackWidthPx,
                                        thumbRadiusPx = dragThumbRadiusPx,
                                        durationMs = latestSafeDuration
                                    )
                                    seekDragPositionMs = currentDragPos
                                    change.consume()
                                    latestOnUserInteraction()
                                }
                            } finally {
                                isDraggingSeekBar = false
                                latestOnSeekBarDragActive(false)
                                if (committedByRelease) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    latestOnSeekToCommit(currentDragPos)
                                    latestOnUserInteraction()
                                }
                            }
                        }
                    }
                    .semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = displayedPositionMs.toFloat(),
                            range = 0f..safeDuration.toFloat()
                        )
                        setProgress { target ->
                            val clamped = target.roundToLong().coerceIn(0L, safeDuration)
                            onSeekToCommit(clamped)
                            true
                        }
                    }
                    .testTag("video_player_seek_slider"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .let { if (durationMs > 0L && abRepeatState.hasPointA) it.testTag("video_player_seek_markers") else it }
                ) {
                    val centerY = size.height / 2f
                    val strokePx = trackHeight.toPx()
                    val radiusPx = thumbRadius.toPx()
                    val startX = radiusPx
                    val endX = (size.width - radiusPx).coerceAtLeast(startX)
                    val span = (endX - startX).coerceAtLeast(1f)
                    val activeX = startX + span * fraction

                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(startX, centerY),
                        end = Offset(endX, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = primaryColor,
                        start = Offset(startX, centerY),
                        end = Offset(activeX, centerY),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )

                    if (durationMs > 0L && abRepeatState.hasPointA) {
                        val pointA = abRepeatState.pointAMs
                        val pointB = abRepeatState.pointBMs
                        if (pointA != null) {
                            val ax = startX + span * (pointA.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            if (pointB != null && pointB > pointA) {
                                val bx = startX + span * (pointB.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                drawLine(
                                    color = primaryColor,
                                    start = Offset(ax, centerY),
                                    end = Offset(bx, centerY),
                                    strokeWidth = 5.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = primaryColor,
                                    start = Offset(bx, centerY - 8.dp.toPx()),
                                    end = Offset(bx, centerY + 8.dp.toPx()),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                            drawLine(
                                color = primaryColor,
                                start = Offset(ax, centerY - 8.dp.toPx()),
                                end = Offset(ax, centerY + 8.dp.toPx()),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    drawCircle(
                        color = Color.White,
                        radius = radiusPx,
                        center = Offset(activeX, centerY)
                    )
                }
            }

            Text(
                text = formatVideoTimestamp(durationMs),
                style = PulseTextStyles.TabularTimer.copy(shadow = VideoControlTextShadow),
                color = Color.White,
                modifier = Modifier.testTag("video_player_total_time")
            )
        }
    }
}
