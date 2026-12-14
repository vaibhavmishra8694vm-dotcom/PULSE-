package com.pulse.player.ui.player

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.pulse.player.ui.theme.LocalPulseDarkTheme
import com.pulse.player.ui.theme.PulseColorUtils
import com.pulse.player.ui.theme.PulseMotion
import com.pulse.player.ui.theme.PulseTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class NowPlayingColors(
    val accent: Color,
    val onAccent: Color,
    val backgroundTop: Color,
    val backgroundMiddle: Color,
    val backgroundBottom: Color,
    val glowColor: Color = Color.Transparent
)

internal fun ensureReadableAccent(
    candidate: Color?,
    fallbackAccent: Color,
    isDarkTheme: Boolean = true
): Color {
    if (candidate == null) return fallbackAccent
    val lum = candidate.luminance()
    val maxChannel = maxOf(candidate.red, candidate.green, candidate.blue)
    val minChannel = minOf(candidate.red, candidate.green, candidate.blue)
    val saturationSpread = maxChannel - minChannel

    return if (isDarkTheme) {
        when {
            lum < 0.08f && saturationSpread < 0.12f -> fallbackAccent
            lum < 0.16f -> lerp(candidate, Color.White, 0.32f)
            lum > 0.90f && saturationSpread < 0.08f -> lerp(candidate, fallbackAccent, 0.45f)
            else -> candidate
        }
    } else {
        when {
            lum > 0.78f && saturationSpread < 0.12f -> fallbackAccent
            lum > 0.48f -> lerp(candidate, Color(0xFF111111), 0.36f)
            lum < 0.03f && saturationSpread < 0.08f -> fallbackAccent
            else -> candidate
        }
    }
}

internal fun calculateContrastingOnColor(accent: Color): Color {
    return if (accent.luminance() > 0.32f) {
        Color(0xFF0A0A0A)
    } else {
        Color(0xFFFAFAFA)
    }
}

internal fun deriveNowPlayingPalette(
    extractedAccent: Color?,
    fallbackBackground: Color,
    fallbackAccent: Color,
    isDarkTheme: Boolean = true
): NowPlayingColors {
    val onFallbackAccent = calculateContrastingOnColor(fallbackAccent)

    // When no album color is extracted or dynamic album-art colors are disabled, keep a clean flat canvas.
    if (extractedAccent == null) {
        return NowPlayingColors(
            accent = fallbackAccent,
            onAccent = onFallbackAccent,
            backgroundTop = fallbackBackground,
            backgroundMiddle = fallbackBackground,
            backgroundBottom = fallbackBackground,
            glowColor = Color.Transparent
        )
    }

    return if (isDarkTheme) {
        val darkenedTop = PulseColorUtils.darkenAndDesaturateForPlayer(
            source = extractedAccent,
            targetLightness = 0.17f,
            maxSaturation = 0.42f
        )
        val darkenedMid = PulseColorUtils.darkenAndDesaturateForPlayer(
            source = extractedAccent,
            targetLightness = 0.09f,
            maxSaturation = 0.30f
        )
        NowPlayingColors(
            accent = fallbackAccent,
            onAccent = onFallbackAccent,
            backgroundTop = darkenedTop,
            backgroundMiddle = darkenedMid,
            backgroundBottom = fallbackBackground,
            glowColor = PulseColorUtils.softGlowColor(extractedAccent, alpha = 0.30f)
        )
    } else {
        NowPlayingColors(
            accent = fallbackAccent,
            onAccent = onFallbackAccent,
            backgroundTop = lerp(fallbackBackground, extractedAccent, 0.14f),
            backgroundMiddle = lerp(fallbackBackground, extractedAccent, 0.05f),
            backgroundBottom = fallbackBackground,
            glowColor = PulseColorUtils.softGlowColor(extractedAccent, alpha = 0.18f)
        )
    }
}

