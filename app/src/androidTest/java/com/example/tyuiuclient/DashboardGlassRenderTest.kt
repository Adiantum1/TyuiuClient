package com.example.tyuiuclient

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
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
class DashboardGlassRenderTest {
    @get:Rule val rule = createComposeRule()

    @Test fun foregroundSemanticsAndExistingTileActionsArePreserved() {
        var opened = 0
        var deleted = 0
        var edit = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                FrostedDashboardTile(
                    tile = TileType.DOCUMENTS, backdrop = null, solidFallback = true,
                    editMode = edit.value, openEnabled = true, motion = Offset.Zero, motionScale = 1f,
                    onOpen = { opened++ }, onDelete = { deleted++ }, modifier = Modifier.size(170.dp)
                )
            }
        }
        // Only the foreground label contributes accessibility text, despite bevel copies.
        rule.onAllNodesWithText(TileType.DOCUMENTS.title).assertCountEquals(1)
        rule.onNodeWithText(TileType.DOCUMENTS.title).performClick()
        rule.runOnIdle { assertEquals(1, opened); edit.value = true }
        rule.onNodeWithContentDescription("Удалить плитку ${TileType.DOCUMENTS.title}").performClick()
        rule.runOnIdle { assertEquals(1, deleted); assertEquals(1, opened) }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun actualBackdropBlurSoftensOnlyTheTileAndRetainsLowFrequencyColor() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val backdrop = rememberDashboardBackdrop()
                Box(Modifier.size(280.dp, 280.dp).testTag("glass-scene")) {
                    Canvas(Modifier.matchParentSize().then(backdrop.capture())) {
                        val stripe = 4.dp.toPx()
                        for (i in 0 until ceil(size.width / stripe).toInt()) {
                            val x = i * stripe
                            val left = x < size.width / 2f
                            val bright = i % 2 == 0
                            val color = when {
                                left && bright -> Color(0xFFFF3636)
                                left -> Color(0xFF200303)
                                bright -> Color(0xFF3636FF)
                                else -> Color(0xFF030320)
                            }
                            drawRect(color, topLeft = Offset(x, 0f), size = Size(stripe, size.height))
                        }
                    }
                    FrostedDashboardTile(
                        tile = TileType.DOCUMENTS, backdrop = backdrop, solidFallback = false,
                        editMode = false, openEnabled = true, motion = Offset.Zero, motionScale = 1f,
                        onOpen = {}, onDelete = {},
                        modifier = Modifier.offset(40.dp, 40.dp).size(200.dp)
                    )
                }
            }
        }
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag("glass-scene").captureToImage().toPixelMap()
        fun redSamples(from: Float, to: Float, y: Float): List<Float> =
            ((pixels.width * from).toInt() until (pixels.width * to).toInt()).map {
                pixels[it, (pixels.height * y).toInt()].red
            }
        fun contrast(values: List<Float>) = values.maxOrNull()!! - values.minOrNull()!!
        val outside = redSamples(0.23f, 0.39f, 0.085f)
        // Sample an empty portion of the tile above the title, clear of the rounded edges.
        val inside = redSamples(0.23f, 0.39f, 0.215f)
        assertTrue("Wallpaper outside the tile must stay sharp", contrast(outside) > 0.6f)
        assertTrue("Tile must visibly soften the wallpaper rather than just tint it", contrast(inside) < 0.16f)
        val leftMean = inside.average()
        val rightMean = redSamples(0.61f, 0.77f, 0.215f).average()
        assertTrue("The frosted tile must preserve the sampled wallpaper's broad color differences", leftMean > rightMean + 0.06)
    }
}
