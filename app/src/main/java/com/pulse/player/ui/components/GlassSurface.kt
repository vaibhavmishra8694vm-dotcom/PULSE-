package com.pulse.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pulse.player.domain.model.BlurIntensity
import com.pulse.player.ui.theme.LocalPulseDarkTheme

val LocalGlassBlurIntensity = compositionLocalOf { BlurIntensity.MEDIUM }

/**
 * Clean flat full-screen background canvas:
 * - Pure pitch black (#000000) in Dark mode, pure crisp white (#FFFFFF) in Light mode.
 * - Zero bluish/teal/violet radial glow circles.
 * - When an explicit album-art dynamic tint color is supplied (NowPlaying),
 *   applies a subtle top-down wash fading cleanly into the flat background.
 */
@Composable
fun AmbientGlassBackground(
    modifier: Modifier = Modifier,
    dynamicGlowColor: Color? = null,
    secondaryGlowColor: Color = Color.Unspecified,
    glowIntensity: Float = 1f
) {
    val isDark = LocalPulseDarkTheme.current
    val backgroundColor = MaterialTheme.colorScheme.background

    if (dynamicGlowColor == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(backgroundColor)
        )
    } else {
        val topAlpha = (if (isDark) 0.24f else 0.12f) * glowIntensity.coerceIn(0.4f, 1.2f)
        val midAlpha = (if (isDark) 0.08f else 0.04f) * glowIntensity.coerceIn(0.4f, 1.2f)
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(backgroundColor)
                .background(
                    brush = Brush.verticalGradient(
                        0.0f to dynamicGlowColor.copy(alpha = topAlpha),
                        0.45f to dynamicGlowColor.copy(alpha = midAlpha),
                        0.85f to Color.Transparent
                    )
                )
        )
    }
}

/**
 * Clean borderless tonal container (replaces legacy bordered glass boxes).
 * Renders flat neutral fills without specular edge lines or heavy boxes.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    containerColor: Color = Color.Unspecified,
    containerAlpha: Float = 1f,
    tintColor: Color? = null,
    accentBorderColor: Color? = null,
    borderWidth: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    enableBackdropBlur: Boolean = false,
    blurRadiusDp: Float = 0f,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = LocalPulseDarkTheme.current
    val resolvedContainerColor = if (containerColor == Color.Unspecified) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        containerColor
    }

    val fillModifier = if (tintColor != null) {
        Modifier.background(
            brush = Brush.verticalGradient(
                colors = listOf(
                    tintColor.copy(alpha = if (isDark) 0.12f else 0.07f),
                    resolvedContainerColor.copy(alpha = containerAlpha.coerceIn(0.75f, 1f))
                )
            ),
            shape = shape
        )
    } else {
        Modifier.background(
            color = resolvedContainerColor.copy(alpha = containerAlpha.coerceIn(0f, 1f)),
            shape = shape
        )
    }

    val borderModifier = if (borderWidth > 0.dp && accentBorderColor != null) {
        Modifier.border(
            border = BorderStroke(borderWidth, accentBorderColor),
            shape = shape
        )
    } else {
        Modifier
    }

    val shadowModifier = if (shadowElevation > 0.dp) {
        Modifier.shadow(
            elevation = shadowElevation,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.08f),
            spotColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.10f)
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowModifier)
            .clip(shape)
            .then(fillModifier)
            .then(borderModifier)
    ) {
        content()
    }
}

/**
 * Clean borderless circular icon button maintaining a 48.dp minimum touch target.
 */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isActive: Boolean = false,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    containerAlpha: Float = 1f,
    size: Dp = 44.dp,
    content: @Composable () -> Unit
) {
    val isDark = LocalPulseDarkTheme.current
    val bgColor by animateColorAsState(
        targetValue = if (isActive) {
            activeColor.copy(alpha = if (isDark) 0.18f else 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = containerAlpha.coerceIn(0f, 1f))
        },
        animationSpec = tween(180),
        label = "flat_icon_bg"
    )
    Box(
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier.fillMaxSize(),
                content = content
            )
        }
    }
}

/**
 * Clean borderless pill chip for filters and quick navigation.
 */
@Composable
fun GlassPillChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable RowScope.() -> Unit
) {
    val isDark = LocalPulseDarkTheme.current
    val baseContainer = MaterialTheme.colorScheme.surfaceContainer
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            accentColor.copy(alpha = if (isDark) 0.22f else 0.14f)
        } else {
            baseContainer
        },
        animationSpec = tween(180),
        label = "flat_pill_tint"
    )

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .clip(CircleShape)
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}
