package com.vgm.player.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.vgm.player.domain.model.AppThemeMode

val LocalVgmDarkTheme = compositionLocalOf { true }

private val VgmDarkColorScheme = darkColorScheme(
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
    surfaceContainerHigh = VgmSurfaceHighlightDark,
    surfaceContainerHighest = VgmSurfaceHighestDark,
    outline = VgmOutlineDark,
    outlineVariant = VgmOutlineVariantDark,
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
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDarkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDarkTheme) {
                dynamicDarkColorScheme(context).copy(
                    background = VgmBackgroundDark,
                    surface = VgmSurfaceDark,
                    surfaceContainer = VgmSurfaceContainerDark,
                    surfaceContainerHigh = VgmSurfaceHighlightDark,
                    surfaceVariant = VgmSurfaceVariantDark
                )
            } else {
                dynamicLightColorScheme(context).copy(
                    background = VgmBackgroundLight,
                    surface = VgmSurfaceLight,
                    surfaceContainer = VgmSurfaceContainerLight,
                    surfaceContainerHigh = VgmSurfaceHighlightLight,
                    surfaceVariant = VgmSurfaceVariantLight
                )
            }
        }
        useDarkTheme -> VgmDarkColorScheme
        else -> VgmLightColorScheme
    }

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

    CompositionLocalProvider(LocalVgmDarkTheme provides useDarkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
