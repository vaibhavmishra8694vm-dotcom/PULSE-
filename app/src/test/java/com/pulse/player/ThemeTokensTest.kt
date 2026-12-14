package com.pulse.player

import androidx.compose.ui.graphics.Color
import com.pulse.player.ui.theme.PulseBlackExtendedColors
import com.pulse.player.ui.theme.PulseColorUtils
import com.pulse.player.ui.theme.PulseDarkGrayExtendedColors
import com.pulse.player.ui.theme.PulseExtendedColors
import com.pulse.player.ui.theme.PulseLightExtendedColors
import com.pulse.player.ui.theme.PulseMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTokensTest {

    @Test
    fun contrastRatio_whiteOnBlack_isMaximum() {
        val ratio = PulseColorUtils.contrastRatio(Color.White, Color.Black)
        assertTrue("Expected ~21:1 contrast, got $ratio", ratio >= 20.9f)
        assertEquals(1f, PulseColorUtils.contrastRatio(Color.Black, Color.Black), 0.01f)
    }

    @Test
    fun allThemePresets_meetWcagAA_forPrimaryAndSecondaryTextOnAllSurfaces() {
        val presets: List<Pair<String, PulseExtendedColors>> = listOf(
            "Black" to PulseBlackExtendedColors,
            "DarkGray" to PulseDarkGrayExtendedColors,
            "Light" to PulseLightExtendedColors
        )

        presets.forEach { (name, palette) ->
            val surfaces = listOf(
                "background" to palette.background,
                "surface" to palette.surface,
                "surfaceElevated" to palette.surfaceElevated
            )

            surfaces.forEach { (surfaceName, bg) ->
                val primaryRatio = PulseColorUtils.contrastRatio(palette.textPrimary, bg)
                assertTrue(
                    "$name textPrimary on $surfaceName must be >= 4.5:1 (was $primaryRatio)",
                    PulseColorUtils.meetsWcagAA(palette.textPrimary, bg)
                )

                val secondaryRatio = PulseColorUtils.contrastRatio(palette.textSecondary, bg)
                assertTrue(
                    "$name textSecondary on $surfaceName must be >= 4.5:1 (was $secondaryRatio)",
                    PulseColorUtils.meetsWcagAA(palette.textSecondary, bg)
                )
            }

            assertTrue(
                "$name onAccent on accent must meet WCAG AA",
                PulseColorUtils.meetsWcagAA(palette.onAccent, palette.accent)
            )
            assertTrue(
                "$name snackbarContent on snackbarBackground must meet WCAG AA",
                PulseColorUtils.meetsWcagAA(palette.snackbarContent, palette.snackbarBackground)
            )
            assertTrue(
                "$name pillSelectedContent on pillSelected must meet WCAG AA",
                PulseColorUtils.meetsWcagAA(palette.pillSelectedContent, palette.pillSelected)
            )
            assertTrue(
                "$name pillUnselectedContent on pillUnselected must meet WCAG AA",
                PulseColorUtils.meetsWcagAA(palette.pillUnselectedContent, palette.pillUnselected)
            )
        }
    }

    @Test
    fun darkenAndDesaturateForPlayer_guaranteesReadableWhiteForeground_forBrightOrSaturatedArt() {
        val brightSamples = listOf(
            Color.White,
            Color(0xFF00FF00),
            Color(0xFFFFFF00),
            Color(0xFFFF00FF),
            Color(0xFF38BDF8),
            Color(0xFFFF6B6B),
            Color(0xFF1DB954)
        )

        brightSamples.forEach { sample ->
            val darkened = PulseColorUtils.darkenAndDesaturateForPlayer(sample)
            val hsl = PulseColorUtils.rgbToHsl(darkened)
            assertTrue(
                "Lightness should be bounded <= 0.17f for $sample (was ${hsl[2]})",
                hsl[2] <= 0.17f
            )
            assertTrue(
                "Saturation should be toned down <= 0.42f for $sample (was ${hsl[1]})",
                hsl[1] <= 0.42f
            )
            val whiteContrast = PulseColorUtils.contrastRatio(Color.White, darkened)
            assertTrue(
                "White text on darkened $sample must meet WCAG AA >= 4.5:1 (was $whiteContrast)",
                PulseColorUtils.meetsWcagAA(Color.White, darkened)
            )
        }
    }

    @Test
    fun darkenAndDesaturateForPlayer_preservesGrayscaleLowSaturation() {
        val gray = Color(0xFFAAAAAA)
        val darkened = PulseColorUtils.darkenAndDesaturateForPlayer(gray)
        val hsl = PulseColorUtils.rgbToHsl(darkened)
        assertTrue("Grayscale saturation should stay near 0 (was ${hsl[1]})", hsl[1] <= 0.02f)
    }

    @Test
    fun softGlowColor_boundsAlphaAndLightness() {
        val glow = PulseColorUtils.softGlowColor(Color(0xFFFFEE00), alpha = 0.34f)
        assertEquals(0.34f, glow.alpha, 0.01f)
        val hsl = PulseColorUtils.rgbToHsl(glow)
        assertTrue("Glow lightness should stay within [0.25, 0.49] (was ${hsl[2]})", hsl[2] in 0.25f..0.49f)
    }

    @Test
    fun motionTokens_respectReduceMotionAndStayFast() {
        assertTrue(PulseMotion.FastMs <= 150)
        assertTrue(PulseMotion.StandardMs <= 250)
        assertTrue(PulseMotion.SlowMs <= 300)
        assertEquals(0, PulseMotion.duration(PulseMotion.StandardMs, reduceMotion = true))
        assertEquals(PulseMotion.StandardMs, PulseMotion.duration(PulseMotion.StandardMs, reduceMotion = false))
    }
}
