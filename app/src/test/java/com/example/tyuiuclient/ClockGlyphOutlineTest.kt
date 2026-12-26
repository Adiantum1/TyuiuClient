package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class ClockGlyphOutlineTest {
    @Test fun adaptiveGlyphOutlineContrastsWithEveryFill() {
        for (c in listOf(Color.Black,Color.White,Color.Red,Color.Blue,Color.Green,Color.Yellow,
            Color(0xFFFB7185),Color(0xFF376DD0),Color(0xFF585858),Color(0xFF897C72))) {
            val ink = clockGlyphOutline(c)
            val a = ink.inner.luminance()
            val b = c.luminance()
            assertTrue((maxOf(a,b)+.05f)/(minOf(a,b)+.05f)>=4.5f)
            assertTrue(kotlin.math.abs(ink.outer.luminance()-a)>.9f)
        }
    }

    @Test fun strokeWidthsStayThinAndOuterIsHairline() {
        assertTrue(ClockInnerStroke.value in 2f..3f)
        assertTrue((ClockOuterStroke.value-ClockInnerStroke.value)/2f in .4f..1f)
    }
}