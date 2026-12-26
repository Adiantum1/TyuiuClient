package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class LightAccentHueTest {
    private val colors = listOf(Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFF10B981), Color(0xFFFB7185), Color(0xFFF59E0B), Color(0xFFFDE047))
    private fun contrast(a: Color, b: Color) = (maxOf(a.luminance(), b.luminance()) + 0.05f) / (minOf(a.luminance(), b.luminance()) + 0.05f)
    private fun hueDistance(a: Float, b: Float): Float = min(abs(a-b), 360f-abs(a-b))

    @Test fun lightAccentRetainsHueAndSaturationAtEachContrastRole() {
        for (c in colors) {
            val source = accentHsv(c)
            val ink = themeAccentForSurface(c, false)
            val clock = lightClockAccent(c)
            val button = lightControlAccent(c)
            for (tone in listOf(ink, clock, button)) {
                val hsv = accentHsv(tone)
                assertTrue("source $source, result $hsv", hueDistance(hsv.hue, source.hue) < 4f)
                assertTrue("tone should be clean and saturated: $hsv", hsv.saturation >= source.saturation - 0.025f)
            }
            assertTrue(ink.luminance() <= 0.015f)
            assertTrue(clock.luminance() > ink.luminance())
            assertTrue(button.luminance() > clock.luminance())
            assertTrue(contrast(Color.White, button) >= 4.5f)
            assertEquals(c, themeAccentForSurface(c, true))
        }
        val neutral = accentHsv(themeAccentForSurface(Color.Gray, false))
        assertTrue(neutral.saturation < 0.01f)
    }

    @Test fun filterAndLogoutTextRemainReadableOnActualDarkOrBrightBackground() {
        for (raw in colors + listOf(Color.Black, Color.White)) {
            for (background in listOf(Color.Black, Color.White, Color(0xFF2020FF), Color(0xFFAA0020))) {
                val selected = lightScheduleFilterFill(raw, true).compositeOver(background)
                val inactive = lightScheduleFilterFill(raw, false).compositeOver(background)
                assertTrue("selected $raw on $background", contrast(LightGlassInk, selected) >= 4.5f)
                assertTrue(contrast(LightGlassInk, inactive) >= 4.5f)
                assertTrue(contrast(lightControlAccent(raw), selected) >= 3f)
                assertTrue(contrast(LightLogoutInk, LightLogoutFill.compositeOver(background)) >= 4.5f)
            }
            assertEquals(0.90f, lightScheduleFilterFill(raw, true).alpha, 0.005f)
            assertEquals(0.78f, lightScheduleFilterFill(raw, false).alpha, 0.005f)
        }
    }

    @Test fun vividLargeClockMaintainsContrastOverDarkestChrome() {
        val darkWallpaper = Color(0xFFF7FAFC).copy(alpha = 0.12f).compositeOver(Color.Black)
        val darkMatte = lerp(LightGlassMatte, Color.Black, 0.035f)
        val panel = Color.Black.copy(alpha = 0.035f).compositeOver(darkMatte.copy(alpha = LIGHT_CHROME_GLASS_ALPHA).compositeOver(darkWallpaper))
        for (raw in colors) assertTrue("large clock on darkest chrome ${contrast(lightClockAccent(raw), panel)}", contrast(lightClockAccent(raw), panel) >= 3f)
    }
}