package com.example.tyuiuclient

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DashboardClockOutlineTest {
    @get:Rule val rule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun clockOutlineIsGlyphOnlyAndMatchesOriginalBounds() {
        val foreground = Color(0xFFFB7185)
        val time = "14:47:29"
        rule.setContent {
            TechTheme {
                Column(Modifier.width(310.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(100.dp).testTag("clock-scene"), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.matchParentSize()) {
                            drawRect(Color(0xFFFFDA35), size = Size(size.width / 2f, size.height))
                            drawRect(Color(0xFF0D1526), topLeft = Offset(size.width / 2f,0f), size = Size(size.width / 2f, size.height))
                        }
                        DashboardOutlinedClock(time, foreground, light = false, modifier = Modifier.testTag("outlined"))
                    }
                    Text(time, Modifier.testTag("plain"), fontSize = 44.sp, fontWeight = FontWeight.Bold,
                        style = LocalTextStyle.current, color = foreground)
                }
            }
        }
        val outline = rule.onNodeWithTag("outlined")
        val plain = rule.onNodeWithTag("plain")
        assertEquals(plain.fetchSemanticsNode().boundsInRoot.width, outline.fetchSemanticsNode().boundsInRoot.width, 1f)
        assertEquals(plain.fetchSemanticsNode().boundsInRoot.height, outline.fetchSemanticsNode().boundsInRoot.height, 1f)
        rule.onAllNodesWithText(time).assertCountEquals(2) // only the two actual labels
        val scene = rule.onNodeWithTag("clock-scene")
        val pixels = scene.captureToImage().toPixelMap()
        val bounds = outline.fetchSemanticsNode().boundsInRoot
        val origin = scene.fetchSemanticsNode().boundsInRoot
        var nearBlack = 0; var nearWhite = 0; var fill = 0
        for (y in (bounds.top-origin.top).toInt() until (bounds.bottom-origin.top).toInt()) {
            for (x in (bounds.left-origin.left).toInt() until (bounds.right-origin.left).toInt()) {
                val c=pixels[x,y]
                if(c.red<.025f&&c.green<.025f&&c.blue<.025f) nearBlack++
                if(c.red>.68f&&c.green>.68f&&c.blue>.68f) nearWhite++
                if(c.red>.90f&&c.green in .38f.. .55f&&c.blue in .43f.. .62f) fill++
            }
        }
        assertTrue("Dark outline",nearBlack>5)
        assertTrue("Contrasting outer edge",nearWhite>5)
        assertTrue("Original pink preserved",fill>10)
        assertTrue(pixels[3,3].red>.95f)
    }
}