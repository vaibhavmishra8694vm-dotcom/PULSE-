package com.pulse.player.ui.theme

import androidx.compose.ui.graphics.Color

// =====================================================================
// BLACK THEME (DEFAULT DARK) — True Pitch-Black Minimalist Palette
// Background #000000, Surface #0E0E0E, Elevated #161616, Outline #232323
// Single accent green (#1DB954) used exclusively for active/primary states
// =====================================================================
val PulseBackgroundDark = Color(0xFF000000)
val PulseSurfaceDark = Color(0xFF0E0E0E)
val PulseSurfaceContainerLowDark = Color(0xFF0E0E0E)
val PulseSurfaceContainerDark = Color(0xFF141414)
val PulseSurfaceVariantDark = Color(0xFF161616)
val PulseSurfaceHighlightDark = Color(0xFF1A1A1A)
val PulseSurfaceHighestDark = Color(0xFF232323)

val PulseTextPrimaryDark = Color(0xFFFFFFFF)
val PulseTextSecondaryDark = Color(0xB3FFFFFF) // 70% white (contrast > 10:1 on #000/#0E0E0E/#161616)
val PulseTextTertiaryDark = Color(0x73FFFFFF)  // 45% white (captions/non-essential metadata)
val PulseOutlineDark = Color(0xFF232323)
val PulseOutlineVariantDark = Color(0xFF232323)

val PulsePrimaryDark = Color(0xFF1DB954)
val PulseOnPrimaryDark = Color(0xFF000000)
val PulsePrimaryContainerDark = Color(0xFF102A19)
val PulseOnPrimaryContainerDark = Color(0xFFB9F6CA)

val PulseSecondaryDark = Color(0xFFEAEAEA)
val PulseOnSecondaryDark = Color(0xFF0E0E0E)
val PulseSecondaryContainerDark = Color(0xFF1A1A1A)
val PulseOnSecondaryContainerDark = Color(0xFFFFFFFF)

val PulseTertiaryDark = Color(0xFF1ED760)
val PulseOnTertiaryDark = Color(0xFF000000)
val PulseTertiaryContainerDark = Color(0xFF14291C)
val PulseOnTertiaryContainerDark = Color(0xFFA7F3D0)

val PulseErrorDark = Color(0xFFE57373) // Soft red for destructive actions
val PulseOnErrorDark = Color(0xFF1C0404)
val PulseErrorContainerDark = Color(0xFF2E1414)
val PulseOnErrorContainerDark = Color(0xFFFFDAD6)

// =====================================================================
// DARK GRAY THEME — Low-Glare Charcoal Minimalist Palette
// =====================================================================
val PulseBackgroundDarkGray = Color(0xFF121212)
val PulseSurfaceDarkGray = Color(0xFF1A1A1A)
val PulseSurfaceElevatedDarkGray = Color(0xFF222222)
val PulseSurfaceHighestDarkGray = Color(0xFF2C2C2C)
val PulseOutlineDarkGray = Color(0xFF303030)

// =====================================================================
// LIGHT THEME — Crisp, High-Contrast Minimalist Light Palette
// All primary/secondary text meets >= 4.5:1 WCAG AA contrast
// =====================================================================
val PulseBackgroundLight = Color(0xFFFFFFFF)
val PulseSurfaceLight = Color(0xFFF6F6F7)
val PulseSurfaceContainerLowLight = Color(0xFFF6F6F7)
val PulseSurfaceContainerLight = Color(0xFFF0F1F3)
val PulseSurfaceVariantLight = Color(0xFFEBECEF)
val PulseSurfaceHighlightLight = Color(0xFFE6E8EC)
val PulseSurfaceHighestLight = Color(0xFFDDE0E5)

val PulseTextPrimaryLight = Color(0xFF111111)
val PulseTextSecondaryLight = Color(0xFF52565C) // Contrast > 6.5:1 on #FFFFFF and #F6F6F7
val PulseTextTertiaryLight = Color(0xFF6B7077)  // Contrast > 4.6:1 on #FFFFFF
val PulseOutlineLight = Color(0xFFD5D8DE)
val PulseOutlineVariantLight = Color(0xFFE3E6EB)

val PulsePrimaryLight = Color(0xFF15803D)
val PulseOnPrimaryLight = Color(0xFFFFFFFF)
val PulsePrimaryContainerLight = Color(0xFFE6F4EA)
val PulseOnPrimaryContainerLight = Color(0xFF0D5527)

