package com.vgm.player.ui.videos.player

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgm.player.domain.model.formatVideoTimestamp
import com.vgm.player.ui.theme.VgmTextStyles
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val ScrubThumbnailShape = RoundedCornerShape(10.dp)
private val ScrubThumbnailBackdrop = Color(0xFF0E0F12)
private val ScrubPillBackdrop = Color.Black.copy(alpha = 0.84f)
private val ScrubBorderColor = Color.White.copy(alpha = 0.24f)

@Immutable
internal data class ScrubPreviewVisualState(
    val bitmap: Bitmap?,
    val isFrameSupported: Boolean
)

/**
 * Computes compact thumbnail card dimensions from the video's aspect ratio so landscape, square,
 * and portrait videos all stay well-proportioned without crowding landscape controls.
 */
internal fun resolvePreviewCardDimensionsDp(aspectRatio: Float): Pair<Dp, Dp> {
    val safeRatio = aspectRatio.coerceIn(0.75f, 2.0f)
    val maxWidthDp = 156f
    val maxHeightDp = 104f
    val widthFromMaxHeight = maxHeightDp * safeRatio
    return if (widthFromMaxHeight <= maxWidthDp) {
        widthFromMaxHeight.coerceAtLeast(88f).dp to maxHeightDp.dp
    } else {
        maxWidthDp.dp to (maxWidthDp / safeRatio).coerceIn(72f, maxHeightDp).dp
    }
}

/**
 * Resolves the preview bitmap for [targetMs] with instant LRU cache hits, ~80 ms debounce for
 * uncached timestamps, and last-frame retention during active scrubbing to avoid blank flashes.
 */
@Composable
internal fun rememberScrubPreviewState(
    isActive: Boolean,
    targetMs: Long,
    source: ScrubPreviewSource?,
    loader: VideoScrubPreviewLoader?,
    previewWidthDp: Dp,
    previewHeightDp: Dp
): ScrubPreviewVisualState {
    val density = LocalDensity.current
    val decodeWidthPx = remember(previewWidthDp, density) {
        with(density) { (previewWidthDp.toPx() * 1.25f).roundToInt().coerceIn(160, 480) }
    }
    val decodeHeightPx = remember(previewHeightDp, density) {
        with(density) { (previewHeightDp.toPx() * 1.25f).roundToInt().coerceIn(90, 360) }
    }

    val sourceKey = source?.key
    val durationMs = source?.durationMs ?: 0L
    val quantizedMs = quantizeScrubTimestampMs(targetMs = targetMs, durationMs = durationMs)

    var lastDecodedBitmap by remember(sourceKey) { mutableStateOf<Bitmap?>(null) }
    var frameSupported by remember(sourceKey, loader) {
        mutableStateOf(source != null && loader != null && loader.isSourceSupported(source))
    }

    val cachedNow = if (isActive && source != null && loader != null && frameSupported) {
        loader.getCachedFrame(source.key, quantizedMs)
    } else {
        null
    }

    LaunchedEffect(isActive, sourceKey, quantizedMs, loader) {
        if (!isActive || source == null || loader == null) {
            lastDecodedBitmap = null
            return@LaunchedEffect
        }
        val supported = loader.isSourceSupported(source)
        frameSupported = supported
        if (!supported) {
            lastDecodedBitmap = null
            return@LaunchedEffect
        }

        val immediate = loader.getCachedFrame(source.key, quantizedMs)
        if (immediate != null) {
            lastDecodedBitmap = immediate
            return@LaunchedEffect
        }

        delay(SCRUB_PREVIEW_DEBOUNCE_MS)

        val decoded = loader.loadFrame(
            source = source,
            bucketMs = quantizedMs,
            maxWidthPx = decodeWidthPx,
            maxHeightPx = decodeHeightPx
        )
        val stillSupported = loader.isSourceSupported(source)
        frameSupported = stillSupported
        if (decoded != null && !decoded.isRecycled) {
            lastDecodedBitmap = decoded
        } else if (!stillSupported) {
            lastDecodedBitmap = null
        }
    }

    if (!isActive) {
        return ScrubPreviewVisualState(bitmap = null, isFrameSupported = false)
    }

    val effectiveBitmap = (cachedNow ?: lastDecodedBitmap)?.takeUnless { it.isRecycled }
    return ScrubPreviewVisualState(
        bitmap = effectiveBitmap,
        isFrameSupported = frameSupported
    )
}

/**
 * Floating live scrubbing preview card displaying a compact rounded video frame thumbnail (when
 * supported) paired with a crisp live timestamp badge (and optional delta for horizontal gestures).
 */
@Composable
internal fun VideoScrubPreviewCard(
    targetMs: Long,
    durationMs: Long,
    previewState: ScrubPreviewVisualState,
    previewWidthDp: Dp,
    previewHeightDp: Dp,
    primaryColor: Color,
    deltaMs: Long? = null,
    modifier: Modifier = Modifier
) {
    val showThumbnailBox = previewState.isFrameSupported || previewState.bitmap != null

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showThumbnailBox) {
            val bitmap = previewState.bitmap
            Box(
                modifier = Modifier
                    .size(width = previewWidthDp, height = previewHeightDp)
                    .shadow(elevation = 10.dp, shape = ScrubThumbnailShape, clip = false)
                    .clip(ScrubThumbnailShape)
                    .background(ScrubThumbnailBackdrop)
                    .border(width = 1.dp, color = ScrubBorderColor, shape = ScrubThumbnailShape)
                    .testTag("video_player_scrub_preview_thumbnail"),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null && !bitmap.isRecycled) {
                    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.28f),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        val timestampText = if (showThumbnailBox) {
            formatVideoTimestamp(targetMs)
        } else {
            "${formatVideoTimestamp(targetMs)} / ${formatVideoTimestamp(durationMs)}"
        }

        Row(
            modifier = Modifier
                .shadow(elevation = 6.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(ScrubPillBackdrop)
                .border(width = 0.75.dp, color = Color.White.copy(alpha = 0.16f), shape = CircleShape)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = timestampText,
                style = VgmTextStyles.TabularTimer,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1
            )

            if (deltaMs != null) {
                val deltaSeconds = deltaMs / 1_000L
                val deltaSign = if (deltaSeconds >= 0L) "+" else ""
                Text(
                    text = "${deltaSign}${deltaSeconds}s",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryColor,
                    maxLines = 1
                )
            }
        }
    }
}
