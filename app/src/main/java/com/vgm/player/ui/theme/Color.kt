package com.vgm.player.ui.theme

import androidx.compose.ui.graphics.Color

// =====================================================================
// BLACK THEME (DEFAULT DARK) — True Pitch-Black Minimalist Palette
// Background #000000, Surface #0E0E0E, Elevated #161616, Outline #232323
// Single accent green (#1DB954) used exclusively for active/primary states
// =====================================================================
val VgmBackgroundDark = Color(0xFF000000)
val VgmSurfaceDark = Color(0xFF0E0E0E)
val VgmSurfaceContainerLowDark = Color(0xFF0E0E0E)
val VgmSurfaceContainerDark = Color(0xFF141414)
val VgmSurfaceVariantDark = Color(0xFF161616)
val VgmSurfaceHighlightDark = Color(0xFF1A1A1A)
val VgmSurfaceHighestDark = Color(0xFF232323)

val VgmTextPrimaryDark = Color(0xFFFFFFFF)
val VgmTextSecondaryDark = Color(0xB3FFFFFF) // 70% white (contrast > 10:1 on #000/#0E0E0E/#161616)
val VgmTextTertiaryDark = Color(0x73FFFFFF)  // 45% white (captions/non-essential metadata)
val VgmOutlineDark = Color(0xFF232323)
val VgmOutlineVariantDark = Color(0xFF232323)

val VgmPrimaryDark = Color(0xFF1DB954)
val VgmOnPrimaryDark = Color(0xFF000000)
val VgmPrimaryContainerDark = Color(0xFF102A19)
val VgmOnPrimaryContainerDark = Color(0xFFB9F6CA)

val VgmSecondaryDark = Color(0xFFEAEAEA)
val VgmOnSecondaryDark = Color(0xFF0E0E0E)
val VgmSecondaryContainerDark = Color(0xFF1A1A1A)
val VgmOnSecondaryContainerDark = Color(0xFFFFFFFF)

val VgmTertiaryDark = Color(0xFF1ED760)
val VgmOnTertiaryDark = Color(0xFF000000)
val VgmTertiaryContainerDark = Color(0xFF14291C)
val VgmOnTertiaryContainerDark = Color(0xFFA7F3D0)

val VgmErrorDark = Color(0xFFE57373) // Soft red for destructive actions
val VgmOnErrorDark = Color(0xFF1C0404)
val VgmErrorContainerDark = Color(0xFF2E1414)
val VgmOnErrorContainerDark = Color(0xFFFFDAD6)

// =====================================================================
// DARK GRAY THEME — Low-Glare Charcoal Minimalist Palette
// =====================================================================
val VgmBackgroundDarkGray = Color(0xFF121212)
val VgmSurfaceDarkGray = Color(0xFF1A1A1A)
val VgmSurfaceElevatedDarkGray = Color(0xFF222222)
val VgmSurfaceHighestDarkGray = Color(0xFF2C2C2C)
val VgmOutlineDarkGray = Color(0xFF303030)

// =====================================================================
// LIGHT THEME — Crisp, High-Contrast Minimalist Light Palette
// All primary/secondary text meets >= 4.5:1 WCAG AA contrast
// =====================================================================
val VgmBackgroundLight = Color(0xFFFFFFFF)
val VgmSurfaceLight = Color(0xFFF6F6F7)
val VgmSurfaceContainerLowLight = Color(0xFFF6F6F7)
val VgmSurfaceContainerLight = Color(0xFFF0F1F3)
val VgmSurfaceVariantLight = Color(0xFFEBECEF)
val VgmSurfaceHighlightLight = Color(0xFFE6E8EC)
val VgmSurfaceHighestLight = Color(0xFFDDE0E5)

val VgmTextPrimaryLight = Color(0xFF111111)
val VgmTextSecondaryLight = Color(0xFF52565C) // Contrast > 6.5:1 on #FFFFFF and #F6F6F7
val VgmTextTertiaryLight = Color(0xFF6B7077)  // Contrast > 4.6:1 on #FFFFFF
val VgmOutlineLight = Color(0xFFD5D8DE)
val VgmOutlineVariantLight = Color(0xFFE3E6EB)

val VgmPrimaryLight = Color(0xFF15803D)
val VgmOnPrimaryLight = Color(0xFFFFFFFF)
val VgmPrimaryContainerLight = Color(0xFFE6F4EA)
val VgmOnPrimaryContainerLight = Color(0xFF0D5527)

