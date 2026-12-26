package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class AccentHarmonyTest {
    private val base = 0xFFE64020.toInt()
    @Test fun canonicalHueAnglesAndCounts() {
        for ((mode, angles) in listOf(
            AccentHarmony.CONTRAST to listOf(0f, 180f),
            AccentHarmony.TRIAD to listOf(0f, 120f, 240f),
            AccentHarmony.TETRAD to listOf(0f, 33f, 180f, 213f)
        )) {
            val result = generateAccentHarmony(base, mode, 6, 33f)
            assertEquals(base, result.first())
            assertEquals(angles.size, result.size)
            val h = accentHsv(Color(base)).hue
            result.zip(angles).forEach { (c, a) ->
                val d = (accentHsv(Color(c)).hue - h - a + 540f) % 360f - 180f
                assertTrue(abs(d) < 1f)
            }
        }
    }

    @Test fun monochromeVariesValuesAndPreservesHue() {
        val result = generateAccentHarmony(base, AccentHarmony.MONO, 6, 60f)
        assertEquals(6, result.distinct().size)
        val hue = accentHsv(Color(base)).hue
        assertTrue(result.all { abs(accentHsv(Color(it)).hue - hue) < 3f })
        assertEquals(base, result.first())
    }

    @Test fun hexValidationAndPaletteLimits() {
        assertEquals(base, parseAccentHex("#e64020"))
        assertEquals("#E64020", formatAccentHex(base))
        assertEquals(base, parseAccentHex("E64020"))
        listOf("", "#fff", "#0000FF00", "0x123456", "#GGGGGG", "#FFFFF ", "-12345").forEach {
            assertNull(parseAccentHex(it))
        }
        assertTrue(runCatching { AccentPaletteConfig(listOf(base)) }.isFailure)
        assertTrue(runCatching { AccentPaletteConfig(List(7) { base }) }.isFailure)
        assertTrue(runCatching { AccentPaletteConfig(List(2) { base }, AccentHarmony.TRIAD) }.isFailure)
        assertEquals(List(6) { Color(base) }, AccentPaletteConfig(List(6) { base }).toPalette().colors)
    }

    @Test fun darkCustomInkHandlesBlackBlueAndPreservesVividColors() {
        listOf(Color.Black, Color.Blue, Color(0xFF150800)).forEach {
            assertTrue(darkManualPaletteInk(it).luminance() >= 0.229f)
        }
        assertEquals(Color.Cyan, darkManualPaletteInk(Color.Cyan))
    }
}