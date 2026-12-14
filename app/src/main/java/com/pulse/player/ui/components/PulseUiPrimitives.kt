package com.pulse.player.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulse.player.ui.theme.PulseIconSize
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseShapes
import com.pulse.player.ui.theme.PulseSpacing
import com.pulse.player.ui.theme.PulseTheme

/**
 * Adds a subtle 0.97 press-scale animation and standard ripple for cards and primary buttons.
 * Respects system "Remove animations" (LocalReduceMotion).
 */
fun Modifier.pulsePressClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    role: Role? = null,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = PulseTheme.reduceMotion
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reduceMotion) pressedScale else 1f,
        animationSpec = PulseMotion.pressSpring(reduceMotion),
        label = "pulse_press_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            enabled = enabled,
            role = role,
            onClick = onClick
        )
}

/**
 * Quiet clickable modifier for list rows with a very subtle ripple (no heavy flash).
 */
fun Modifier.pulseQuietRowClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val rippleColor = PulseTheme.colors.textPrimary.copy(alpha = 0.08f)
    this.clickable(
        interactionSource = interactionSource,
        indication = ripple(color = rippleColor),
        enabled = enabled,
        onClick = onClick
    )
}

/**
 * Standardized 32 dp filter/navigation pill used across Music and Videos top bars.
 * Unselected: #1A1A1A (or theme pillUnselected) with 70% text.
 * Selected: crisp high-contrast fill with inverted text.
 */
@Composable
fun PulseFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val colors = PulseTheme.colors
    val containerColor = if (selected) colors.pillSelected else colors.pillUnselected
    val contentColor = if (selected) colors.pillSelectedContent else colors.pillUnselectedContent

    Surface(
        shape = PulseShapes.Pill,
        color = containerColor,
        modifier = modifier
            .height(32.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
            .clip(PulseShapes.Pill)
            .pulsePressClickable(pressedScale = 0.96f, role = Role.Tab, onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Clean minimalist section header: 16 sp SemiBold title with optional "See all" text button, no icons.
 */
@Composable
fun PulseSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = PulseTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(
                onClick = onActionClick,
                contentPadding = PaddingValues(horizontal = PulseSpacing.Sm, vertical = PulseSpacing.Xs)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

/**
 * Minimal drag handle for bottom sheets (20 dp top radius sheets).
 */
@Composable
fun PulseSheetDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = PulseSpacing.Md, bottom = PulseSpacing.Sm),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(PulseTheme.colors.textTertiary.copy(alpha = 0.5f))
        )
    }
}

/**
 * Unified empty / permission / error state: one quiet icon, one concise line of text, one primary button.
 */
@Composable
fun PulseQuietEmptyState(
    icon: ImageVector,
    message: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null
) {
    val colors = PulseTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.Xxl, vertical = PulseSpacing.Xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(36.dp)
        )
        Spacer(modifier = Modifier.height(PulseSpacing.Md))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        if (!supportingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(PulseSpacing.Xs))
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(PulseSpacing.Lg))
            Button(
                onClick = onAction,
                shape = PulseShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(horizontal = PulseSpacing.Xl, vertical = PulseSpacing.Md),
                modifier = Modifier
                    .height(PulseIconSize.TouchTarget)
                    .let { if (actionTestTag != null) it.testTag(actionTestTag) else it }
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Subtle tonal skeleton shimmer block for initial library loading states.
 * Falls back to a calm static tonal block when "Remove animations" is active.
 */
@Composable
fun PulseShimmerBox(
    modifier: Modifier = Modifier,
    shape: Shape = PulseShapes.Small
) {
    val colors = PulseTheme.colors
    val reduceMotion = PulseTheme.reduceMotion
    if (reduceMotion) {
        Box(
            modifier = modifier
                .clip(shape)
                .background(colors.shimmerBase)
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "pulse_shimmer")
    val shift by transition.animateFloat(
        initialValue = -200f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_shimmer_shift"
    )
    val brush = Brush.linearGradient(
        colors = listOf(colors.shimmerBase, colors.shimmerHighlight, colors.shimmerBase),
        start = Offset(shift, 0f),
        end = Offset(shift + 220f, 120f)
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush)
    )
}

/**
 * Minimalist loading skeleton list matching the 56 dp song row geometry (zero layout jump).
 */
@Composable
fun PulseSongListSkeleton(
    rowCount: Int = 8,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PulseSpacing.ScreenHorizontal, vertical = PulseSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(PulseSpacing.Md)
    ) {
        repeat(rowCount) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulseShimmerBox(
                    modifier = Modifier.size(56.dp),
                    shape = PulseShapes.Small
                )
                Spacer(modifier = Modifier.width(PulseSpacing.Md))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(PulseSpacing.Sm)
                ) {
                    PulseShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(14.dp),
                        shape = PulseShapes.Small
                    )
                    PulseShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(0.38f)
                            .height(11.dp),
                        shape = PulseShapes.Small
                    )
                }
                Spacer(modifier = Modifier.width(PulseSpacing.Md))
                PulseShimmerBox(
                    modifier = Modifier
                        .width(34.dp)
                        .height(11.dp),
                    shape = PulseShapes.Small
                )
            }
        }
    }
}
