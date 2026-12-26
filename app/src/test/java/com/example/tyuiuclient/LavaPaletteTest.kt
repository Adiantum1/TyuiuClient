package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test

class LavaPaletteTest {
    @Test fun threeStopWaxGradientHasExactEndpointsAndMiddle() {
        val colors = listOf(Color.Red, Color.Green, Color.Blue)
        assertEquals(Color.Red, LavaLampRaster.waxColor(colors, 0f))
        val middle = LavaLampRaster.waxColor(colors, 0.525f)
        assertTrue(middle.green > 0.99f && middle.red < 0.01f && middle.blue < 0.01f)
        assertEquals(Color.Blue, LavaLampRaster.waxColor(colors, 1f))
    }

    @Test fun allSixStopsAppearAlongWaxGradient() {
        val colors = listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Cyan, Color.Magenta)
        val samples = (0..1000).map { LavaLampRaster.waxColor(colors, it / 1000f) }
        for (color in colors) {
            assertTrue(samples.any {
                kotlin.math.abs(it.red - color.red) < 0.02f &&
                    kotlin.math.abs(it.green - color.green) < 0.02f &&
                    kotlin.math.abs(it.blue - color.blue) < 0.02f
            })
        }
    }
}