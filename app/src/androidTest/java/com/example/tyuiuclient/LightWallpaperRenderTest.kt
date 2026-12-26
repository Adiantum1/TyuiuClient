package com.example.tyuiuclient

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.ceil

@RunWith(AndroidJUnit4::class)
class LightWallpaperRenderTest {
    @get:Rule val rule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun lightThemePreservesWallpaperAcrossDashboardCapture() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        rule.setContent {
            TechTheme(darkTheme = false) {
                val backdrop = rememberDashboardBackdrop()
                Box(Modifier.size(280.dp).testTag("scene")) {
                    Box(Modifier.matchParentSize().then(backdrop.capture())) {
                        ColorScene()
                        ThemeWallpaperVeil(dark = false, bgMode = 1)
                    }
                    FrostedDashboardTile(TileType.COURSES, backdrop, solidFallback = false,
                        editMode = false, openEnabled = true, motion = Offset.Zero, motionScale = 1f,
                        onOpen = {}, onDelete = {}, modifier = Modifier.offset(40.dp, 40.dp).size(200.dp))
                }
            }
        }
        assertVisibleWallpaper()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun lightThemePreservesWallpaperAcrossSecondaryCapture() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        rule.setContent {
            TechTheme(darkTheme = false) {
                val backdrop = rememberSecondaryBackdrop()
                Box(Modifier.size(280.dp).testTag("scene")) {
                    Box(Modifier.matchParentSize().then(backdrop.capture())) {
                        ColorScene()
                        ThemeWallpaperVeil(dark = false, bgMode = 1)
                    }
                    CompositionLocalProvider(LocalSecondaryBackdrop provides backdrop) {
                        SecondaryGlassCard(Modifier.offset(40.dp, 40.dp).size(200.dp, 200.dp)) {
                            Spacer(Modifier.height(180.dp))
                        }
                    }
                }
            }
        }
        assertVisibleWallpaper()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun assertVisibleWallpaper() {
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag("scene").captureToImage().toPixelMap()
        fun samples(from: Float, to: Float, y: Float): List<Float> =
            ((pixels.width*from).toInt() until (pixels.width*to).toInt()).map {
                pixels[it, (pixels.height*y).toInt()].red
            }
        fun contrast(s: List<Float>) = s.maxOrNull()!! - s.minOrNull()!!
        val outside = samples(0.23f, 0.39f, 0.06f)
        val inside = samples(0.23f, 0.39f, 0.25f)
        val right = samples(0.61f, 0.77f, 0.25f)
        assertTrue("Gaps keep sharp stripe detail", contrast(outside) > 0.60f)
        assertTrue("Actual glass softens small stripe detail", contrast(inside) < 0.20f)
        assertTrue("Light glass still shows meaningful red/blue difference", inside.average() - right.average() > 0.12f)
    }

    @androidx.compose.runtime.Composable
    private fun BoxScope.ColorScene() {
        Canvas(Modifier.matchParentSize()) {
            val stripe = 4.dp.toPx()
            for (i in 0 until ceil(size.width/stripe).toInt()) {
                val x = i * stripe
                val left = x < size.width/2f
                val bright = i % 2 == 0
                val color = when {
                    left && bright -> Color(0xFFFF2020)
                    left -> Color(0xFF280404)
                    bright -> Color(0xFF2020FF)
                    else -> Color(0xFF040428)
                }
                drawRect(color, topLeft = Offset(x,0f), size = Size(stripe,size.height))
            }
        }
    }
}