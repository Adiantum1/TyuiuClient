package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.*
import org.junit.Test

class SecondaryGlassTest {
    @Test fun sharedBlurUsesQuarterOfTheOriginalPixelArea() {
        assertEquals(IntSize(540, 1170), secondaryRasterSize(IntSize(1080, 2340)))
        assertEquals(IntSize(541, 1171), secondaryRasterSize(IntSize(1081, 2341)))
        assertEquals(IntSize(1, 1), secondaryRasterSize(IntSize.Zero))
    }

    @Test fun semanticChipInkIsAdaptedForBothSurfaces() {
        val darkInk = secondaryBadgeInk(Color(0xFF0A4020), lightSurface = false)
        val lightInk = secondaryBadgeInk(Color(0xFFF9E477), lightSurface = true)
        assertTrue(darkInk.luminance() >= 0.44f)
        assertTrue(lightInk.luminance() <= 0.11f)
        assertEquals(1f, darkInk.alpha, 0.001f)
        assertEquals(1f, lightInk.alpha, 0.001f)
    }

    @Test fun adaptedSemanticChipsRetainTheirColorIdentity() {
        val green = secondaryBadgeInk(Color(0xFF10B981), false)
        val amber = secondaryBadgeInk(Color(0xFFE9B56A), false)
        assertTrue(green.green > green.red)
        assertTrue(amber.red > amber.blue)
        assertTrue(green.green > green.blue)
    }
}
