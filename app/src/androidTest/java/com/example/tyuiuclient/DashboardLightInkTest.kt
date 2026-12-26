package com.example.tyuiuclient

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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

@RunWith(AndroidJUnit4::class)
class DashboardLightInkTest {
    @get:Rule val rule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun tileLettersHaveNoRectangularTextBackdrop() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        rule.setContent {
            TechTheme(darkTheme = false) {
                val backdrop = rememberDashboardBackdrop()
                Box(Modifier.size(220.dp).testTag("ink-scene")) {
                    Canvas(Modifier.matchParentSize().then(backdrop.capture())) { drawRect(Color(0xFF18283C)) }
                    FrostedDashboardTile(TileType.ATTESTATION, backdrop, solidFallback = false,
                        editMode = false, openEnabled = true, motion = Offset.Zero, motionScale = 1f,
                        onOpen = {}, onDelete = {}, modifier = Modifier.offset(20.dp,20.dp).size(180.dp).testTag("ink-tile"))
                }
            }
        }
        rule.onAllNodesWithText(TileType.ATTESTATION.title).assertCountEquals(1)
        val scene = rule.onNodeWithTag("ink-scene")
        val image = scene.captureToImage().toPixelMap()
        val origin = scene.fetchSemanticsNode().boundsInRoot
        val tile = rule.onNodeWithTag("ink-tile").fetchSemanticsNode().boundsInRoot
        fun sample(x: Float, y: Float) = image[(tile.left-origin.left+tile.width*x).toInt(),
            (tile.top-origin.top+tile.height*y).toInt()].red
        // The text group is centered. Sample horizontally within its former rectangular
        // underlay but well away from every glyph, versus the adjacent uniform glass.
        for (y in listOf(0.47f, 0.51f, 0.55f)) {
            assertEquals("Only glyphs, not an illuminated bounding rectangle", sample(0.03f,y), sample(0.14f,y), 0.09f)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun clockContentDoesNotHaveSeparateLightSticker() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        rule.setContent {
            TechTheme(darkTheme = false) {
                val backdrop = rememberDashboardBackdrop()
                Box(Modifier.size(300.dp,180.dp).testTag("clock-scene")) {
                    Canvas(Modifier.matchParentSize().then(backdrop.capture())) { drawRect(Color(0xFF18283C)) }
                    Column(Modifier.fillMaxWidth()) {
                        DashboardClockPanel(light = true, backdrop = backdrop, solidFallback = false, motion = Offset.Zero) {
                            Box(Modifier.size(150.dp,40.dp), contentAlignment = Alignment.Center) { Text("12:00") }
                        }
                    }
                }
            }
        }
        val scene = rule.onNodeWithTag("clock-scene")
        val image = scene.captureToImage().toPixelMap()
        val origin = scene.fetchSemanticsNode().boundsInRoot
        val panel = rule.onNodeWithTag("dashboard-light-clock").fetchSemanticsNode().boundsInRoot
        fun sample(x: Float) = image[(panel.left-origin.left+panel.width*x).toInt(),
            (panel.top-origin.top+panel.height*0.5f).toInt()].red
        assertEquals("Clock label region should not brighten the glass outside the glyphs", sample(0.15f), sample(0.27f), 0.09f)
    }
}