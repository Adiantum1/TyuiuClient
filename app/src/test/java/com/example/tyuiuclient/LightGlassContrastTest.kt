package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.*
import org.junit.Test

class LightGlassContrastTest {
    private fun blend(background: Color, foreground: Color, opacity: Float) = foreground.copy(alpha = opacity).compositeOver(background)

    private fun contrast(a: Color, b: Color): Float {
        val aa = a.luminance(); val bb = b.luminance()
        return (maxOf(aa, bb) + 0.05f) / (minOf(aa, bb) + 0.05f)
    }

    @Test fun mostOfTheActualBlurColorSurvivesOutsideLocalLabel() {
        val red = Color(0xFFFF2020)
        val blue = Color(0xFF2020FF)
        fun result(source: Color, opacity: Float): Color {
            val visibleWallpaper = blend(source, Color(0xFFF7FAFC), themeWallpaperVeilAlpha(false, 1))
            return blend(visibleWallpaper, LightGlassMatte, opacity)
        }
        for (opacity in listOf(LIGHT_DASHBOARD_GLASS_ALPHA, LIGHT_CHROME_GLASS_ALPHA, LIGHT_SECONDARY_GLASS_ALPHA)) {
            val left = result(red, opacity)
            val right = result(blue, opacity)
            assertTrue("Glass must preserve visible broad color, opacity $opacity", left.red - right.red > 0.32f)
            assertTrue(right.blue - left.blue > 0.32f)
        }
        assertTrue((1f-LIGHT_DASHBOARD_GLASS_ALPHA) / (1f-0.82f) > 2.8f)
    }

    @Test fun worstCaseBlackWallpaperHasReadableDirectGlyphsWithoutLabelPlate() {
        val darkest = blend(Color.Black, Color(0xFFF7FAFC), themeWallpaperVeilAlpha(false, 1))
        val tileMatte = lerp(LightGlassMatte, Color.Black, 0.035f)
        val tile = blend(blend(darkest, tileMatte, LIGHT_DASHBOARD_GLASS_ALPHA), Color.Black, 0.04f)
        // Test the actual unobscured .48 glass surface, without a label plate or halo.
        assertTrue("Title on glass ${contrast(tile, LightDashboardTitleInk)}", contrast(tile, LightDashboardTitleInk) >= 4.5f)
        assertTrue("Subtitle on glass ${contrast(tile, LightGlassSubtitleInk)}", contrast(tile, LightGlassSubtitleInk) >= 4.5f)
        val chrome = blend(blend(darkest, tileMatte, LIGHT_CHROME_GLASS_ALPHA), Color.Black, 0.035f)
        assertTrue("Header on glass ${contrast(chrome, LightGlassInk)}", contrast(chrome, LightGlassInk) >= 4.5f)
        assertTrue("Header subtitle ${contrast(chrome, Color(0xFF101A22))}", contrast(chrome, Color(0xFF101A22)) >= 4.5f)
        val secondaryMatte = lerp(LightGlassMatte, Color.Black, 0.075f)
        val card = blend(blend(darkest, secondaryMatte, LIGHT_SECONDARY_GLASS_ALPHA), Color.Black, 0.02f)
        assertTrue("Main ink contrast ${contrast(card, LightGlassInk)}", contrast(card, LightGlassInk) >= 4.5f)
        assertTrue(contrast(card, blend(card, LightGlassInk, 0.9f)) >= 4.5f)
        val accent = themeAccentForSurface(Color(0xFFFFCC00), dark = false)
        assertTrue("Accent contrast ${contrast(card, accent)}", contrast(card, accent) >= 4.5f)
    }
}