val VgmSecondaryLight = Color(0xFF181818)
val VgmOnSecondaryLight = Color(0xFFFFFFFF)
val VgmSecondaryContainerLight = Color(0xFFEBECEF)
val VgmOnSecondaryContainerLight = Color(0xFF111111)

val VgmTertiaryLight = Color(0xFF16A34A)
val VgmOnTertiaryLight = Color(0xFFFFFFFF)
val VgmTertiaryContainerLight = Color(0xFFDCFCE7)
val VgmOnTertiaryContainerLight = Color(0xFF14532D)

val VgmErrorLight = Color(0xFFCF3A3A)
val VgmOnErrorLight = Color(0xFFFFFFFF)
val VgmErrorContainerLight = Color(0xFFFEE2E2)
val VgmOnErrorContainerLight = Color(0xFF7F1D1D)

// Extended token presets
val VgmBlackExtendedColors = VgmExtendedColors(
    background = VgmBackgroundDark,
    surface = VgmSurfaceDark,
    surfaceElevated = VgmSurfaceVariantDark,
    quickCardSurface = VgmSurfaceContainerDark,
    pillUnselected = VgmSurfaceHighlightDark,
    pillUnselectedContent = VgmTextSecondaryDark,
    pillSelected = VgmTextPrimaryDark,
    pillSelectedContent = VgmBackgroundDark,
    outlineSubtle = VgmOutlineVariantDark,
    textPrimary = VgmTextPrimaryDark,
    textSecondary = VgmTextSecondaryDark,
    textTertiary = VgmTextTertiaryDark,
    accent = VgmPrimaryDark,
    onAccent = VgmOnPrimaryDark,
    destructive = VgmErrorDark,
    snackbarBackground = Color(0xFF222222),
    snackbarContent = VgmTextPrimaryDark,
    videoScrim = Color(0xB8000000),
    badgeOverlay = Color(0xB3000000),
    shimmerBase = Color(0xFF141414),
    shimmerHighlight = Color(0xFF242424),
    isDark = true
)

val VgmDarkGrayExtendedColors = VgmExtendedColors(
    background = VgmBackgroundDarkGray,
    surface = VgmSurfaceDarkGray,
    surfaceElevated = VgmSurfaceElevatedDarkGray,
    quickCardSurface = VgmSurfaceDarkGray,
    pillUnselected = VgmSurfaceElevatedDarkGray,
    pillUnselectedContent = VgmTextSecondaryDark,
    pillSelected = VgmTextPrimaryDark,
    pillSelectedContent = VgmBackgroundDarkGray,
    outlineSubtle = VgmOutlineDarkGray,
    textPrimary = VgmTextPrimaryDark,
    textSecondary = VgmTextSecondaryDark,
    textTertiary = VgmTextTertiaryDark,
    accent = VgmPrimaryDark,
    onAccent = VgmOnPrimaryDark,
    destructive = VgmErrorDark,
    snackbarBackground = Color(0xFF2B2B2B),
    snackbarContent = VgmTextPrimaryDark,
    videoScrim = Color(0xB8000000),
    badgeOverlay = Color(0xB3000000),
    shimmerBase = Color(0xFF1D1D1D),
    shimmerHighlight = Color(0xFF2D2D2D),
    isDark = true
)

val VgmLightExtendedColors = VgmExtendedColors(
    background = VgmBackgroundLight,
    surface = VgmSurfaceLight,
    surfaceElevated = VgmSurfaceVariantLight,
    quickCardSurface = VgmSurfaceContainerLight,
    pillUnselected = VgmSurfaceVariantLight,
    pillUnselectedContent = VgmTextSecondaryLight,
    pillSelected = VgmTextPrimaryLight,
    pillSelectedContent = VgmBackgroundLight,
    outlineSubtle = VgmOutlineVariantLight,
    textPrimary = VgmTextPrimaryLight,
    textSecondary = VgmTextSecondaryLight,
    textTertiary = VgmTextTertiaryLight,
    accent = VgmPrimaryLight,
    onAccent = VgmOnPrimaryLight,
    destructive = VgmErrorLight,
    snackbarBackground = Color(0xFF1F2124),
    snackbarContent = Color(0xFFFFFFFF),
    videoScrim = Color(0xB8000000),
    badgeOverlay = Color(0xB3000000),
    shimmerBase = Color(0xFFEAECEF),
    shimmerHighlight = Color(0xFFF5F6F8),
    isDark = false
)
