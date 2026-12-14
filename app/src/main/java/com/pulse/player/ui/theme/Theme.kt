package com.pulse.player.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.pulse.player.domain.model.AppThemeMode

val LocalPulseDarkTheme = compositionLocalOf { true }
val LocalPulseColors = staticCompositionLocalOf { PulseBlackExtendedColors }
val LocalReduceMotion = compositionLocalOf { false }

/**
 * Convenience accessor for Pulse's semantic extended color tokens inside Composables.
 */
object PulseTheme {
    val colors: PulseExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalPulseColors.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalPulseDarkTheme.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current
}

private val PulseBlackColorScheme = darkColorScheme(
    primary = PulsePrimaryDark,
    onPrimary = PulseOnPrimaryDark,
    primaryContainer = PulsePrimaryContainerDark,
    onPrimaryContainer = PulseOnPrimaryContainerDark,
    secondary = PulseSecondaryDark,
    onSecondary = PulseOnSecondaryDark,
    secondaryContainer = PulseSecondaryContainerDark,
    onSecondaryContainer = PulseOnSecondaryContainerDark,
    tertiary = PulseTertiaryDark,
    onTertiary = PulseOnTertiaryDark,
    tertiaryContainer = PulseTertiaryContainerDark,
    onTertiaryContainer = PulseOnTertiaryContainerDark,
    background = PulseBackgroundDark,
    onBackground = PulseTextPrimaryDark,
    surface = PulseSurfaceDark,
    onSurface = PulseTextPrimaryDark,
    surfaceVariant = PulseSurfaceVariantDark,
    onSurfaceVariant = PulseTextSecondaryDark,
    surfaceContainerLowest = PulseBackgroundDark,
    surfaceContainerLow = PulseSurfaceContainerLowDark,
    surfaceContainer = PulseSurfaceContainerDark,
    surfaceContainerHigh = PulseSurfaceVariantDark,
    surfaceContainerHighest = PulseSurfaceHighestDark,
    outline = PulseOutlineDark,
    outlineVariant = PulseOutlineVariantDark,
    error = PulseErrorDark,
    onError = PulseOnErrorDark,
    errorContainer = PulseErrorContainerDark,
    onErrorContainer = PulseOnErrorContainerDark
)

private val PulseDarkGrayColorScheme = darkColorScheme(
    primary = PulsePrimaryDark,
    onPrimary = PulseOnPrimaryDark,
    primaryContainer = PulsePrimaryContainerDark,
    onPrimaryContainer = PulseOnPrimaryContainerDark,
    secondary = PulseSecondaryDark,
    onSecondary = PulseOnSecondaryDark,
    secondaryContainer = PulseSurfaceElevatedDarkGray,
    onSecondaryContainer = PulseTextPrimaryDark,
    tertiary = PulseTertiaryDark,
    onTertiary = PulseOnTertiaryDark,
    tertiaryContainer = PulseTertiaryContainerDark,
    onTertiaryContainer = PulseOnTertiaryContainerDark,
    background = PulseBackgroundDarkGray,
    onBackground = PulseTextPrimaryDark,
    surface = PulseSurfaceDarkGray,
    onSurface = PulseTextPrimaryDark,
    surfaceVariant = PulseSurfaceElevatedDarkGray,
    onSurfaceVariant = PulseTextSecondaryDark,
    surfaceContainerLowest = PulseBackgroundDarkGray,
    surfaceContainerLow = PulseSurfaceDarkGray,
    surfaceContainer = PulseSurfaceDarkGray,
    surfaceContainerHigh = PulseSurfaceElevatedDarkGray,
    surfaceContainerHighest = PulseSurfaceHighestDarkGray,
    outline = PulseOutlineDarkGray,
    outlineVariant = PulseOutlineDarkGray,
    error = PulseErrorDark,
    onError = PulseOnErrorDark,
    errorContainer = PulseErrorContainerDark,
    onErrorContainer = PulseOnErrorContainerDark
)

private val PulseLightColorScheme = lightColorScheme(
    primary = PulsePrimaryLight,
    onPrimary = PulseOnPrimaryLight,
    primaryContainer = PulsePrimaryContainerLight,
    onPrimaryContainer = PulseOnPrimaryContainerLight,
    secondary = PulseSecondaryLight,
    onSecondary = PulseOnSecondaryLight,
    secondaryContainer = PulseSecondaryContainerLight,
    onSecondaryContainer = PulseOnSecondaryContainerLight,
    tertiary = PulseTertiaryLight,
    onTertiary = PulseOnTertiaryLight,
    tertiaryContainer = PulseTertiaryContainerLight,
    onTertiaryContainer = PulseOnTertiaryContainerLight,
    background = PulseBackgroundLight,
    onBackground = PulseTextPrimaryLight,
    surface = PulseSurfaceLight,
    onSurface = PulseTextPrimaryLight,
    surfaceVariant = PulseSurfaceVariantLight,
    onSurfaceVariant = PulseTextSecondaryLight,
    surfaceContainerLowest = PulseBackgroundLight,
    surfaceContainerLow = PulseSurfaceContainerLowLight,
    surfaceContainer = PulseSurfaceContainerLight,
    surfaceContainerHigh = PulseSurfaceHighlightLight,
    surfaceContainerHighest = PulseSurfaceHighestLight,
    outline = PulseOutlineLight,
    outlineVariant = PulseOutlineVariantLight,
    error = PulseErrorLight,
    onError = PulseOnErrorLight,
    errorContainer = PulseErrorContainerLight,
    onErrorContainer = PulseOnErrorContainerLight
)

@Composable
fun PulsePlayerTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    @Suppress("UNUSED_PARAMETER") dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val effectiveMode = when (themeMode) {
        AppThemeMode.SYSTEM -> if (systemDark) AppThemeMode.DARK else AppThemeMode.LIGHT
        else -> themeMode
    }
    val useDarkTheme = effectiveMode != AppThemeMode.LIGHT

    val colorScheme = when (effectiveMode) {
        AppThemeMode.DARK -> PulseBlackColorScheme
        AppThemeMode.DARK_GRAY -> PulseDarkGrayColorScheme
        AppThemeMode.LIGHT -> PulseLightColorScheme
        AppThemeMode.SYSTEM -> if (systemDark) PulseBlackColorScheme else PulseLightColorScheme
    }

    val extendedColors = when (effectiveMode) {
        AppThemeMode.DARK -> PulseBlackExtendedColors
        AppThemeMode.DARK_GRAY -> PulseDarkGrayExtendedColors
        AppThemeMode.LIGHT -> PulseLightExtendedColors
        AppThemeMode.SYSTEM -> if (systemDark) PulseBlackExtendedColors else PulseLightExtendedColors
    }

    val reduceMotion = rememberReduceMotion()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDarkTheme
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalPulseDarkTheme provides useDarkTheme,
        LocalPulseColors provides extendedColors,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PulseShapes.MaterialShapes,
            content = content
        )
    }
}
