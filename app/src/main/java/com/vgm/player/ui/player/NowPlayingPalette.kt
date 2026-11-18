package com.vgm.player.ui.player

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import com.vgm.player.ui.theme.LocalVgmDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class NowPlayingColors(
    val accent: Color,
    val onAccent: Color,
    val backgroundTop: Color,
    val backgroundMiddle: Color,
    val backgroundBottom: Color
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
    val accent = ensureReadableAccent(extractedAccent, fallbackAccent, isDarkTheme)
    val onAccent = calculateContrastingOnColor(accent)

    // When no album color is extracted (default / disabled), keep the canvas strictly flat pitch-black / pure-white
    if (extractedAccent == null) {
        return NowPlayingColors(
            accent = accent,
            onAccent = onAccent,
            backgroundTop = fallbackBackground,
            backgroundMiddle = fallbackBackground,
            backgroundBottom = fallbackBackground
        )
    }

    return if (isDarkTheme) {
        NowPlayingColors(
            accent = accent,
            onAccent = onAccent,
            backgroundTop = lerp(fallbackBackground, extractedAccent, 0.30f),
            backgroundMiddle = lerp(fallbackBackground, extractedAccent, 0.12f),
            backgroundBottom = fallbackBackground
        )
    } else {
        NowPlayingColors(
            accent = accent,
            onAccent = onAccent,
            backgroundTop = lerp(fallbackBackground, extractedAccent, 0.18f),
            backgroundMiddle = lerp(fallbackBackground, extractedAccent, 0.07f),
            backgroundBottom = fallbackBackground
        )
    }
}

@Composable
fun rememberDynamicNowPlayingColors(
    albumArtUri: String?,
    enabled: Boolean = true
): NowPlayingColors {
    val context = LocalContext.current
    val isDarkTheme = LocalVgmDarkTheme.current
    val fallbackAccent = MaterialTheme.colorScheme.primary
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
                    .size(256)
                    .build()
                val result = context.imageLoader.execute(request)
                val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    ?: return@runCatching null

                withContext(Dispatchers.Default) {
                    val palette = Palette.from(bitmap).generate()
                    val rgb = palette.vibrantSwatch?.rgb
                        ?: palette.lightVibrantSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                        ?: palette.darkVibrantSwatch?.rgb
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

    val animSpec = tween<Color>(durationMillis = 550)
    val accent by animateColorAsState(targetPalette.accent, animSpec, label = "np_accent")
    val onAccent by animateColorAsState(targetPalette.onAccent, animSpec, label = "np_on_accent")
    val backgroundTop by animateColorAsState(targetPalette.backgroundTop, animSpec, label = "np_bg_top")
    val backgroundMiddle by animateColorAsState(targetPalette.backgroundMiddle, animSpec, label = "np_bg_mid")
    val backgroundBottom by animateColorAsState(targetPalette.backgroundBottom, animSpec, label = "np_bg_bot")

    return NowPlayingColors(
        accent = accent,
        onAccent = onAccent,
        backgroundTop = backgroundTop,
        backgroundMiddle = backgroundMiddle,
        backgroundBottom = backgroundBottom
    )
}

internal val MiniPlayerFallbackColor = Color(0xFF282828)

internal fun deriveMiniPlayerColor(extractedColor: Color?): Color {
    if (extractedColor == null) return MiniPlayerFallbackColor
    val baseDark = Color(0xFF141414)
    val darkened = lerp(baseDark, extractedColor, 0.36f)
    return if (darkened.luminance() > 0.16f) {
        lerp(baseDark, extractedColor, 0.22f)
    } else {
        darkened
    }
}

@Composable
fun rememberMiniPlayerContainerColor(albumArtUri: String?): Color {
    val context = LocalContext.current
    var extractedColor by remember(albumArtUri) { mutableStateOf<Color?>(null) }

    LaunchedEffect(albumArtUri) {
        if (albumArtUri.isNullOrBlank()) {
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
                        ?: palette.darkMutedSwatch?.rgb
                        ?: palette.dominantSwatch?.rgb
                        ?: palette.vibrantSwatch?.rgb
                        ?: palette.mutedSwatch?.rgb
                    rgb?.let { Color(it) }
                }
            }.getOrNull()
        }
        extractedColor = resolved
    }

    val targetColor = remember(extractedColor) {
        deriveMiniPlayerColor(extractedColor)
    }

    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 360),
        label = "mini_player_tint"
    )
    return animatedColor
}
