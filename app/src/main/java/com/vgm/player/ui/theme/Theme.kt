package com.vgm.player.ui.theme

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
import com.vgm.player.domain.model.AppThemeMode

val LocalVgmDarkTheme = compositionLocalOf { true }
val LocalVgmColors = staticCompositionLocalOf { VgmBlackExtendedColors }
val LocalReduceMotion = compositionLocalOf { false }

/**
 * Convenience accessor for VGM Player's semantic extended color tokens inside Composables.
 */
object VgmTheme {
    val colors: VgmExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalVgmColors.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalVgmDarkTheme.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current
}

private val VgmBlackColorScheme = darkColorScheme(
    primary = VgmPrimaryDark,
    onPrimary = VgmOnPrimaryDark,
    primaryContainer = VgmPrimaryContainerDark,
    onPrimaryContainer = VgmOnPrimaryContainerDark,
    secondary = VgmSecondaryDark,
    onSecondary = VgmOnSecondaryDark,
    secondaryContainer = VgmSecondaryContainerDark,
    onSecondaryContainer = VgmOnSecondaryContainerDark,
    tertiary = VgmTertiaryDark,
    onTertiary = VgmOnTertiaryDark,
    tertiaryContainer = VgmTertiaryContainerDark,
    onTertiaryContainer = VgmOnTertiaryContainerDark,
    background = VgmBackgroundDark,
    onBackground = VgmTextPrimaryDark,
    surface = VgmSurfaceDark,
    onSurface = VgmTextPrimaryDark,
    surfaceVariant = VgmSurfaceVariantDark,
    onSurfaceVariant = VgmTextSecondaryDark,
    surfaceContainerLowest = VgmBackgroundDark,
    surfaceContainerLow = VgmSurfaceContainerLowDark,
    surfaceContainer = VgmSurfaceContainerDark,
    surfaceContainerHigh = VgmSurfaceVariantDark,
    surfaceContainerHighest = VgmSurfaceHighestDark,
    outline = VgmOutlineDark,
    outlineVariant = VgmOutlineVariantDark,
    error = VgmErrorDark,
    onError = VgmOnErrorDark,
    errorContainer = VgmErrorContainerDark,
    onErrorContainer = VgmOnErrorContainerDark
)

private val VgmDarkGrayColorScheme = darkColorScheme(
    primary = VgmPrimaryDark,
    onPrimary = VgmOnPrimaryDark,
    primaryContainer = VgmPrimaryContainerDark,
    onPrimaryContainer = VgmOnPrimaryContainerDark,
    secondary = VgmSecondaryDark,
    onSecondary = VgmOnSecondaryDark,
    secondaryContainer = VgmSurfaceElevatedDarkGray,
    onSecondaryContainer = VgmTextPrimaryDark,
    tertiary = VgmTertiaryDark,
    onTertiary = VgmOnTertiaryDark,
    tertiaryContainer = VgmTertiaryContainerDark,
    onTertiaryContainer = VgmOnTertiaryContainerDark,
    background = VgmBackgroundDarkGray,
    onBackground = VgmTextPrimaryDark,
    surface = VgmSurfaceDarkGray,
    onSurface = VgmTextPrimaryDark,
    surfaceVariant = VgmSurfaceElevatedDarkGray,
    onSurfaceVariant = VgmTextSecondaryDark,
    surfaceContainerLowest = VgmBackgroundDarkGray,
    surfaceContainerLow = VgmSurfaceDarkGray,
    surfaceContainer = VgmSurfaceDarkGray,
    surfaceContainerHigh = VgmSurfaceElevatedDarkGray,
    surfaceContainerHighest = VgmSurfaceHighestDarkGray,
    outline = VgmOutlineDarkGray,
    outlineVariant = VgmOutlineDarkGray,
    error = VgmErrorDark,
    onError = VgmOnErrorDark,
    errorContainer = VgmErrorContainerDark,
    onErrorContainer = VgmOnErrorContainerDark
)

private val VgmLightColorScheme = lightColorScheme(
    primary = VgmPrimaryLight,
    onPrimary = VgmOnPrimaryLight,
    primaryContainer = VgmPrimaryContainerLight,
    onPrimaryContainer = VgmOnPrimaryContainerLight,
    secondary = VgmSecondaryLight,
    onSecondary = VgmOnSecondaryLight,
    secondaryContainer = VgmSecondaryContainerLight,
    onSecondaryContainer = VgmOnSecondaryContainerLight,
    tertiary = VgmTertiaryLight,
    onTertiary = VgmOnTertiaryLight,
    tertiaryContainer = VgmTertiaryContainerLight,
    onTertiaryContainer = VgmOnTertiaryContainerLight,
    background = VgmBackgroundLight,
    onBackground = VgmTextPrimaryLight,
    surface = VgmSurfaceLight,
    onSurface = VgmTextPrimaryLight,
    surfaceVariant = VgmSurfaceVariantLight,
    onSurfaceVariant = VgmTextSecondaryLight,
    surfaceContainerLowest = VgmBackgroundLight,
    surfaceContainerLow = VgmSurfaceContainerLowLight,
    surfaceContainer = VgmSurfaceContainerLight,
    surfaceContainerHigh = VgmSurfaceHighlightLight,
    surfaceContainerHighest = VgmSurfaceHighestLight,
    outline = VgmOutlineLight,
    outlineVariant = VgmOutlineVariantLight,
    error = VgmErrorLight,
    onError = VgmOnErrorLight,
    errorContainer = VgmErrorContainerLight,
    onErrorContainer = VgmOnErrorContainerLight
)

@Composable
fun VgmPlayerTheme(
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
        AppThemeMode.DARK -> VgmBlackColorScheme
        AppThemeMode.DARK_GRAY -> VgmDarkGrayColorScheme
        AppThemeMode.LIGHT -> VgmLightColorScheme
        AppThemeMode.SYSTEM -> if (systemDark) VgmBlackColorScheme else VgmLightColorScheme
    }

    val extendedColors = when (effectiveMode) {
        AppThemeMode.DARK -> VgmBlackExtendedColors
        AppThemeMode.DARK_GRAY -> VgmDarkGrayExtendedColors
        AppThemeMode.LIGHT -> VgmLightExtendedColors
        AppThemeMode.SYSTEM -> if (systemDark) VgmBlackExtendedColors else VgmLightExtendedColors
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
        LocalVgmDarkTheme provides useDarkTheme,
        LocalVgmColors provides extendedColors,
        LocalReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = VgmShapes.MaterialShapes,
            content = content
        )
    }
}
