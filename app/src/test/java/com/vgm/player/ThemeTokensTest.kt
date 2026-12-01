package com.vgm.player

import androidx.compose.ui.graphics.Color
import com.vgm.player.ui.theme.VgmBlackExtendedColors
import com.vgm.player.ui.theme.VgmColorUtils
import com.vgm.player.ui.theme.VgmDarkGrayExtendedColors
import com.vgm.player.ui.theme.VgmExtendedColors
import com.vgm.player.ui.theme.VgmLightExtendedColors
import com.vgm.player.ui.theme.VgmMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTokensTest {

    @Test
    fun contrastRatio_whiteOnBlack_isMaximum() {
        val ratio = VgmColorUtils.contrastRatio(Color.White, Color.Black)
        assertTrue("Expected ~21:1 contrast, got $ratio", ratio >= 20.9f)
        assertEquals(1f, VgmColorUtils.contrastRatio(Color.Black, Color.Black), 0.01f)
    }

    @Test
    fun allThemePresets_meetWcagAA_forPrimaryAndSecondaryTextOnAllSurfaces() {
        val presets: List<Pair<String, VgmExtendedColors>> = listOf(
            "Black" to VgmBlackExtendedColors,
            "DarkGray" to VgmDarkGrayExtendedColors,
            "Light" to VgmLightExtendedColors
        )

        presets.forEach { (name, palette) ->
            val surfaces = listOf(
                "background" to palette.background,
                "surface" to palette.surface,
                "surfaceElevated" to palette.surfaceElevated
            )

            surfaces.forEach { (surfaceName, bg) ->
                val primaryRatio = VgmColorUtils.contrastRatio(palette.textPrimary, bg)
                assertTrue(
                    "$name textPrimary on $surfaceName must be >= 4.5:1 (was $primaryRatio)",
                    VgmColorUtils.meetsWcagAA(palette.textPrimary, bg)
                )

                val secondaryRatio = VgmColorUtils.contrastRatio(palette.textSecondary, bg)
                assertTrue(
                    "$name textSecondary on $surfaceName must be >= 4.5:1 (was $secondaryRatio)",
                    VgmColorUtils.meetsWcagAA(palette.textSecondary, bg)
                )
            }

            assertTrue(
                "$name onAccent on accent must meet WCAG AA",
                VgmColorUtils.meetsWcagAA(palette.onAccent, palette.accent)
            )
            assertTrue(
                "$name snackbarContent on snackbarBackground must meet WCAG AA",
                VgmColorUtils.meetsWcagAA(palette.snackbarContent, palette.snackbarBackground)
            )
            assertTrue(
                "$name pillSelectedContent on pillSelected must meet WCAG AA",
                VgmColorUtils.meetsWcagAA(palette.pillSelectedContent, palette.pillSelected)
            )
            assertTrue(
                "$name pillUnselectedContent on pillUnselected must meet WCAG AA",
                VgmColorUtils.meetsWcagAA(palette.pillUnselectedContent, palette.pillUnselected)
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
            val darkened = VgmColorUtils.darkenAndDesaturateForPlayer(sample)
            val hsl = VgmColorUtils.rgbToHsl(darkened)
            assertTrue(
                "Lightness should be bounded <= 0.17f for $sample (was ${hsl[2]})",
                hsl[2] <= 0.17f
            )
            assertTrue(
                "Saturation should be toned down <= 0.42f for $sample (was ${hsl[1]})",
                hsl[1] <= 0.42f
            )
            val whiteContrast = VgmColorUtils.contrastRatio(Color.White, darkened)
            assertTrue(
                "White text on darkened $sample must meet WCAG AA >= 4.5:1 (was $whiteContrast)",
                VgmColorUtils.meetsWcagAA(Color.White, darkened)
            )
        }
    }

    @Test
    fun darkenAndDesaturateForPlayer_preservesGrayscaleLowSaturation() {
        val gray = Color(0xFFAAAAAA)
        val darkened = VgmColorUtils.darkenAndDesaturateForPlayer(gray)
        val hsl = VgmColorUtils.rgbToHsl(darkened)
        assertTrue("Grayscale saturation should stay near 0 (was ${hsl[1]})", hsl[1] <= 0.02f)
    }

    @Test
    fun softGlowColor_boundsAlphaAndLightness() {
        val glow = VgmColorUtils.softGlowColor(Color(0xFFFFEE00), alpha = 0.34f)
        assertEquals(0.34f, glow.alpha, 0.01f)
        val hsl = VgmColorUtils.rgbToHsl(glow)
        assertTrue("Glow lightness should stay within [0.25, 0.49] (was ${hsl[2]})", hsl[2] in 0.25f..0.49f)
    }

    @Test
    fun motionTokens_respectReduceMotionAndStayFast() {
        assertTrue(VgmMotion.FastMs <= 150)
        assertTrue(VgmMotion.StandardMs <= 250)
        assertTrue(VgmMotion.SlowMs <= 300)
        assertEquals(0, VgmMotion.duration(VgmMotion.StandardMs, reduceMotion = true))
        assertEquals(VgmMotion.StandardMs, VgmMotion.duration(VgmMotion.StandardMs, reduceMotion = false))
    }
}
