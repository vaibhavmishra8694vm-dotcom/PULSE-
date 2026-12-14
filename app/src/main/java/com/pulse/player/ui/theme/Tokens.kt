package com.pulse.player.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Spacing scale strictly following the 4/8 dp design grid.
 */
object PulseSpacing {
    val Xs: Dp = 4.dp
    val Sm: Dp = 8.dp
    val Md: Dp = 12.dp
    val Lg: Dp = 16.dp
    val Xl: Dp = 24.dp
    val Xxl: Dp = 32.dp
    val ScreenHorizontal: Dp = 16.dp
}

/**
 * Icon sizing and minimum interactive touch target grid.
 */
object PulseIconSize {
    val Compact: Dp = 18.dp
    val Small: Dp = 20.dp
    val Standard: Dp = 24.dp
    val Large: Dp = 28.dp
    val TouchTarget: Dp = 48.dp
}

/**
 * Corner radii & shapes across the application.
 */
object PulseShapes {
    val Small = RoundedCornerShape(8.dp)
    val Medium = RoundedCornerShape(12.dp)
    val Dialog = RoundedCornerShape(16.dp)
    val Large = RoundedCornerShape(20.dp)
    val SheetTop = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val Pill = CircleShape

    val MaterialShapes = Shapes(
        extraSmall = Small,
        small = Small,
        medium = Medium,
        large = Large,
        extraLarge = Large
    )
}

/**
 * Flat tonal elevation system — no drop shadows or hard borders.
 */
object PulseElevation {
    val None: Dp = 0.dp
}

/**
 * Motion durations, easing curves, and spring physics.
 * All transitions stay <= 300 ms and collapse cleanly when system animations are disabled.
 */
object PulseMotion {
    const val FastMs: Int = 120
    const val StandardMs: Int = 200
    const val SlowMs: Int = 300

    val StandardEasing: Easing = FastOutSlowInEasing
    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    fun <T> fastTween(reduceMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = FastMs, easing = StandardEasing)

    fun <T> standardTween(reduceMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = StandardMs, easing = StandardEasing)

    fun <T> slowTween(reduceMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else tween(durationMillis = SlowMs, easing = EmphasizedDecelerate)

    fun <T> sheetSpring(reduceMotion: Boolean = false): FiniteAnimationSpec<T> =
        if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        )

    fun <T> pressSpring(reduceMotion: Boolean = false): SpringSpec<T> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = if (reduceMotion) Spring.StiffnessHigh else Spring.StiffnessMediumLow
        )

    fun duration(defaultMs: Int, reduceMotion: Boolean): Int =
        if (reduceMotion) 0 else defaultMs
}

/**
 * Reads Android's system "Remove animations" setting (ANIMATOR_DURATION_SCALE == 0f).
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * Semantic extended color tokens shared across all themes (Black, Dark Gray, Light).
 */
@Immutable
data class PulseExtendedColors(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val quickCardSurface: Color,
    val pillUnselected: Color,
    val pillUnselectedContent: Color,
    val pillSelected: Color,
    val pillSelectedContent: Color,
    val outlineSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val destructive: Color,
    val snackbarBackground: Color,
    val snackbarContent: Color,
    val videoScrim: Color,
    val badgeOverlay: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
    val isDark: Boolean
)

/**
 * Pure color math & WCAG 2.1 contrast helpers (JVM-testable without Android dependencies).
 */
object PulseColorUtils {

    /**
     * Computes WCAG 2.1 relative luminance in [0.0, 1.0].
     */
    fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble().coerceIn(0.0, 1.0)
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linearize(color.red)
        val g = linearize(color.green)
        val b = linearize(color.blue)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    /**
     * Composites a potentially translucent [foreground] over an opaque [background].
     */
    fun compositeOver(foreground: Color, background: Color): Color {
        val alpha = foreground.alpha.coerceIn(0f, 1f)
        val inv = 1f - alpha
        return Color(
            red = (foreground.red * alpha + background.red * inv).coerceIn(0f, 1f),
            green = (foreground.green * alpha + background.green * inv).coerceIn(0f, 1f),
            blue = (foreground.blue * alpha + background.blue * inv).coerceIn(0f, 1f),
            alpha = 1f
        )
    }

    /**
     * WCAG 2.1 contrast ratio in [1.0, 21.0]. Automatically handles alpha-blended foregrounds.
     */
    fun contrastRatio(foreground: Color, background: Color): Float {
        val effectiveFg = if (foreground.alpha < 1f) {
            compositeOver(foreground, background)
        } else {
            foreground
        }
        val l1 = relativeLuminance(effectiveFg)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return ((lighter + 0.05) / (darker + 0.05)).toFloat()
    }

    /**
     * Checks WCAG AA contrast compliance (4.5:1 for normal body text, 3.0:1 for large text).
     */
    fun meetsWcagAA(
        foreground: Color,
        background: Color,
        isLargeText: Boolean = false
    ): Boolean {
        val threshold = if (isLargeText) 3.0f else 4.5f
        return contrastRatio(foreground, background) >= threshold
    }

    /**
     * Converts an sRGB [Color] to HSL `(hue in 0..360, saturation in 0..1, lightness in 0..1)`.
     */
    fun rgbToHsl(color: Color): FloatArray {
        val r = color.red.coerceIn(0f, 1f)
        val g = color.green.coerceIn(0f, 1f)
        val b = color.blue.coerceIn(0f, 1f)
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        val s = if (delta == 0f) {
            0f
        } else {
            (delta / (1f - abs(2f * l - 1f))).coerceIn(0f, 1f)
        }
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return floatArrayOf(h, s, l)
    }

    /**
     * Converts HSL `(hue in 0..360, saturation in 0..1, lightness in 0..1)` back to sRGB [Color].
     */
    fun hslToRgb(hue: Float, saturation: Float, lightness: Float, alpha: Float = 1f): Color {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = alpha.coerceIn(0f, 1f)
        )
    }

    /**
     * Produces a refined, low-saturation darkened tint from an album art's dominant color
     * suitable for the mini-player surface or Now Playing backdrop gradient while guaranteeing
     * high readability for crisp white foreground text (>= 4.5:1 contrast).
     */
    fun darkenAndDesaturateForPlayer(
        source: Color,
        targetLightness: Float = 0.16f,
        maxSaturation: Float = 0.40f
    ): Color {
        val hsl = rgbToHsl(source)
        val tonedSaturation = min(hsl[1] * 0.65f, maxSaturation).coerceIn(0f, maxSaturation)
        val tonedLightness = min(hsl[2], targetLightness).coerceIn(0.08f, targetLightness)
        return hslToRgb(hsl[0], tonedSaturation, tonedLightness, alpha = 1f)
    }

    /**
     * Derives a soft, atmospheric radial glow color behind the Now Playing album artwork.
     */
    fun softGlowColor(source: Color, alpha: Float = 0.34f): Color {
        val hsl = rgbToHsl(source)
        val glowSat = min(hsl[1] * 0.85f, 0.58f).coerceIn(0.12f, 0.58f)
        val glowLight = hsl[2].coerceIn(0.26f, 0.48f)
        return hslToRgb(hsl[0], glowSat, glowLight, alpha = alpha)
    }
}
