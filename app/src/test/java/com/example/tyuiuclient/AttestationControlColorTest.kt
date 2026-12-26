package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class AttestationControlColorTest {
    private fun contrast(a: Color, b: Color): Float {
        val aa = a.luminance(); val bb = b.luminance()
        return (maxOf(aa, bb) + 0.05f) / (minOf(aa, bb) + 0.05f)
    }

    @Test fun selectedLightChipHasVisibleMatteSurfaceOverBlackAndBrightWallpaper() {
        for (accent in listOf(Color.Black, Color.White, Color(0xFF38BDF8), Color(0xFF10B981), Color(0xFFFB7185), Color(0xFFF59E0B))) {
            val selected = attestationLightSelectedContainer(accent)
            assertEquals(0.88f, selected.alpha, 0.005f)
            for (wallpaper in listOf(Color.Black, Color.White, Color(0xFF2020FF), Color(0xFFFF2020))) {
                val surface = selected.compositeOver(wallpaper)
                assertTrue("Readable chip text over $wallpaper (accent $accent)", contrast(LightGlassInk, surface) >= 4.5f)
                assertTrue("Readable existing destructive icon", contrast(Color(0xFF65121D), surface) >= 4.5f)
            }
        }
        val tinted = attestationLightSelectedContainer(Color(0xFF38BDF8))
        assertTrue("Selection uses the visible raw accent, not nearly black UI ink", tinted.blue - tinted.red > 0.03f)
    }
}