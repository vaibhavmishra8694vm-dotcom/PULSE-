package com.example.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.model.BlurIntensity
import com.example.ui.theme.VgmBackgroundDark
import com.example.ui.theme.VgmGlassBase
import com.example.ui.theme.VgmGlassSpecularBottom
import com.example.ui.theme.VgmGlassSpecularTop
import com.example.ui.theme.VgmTealAccent
import com.example.ui.theme.VgmVioletSecondary

val LocalGlassBlurIntensity = compositionLocalOf { BlurIntensity.MEDIUM }

/**
 * Full-screen deep obsidian canvas (#080B12) layered with multi-stop radial ambient glows
 * (electric teal, cyber violet, and optional dynamic album-art tint) so frosted glass cards
 * visually float over rich atmospheric depth.
 */
@Composable
fun AmbientGlassBackground(
    modifier: Modifier = Modifier,
    dynamicGlowColor: Color? = null,
    secondaryGlowColor: Color = VgmVioletSecondary,
    glowIntensity: Float = 1f
) {
    val primaryGlow = dynamicGlowColor ?: VgmTealAccent

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(VgmBackgroundDark)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Top-left / upper radial aura
        val topRadius = maxOf(w, h) * 0.68f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = 0.22f * glowIntensity),
                    primaryGlow.copy(alpha = 0.08f * glowIntensity),
                    Color.Transparent
                ),
                center = Offset(w * 0.16f, h * 0.08f),
                radius = topRadius
            ),
            radius = topRadius,
            center = Offset(w * 0.16f, h * 0.08f)
        )

        // Upper-right / mid cyber violet depth bloom
        val midRadius = maxOf(w, h) * 0.62f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondaryGlowColor.copy(alpha = 0.18f * glowIntensity),
                    secondaryGlowColor.copy(alpha = 0.06f * glowIntensity),
                    Color.Transparent
                ),
                center = Offset(w * 0.88f, h * 0.28f),
                radius = midRadius
            ),
            radius = midRadius,
            center = Offset(w * 0.88f, h * 0.28f)
        )

        // Subtle lower-left anchor glow behind the floating dock / control deck
        val bottomRadius = maxOf(w, h) * 0.56f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primaryGlow.copy(alpha = 0.12f * glowIntensity),
                    secondaryGlowColor.copy(alpha = 0.05f * glowIntensity),
                    Color.Transparent
                ),
                center = Offset(w * 0.35f, h * 0.90f),
                radius = bottomRadius
            ),
            radius = bottomRadius,
            center = Offset(w * 0.35f, h * 0.90f)
        )
    }
}

/**
 * Reusable Frosted Glassmorphism container blending dark translucent glass layers,
 * a 1.dp top-lit specular gradient border, subtle inner glass sheen, and Android 12+
 * RenderEffect blur applied strictly to the backdrop fill layer so child text stays crisp.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = VgmGlassBase,
    containerAlpha: Float = 0.60f,
    tintColor: Color? = null,
    accentBorderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 0.dp,
    enableBackdropBlur: Boolean = false,
    blurRadiusDp: Float = 16f,
    content: @Composable BoxScope.() -> Unit
) {
    val blurIntensity = LocalGlassBlurIntensity.current
    val effectiveAlpha = (containerAlpha * blurIntensity.alphaMultiplier).coerceIn(0.32f, 0.90f)
    val effectiveBlurDp = (blurRadiusDp * blurIntensity.blurScale).coerceAtLeast(2f)

    val borderBrush = if (accentBorderColor != null) {
        Brush.verticalGradient(
            colors = listOf(
                accentBorderColor.copy(alpha = 0.68f),
                accentBorderColor.copy(alpha = 0.18f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                VgmGlassSpecularTop,
                VgmGlassSpecularBottom
            )
        )
    }

    val glassFillBrush = if (tintColor != null) {
        Brush.verticalGradient(
            colors = listOf(
                tintColor.copy(alpha = (effectiveAlpha * 0.36f).coerceIn(0.08f, 0.40f)),
                containerColor.copy(alpha = effectiveAlpha),
                containerColor.copy(alpha = (effectiveAlpha + 0.08f).coerceAtMost(0.88f))
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                containerColor.copy(alpha = (effectiveAlpha * 0.92f).coerceIn(0.35f, 0.82f)),
                containerColor.copy(alpha = (effectiveAlpha + 0.06f).coerceAtMost(0.86f))
            )
        )
    }

    val shadowModifier = if (shadowElevation > 0.dp) {
        Modifier.shadow(
            elevation = shadowElevation,
            shape = shape,
            ambientColor = (accentBorderColor ?: Color.Black).copy(alpha = 0.38f),
            spotColor = (accentBorderColor ?: Color.Black).copy(alpha = 0.55f)
        )
    } else {
        Modifier
    }

    val backdropBlurModifier = if (enableBackdropBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.graphicsLayer {
            val radiusPx = (effectiveBlurDp * density).coerceAtLeast(1f)
            renderEffect = BlurEffect(
                radiusX = radiusPx,
                radiusY = radiusPx,
                edgeTreatment = TileMode.Clamp
            )
        }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(shadowModifier)
            .clip(shape)
            .border(
                border = BorderStroke(borderWidth, borderBrush),
                shape = shape
            )
    ) {
        // Dedicated frost fill layer so blur never blurs foreground text/icons
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(backdropBlurModifier)
                .background(brush = glassFillBrush, shape = shape)
        )

        // Delicate top-edge specular sheen
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.06f),
                        0.32f to Color.Transparent
                    ),
                    shape = shape
                )
        )

        content()
    }
}

/**
 * Circular frosted glass icon button maintaining a 48.dp minimum touch target.
 */
@Composable
fun GlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isActive: Boolean = false,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    containerAlpha: Float = 0.56f,
    size: Dp = 44.dp,
    content: @Composable () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isActive) activeColor.copy(alpha = 0.20f) else VgmGlassBase,
        animationSpec = tween(220),
        label = "glass_icon_bg"
    )
    Box(
        modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassSurface(
            shape = CircleShape,
            containerColor = bgColor,
            containerAlpha = if (isActive) 0.90f else containerAlpha,
            accentBorderColor = if (isActive) activeColor else null,
            modifier = Modifier.size(size)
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
 * Full-pill frosted glass chip for Spotify/GPay-inspired filters and quick-access navigation.
 */
@Composable
fun GlassPillChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable RowScope.() -> Unit
) {
    val containerTint by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.22f) else VgmGlassBase,
        animationSpec = tween(220),
        label = "glass_pill_tint"
    )

    GlassSurface(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        containerColor = if (selected) containerTint else VgmGlassBase,
        containerAlpha = if (selected) 0.85f else 0.54f,
        accentBorderColor = if (selected) accentColor else null,
        borderWidth = if (selected) 1.25.dp else 1.dp
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}