@Composable
fun rememberDynamicNowPlayingColors(
    albumArtUri: String?,
    enabled: Boolean = true
): NowPlayingColors {
    val context = LocalContext.current
    val isDarkTheme = LocalPulseDarkTheme.current
    val reduceMotion = PulseTheme.reduceMotion
    val fallbackAccent = PulseTheme.colors.accent
    val fallbackBackground = MaterialTheme.colorScheme.background

    var extractedColor by remember(albumArtUri, enabled) { mutableStateOf<Color?>(null) }

    LaunchedEffect(albumArtUri, enabled) {
        if (!enabled || albumArtUri.isNullOrBlank()) {
            extractedColor = null
            return@LaunchedEffect
        }

        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(albumArtUri)
                    .allowHardware(false)
                    .size(200)
                    .build()
                val result = context.imageLoader.execute(request)
                val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null

                withContext(Dispatchers.Default) {
                    val palette = Palette.from(bitmap).generate()
                    val rgb = palette.dominantSwatch?.rgb
                        ?: palette.vibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                        ?: palette.darkVibrantSwatch?.rgb
                        ?: palette.lightVibrantSwatch?.rgb
                    rgb?.let { Color(it) }
                }
            }.getOrNull()
        }
        extractedColor = resolved
    }

    val targetPalette = remember(extractedColor, fallbackBackground, fallbackAccent, enabled, isDarkTheme) {
        deriveNowPlayingPalette(
            extractedAccent = if (enabled) extractedColor else null,
            fallbackBackground = fallbackBackground,
            fallbackAccent = fallbackAccent,
            isDarkTheme = isDarkTheme
        )
    }

    val animSpec = PulseMotion.slowTween<Color>(reduceMotion)
    val accent by animateColorAsState(targetPalette.accent, animSpec, label = "np_accent")
    val onAccent by animateColorAsState(targetPalette.onAccent, animSpec, label = "np_on_accent")
    val backgroundTop by animateColorAsState(targetPalette.backgroundTop, animSpec, label = "np_bg_top")
    val backgroundMiddle by animateColorAsState(targetPalette.backgroundMiddle, animSpec, label = "np_bg_mid")
    val backgroundBottom by animateColorAsState(targetPalette.backgroundBottom, animSpec, label = "np_bg_bot")
    val glowColor by animateColorAsState(targetPalette.glowColor, animSpec, label = "np_glow")

    return NowPlayingColors(
        accent = accent,
        onAccent = onAccent,
        backgroundTop = backgroundTop,
        backgroundMiddle = backgroundMiddle,
        backgroundBottom = backgroundBottom,
        glowColor = glowColor
    )
}

internal val MiniPlayerFallbackColor = Color(0xFF161616)

internal fun deriveMiniPlayerColor(
    extractedColor: Color?,
    fallbackColor: Color = MiniPlayerFallbackColor
): Color {
    if (extractedColor == null) return fallbackColor
    return PulseColorUtils.darkenAndDesaturateForPlayer(
        source = extractedColor,
        targetLightness = 0.15f,
        maxSaturation = 0.38f
    )
}

@Composable
fun rememberMiniPlayerContainerColor(
    albumArtUri: String?,
    enabled: Boolean = true
): Color {
    val context = LocalContext.current
    val fallbackColor = PulseTheme.colors.surfaceElevated
    val reduceMotion = PulseTheme.reduceMotion
    var extractedColor by remember(albumArtUri, enabled) { mutableStateOf<Color?>(null) }

    LaunchedEffect(albumArtUri, enabled) {
        if (!enabled || albumArtUri.isNullOrBlank()) {
            extractedColor = null
            return@LaunchedEffect
        }

        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(albumArtUri)
                    .allowHardware(false)
                    .size(160)
                    .build()
                val result = context.imageLoader.execute(request)
                val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null

                withContext(Dispatchers.Default) {
                    val palette = Palette.from(bitmap).generate()
                    val rgb = palette.darkVibrantSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                        ?: palette.darkMutedSwatch?.rgb
                        ?: palette.vibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                    rgb?.let { Color(it) }
                }
            }.getOrNull()
        }
        extractedColor = resolved
    }

    val targetColor = remember(extractedColor, fallbackColor, enabled) {
        deriveMiniPlayerColor(
            extractedColor = if (enabled) extractedColor else null,
            fallbackColor = fallbackColor
        )
    }

    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = PulseMotion.slowTween(reduceMotion),
        label = "mini_player_tint"
    )
    return animatedColor
}