val PulseSecondaryLight = Color(0xFF181818)
val PulseOnSecondaryLight = Color(0xFFFFFFFF)
val PulseSecondaryContainerLight = Color(0xFFEBECEF)
val PulseOnSecondaryContainerLight = Color(0xFF111111)

val PulseTertiaryLight = Color(0xFF16A34A)
val PulseOnTertiaryLight = Color(0xFFFFFFFF)
val PulseTertiaryContainerLight = Color(0xFFDCFCE7)
val PulseOnTertiaryContainerLight = Color(0xFF14532D)

val PulseErrorLight = Color(0xFFCF3A3A)
val PulseOnErrorLight = Color(0xFFFFFFFF)
val PulseErrorContainerLight = Color(0xFFFEE2E2)
val PulseOnErrorContainerLight = Color(0xFF7F1D1D)

// Extended token presets
val PulseBlackExtendedColors = PulseExtendedColors(
    background = PulseBackgroundDark,
    surface = PulseSurfaceDark,
    surfaceElevated = PulseSurfaceVariantDark,
    quickCardSurface = PulseSurfaceContainerDark,
    pillUnselected = PulseSurfaceHighlightDark,
    pillUnselectedContent = PulseTextSecondaryDark,
    pillSelected = PulseTextPrimaryDark,
    pillSelectedContent = PulseBackgroundDark,
    outlineSubtle = PulseOutlineVariantDark,
    textPrimary = PulseTextPrimaryDark,
    textSecondary = PulseTextSecondaryDark,
    textTertiary = PulseTextTertiaryDark,
    accent = PulsePrimaryDark,
    onAccent = PulseOnPrimaryDark,
    destructive = PulseErrorDark,
    snackbarBackground = Color(0xFF222222),
    snackbarContent = PulseTextPrimaryDark,
    videoScrim = Color(0xB8000000),
    badgeOverlay = Color(0xB3000000),
    shimmerBase = Color(0xFF141414),
    shimmerHighlight = Color(0xFF242424),
    isDark = true
)

val PulseDarkGrayExtendedColors = PulseExtendedColors(
    background = PulseBackgroundDarkGray,
    surface = PulseSurfaceDarkGray,
    surfaceElevated = PulseSurfaceElevatedDarkGray,
    quickCardSurface = PulseSurfaceDarkGray,
    pillUnselected = PulseSurfaceElevatedDarkGray,
    pillUnselectedContent = PulseTextSecondaryDark,
    pillSelected = PulseTextPrimaryDark,
    pillSelectedContent = PulseBackgroundDarkGray,
    outlineSubtle = PulseOutlineDarkGray,
    textPrimary = PulseTextPrimaryDark,
    textSecondary = PulseTextSecondaryDark,
    textTertiary = PulseTextTertiaryDark,
    accent = PulsePrimaryDark,
    onAccent = PulseOnPrimaryDark,
    destructive = PulseErrorDark,
    snackbarBackground = Color(0xFF2B2B2B),
    snackbarContent = PulseTextPrimaryDark,
    videoScrim = Color(0xB8000000),
    badgeOverlay = Color(0xB3000000),
    shimmerBase = Color(0xFF1D1D1D),
    shimmerHighlight = Color(0xFF2D2D2D),
    isDark = true
)

val PulseLightExtendedColors = PulseExtendedColors(
    background = PulseBackgroundLight,
    surface = PulseSurfaceLight,
    surfaceElevated = PulseSurfaceVariantLight,
    quickCardSurface = PulseSurfaceContainerLight,
    pillUnselected = PulseSurfaceVariantLight,
    pillUnselectedContent = PulseTextSecondaryLight,
    pillSelected = PulseTextPrimaryLight,
    pillSelectedContent = PulseBackgroundLight,
    outlineSubtle = PulseOutlineVariantLight,
    textPrimary = PulseTextPrimaryLight,
    textSecondary = PulseTextSecondaryLight,
    textTertiary = PulseTextTertiaryLight,
    accent = PulsePrimaryLight,
    onAccent = PulseOnPrimaryLight,
    destructive = PulseErrorLight,
    snackbarBackground = Color(0xFF1F2124),
    snackbarContent = Color(0xFFFFFFFF),
    videoScrim = Color(0xB8000000),
    badgeOverlay = Color(0xB3000000),
    shimmerBase = Color(0xFFEAECEF),
    shimmerHighlight = Color(0xFFF5F6F8),
    isDark = false
)
