package com.example.tyuiuclient

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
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
class SecondaryGlassRenderTest {
    @get:Rule val rule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun sharedBackdropIsClippedToEachNativeCard() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val backdrop = rememberSecondaryBackdrop()
                Box(Modifier.size(280.dp).testTag("secondary-scene")) {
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
                    CompositionLocalProvider(LocalSecondaryBackdrop provides backdrop) {
                        SecondaryGlassCard(modifier = Modifier.offset(40.dp, 40.dp).size(200.dp, 80.dp)) {
                            Spacer(Modifier.height(64.dp))
                            Text("Первая")
                        }
                        SecondaryGlassCard(modifier = Modifier.offset(40.dp, 156.dp).size(200.dp, 80.dp)) {
                            Spacer(Modifier.height(64.dp))
                            Text("Вторая")
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag("secondary-scene").captureToImage().toPixelMap()
        fun redSamples(from: Float, to: Float, y: Float): List<Float> =
            ((pixels.width * from).toInt() until (pixels.width * to).toInt()).map {
                pixels[it, (pixels.height * y).toInt()].red
            }
        fun contrast(values: List<Float>) = values.maxOrNull()!! - values.minOrNull()!!
        assertTrue("Background in the gap stays sharp", contrast(redSamples(0.23f, 0.39f, 0.49f)) > 0.6f)
        for (y in listOf(0.22f, 0.62f)) {
            val left = redSamples(0.23f, 0.39f, y)
            val right = redSamples(0.61f, 0.77f, y)
            assertTrue("Frosted card must soften the actual background", contrast(left) < 0.14f)
            assertTrue("Frosted card retains aligned broad wallpaper colors", left.average() > right.average() + 0.04)
        }
    }

    @Test fun nestedPanelsPreserveReadableContentAndStatusLabels() {
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                SecondaryGlassCard {
                    SecondarySectionHeading("Расписание")
                    SecondaryGlassCard(frosted = false) {
                        Text("Лекция по математике")
                        SecondaryStatusChip("Добавлено", Color.Green)
                    }
                }
            }
        }
        rule.onNodeWithText("Расписание").assertExists()
        rule.onNodeWithText("Лекция по математике").assertExists()
        rule.onNodeWithText("Добавлено").assertExists()
    }
}
