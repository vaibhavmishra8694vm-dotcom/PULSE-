package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val VgmDarkColorScheme = darkColorScheme(
    primary = VgmTealAccent,
    onPrimary = VgmOnTealAccent,
    primaryContainer = VgmTealContainer,
    onPrimaryContainer = VgmOnTealContainer,
    secondary = VgmVioletSecondary,
    onSecondary = VgmOnVioletSecondary,
    secondaryContainer = VgmVioletContainer,
    onSecondaryContainer = VgmOnVioletContainer,
    tertiary = VgmTealAccent,
    background = VgmBackgroundDark,
    onBackground = VgmTextPrimary,
    surface = VgmSurfaceDark,
    onSurface = VgmTextPrimary,
    surfaceVariant = VgmSurfaceVariantDark,
    onSurfaceVariant = VgmTextSecondary,
    surfaceContainerLow = VgmSurfaceContainerLowDark,
    surfaceContainer = VgmSurfaceContainerDark,
    surfaceContainerHigh = VgmSurfaceHighlightDark,
    surfaceContainerHighest = VgmSurfaceHighestDark,
    outline = VgmOutline,
    outlineVariant = VgmOutlineVariant,
    error = VgmError,
    onError = VgmOnError,
    errorContainer = VgmErrorContainer,
    onErrorContainer = VgmOnErrorContainer
)

// GPay-inspired soft-rounded organic shape scale
val VgmShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VgmPlayerTheme(
    content: @Composable () -> Unit
) {
    val colorScheme = VgmDarkColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = VgmShapes,
        typography = Typography,
        content = content
    )
}
