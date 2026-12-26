package com.example.tyuiuclient

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DashboardLightChromeTest {
    @get:Rule val rule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun lightDashboardUsesRoundedSeparatedChromeWithoutChangingTileActions() {
        val dark = mutableStateOf(false)
        var profileOpens = 0
        var settingsOpens = 0
        var opened: TileType? = null
        rule.setContent {
            TechTheme(darkTheme = dark.value) {
                val backdrop = if (Build.VERSION.SDK_INT >= 31) rememberDashboardBackdrop() else null
                Box(Modifier.fillMaxSize().testTag("dashboard-scene")) {
                    Canvas(Modifier.matchParentSize().then(backdrop?.capture() ?: Modifier)) { drawRect(Color(0xFF14253B)) }
                    DashboardScreen(activeAccountId = "isolated-dashboard-test", splashesEnabled = false,
                        avatarVersion = 0L, fullName = "Тест", customName = "Тест", group = "Группа",
                        tiles = listOf(TileType.COURSES), schedule = emptyList(), bgMode = 1,
                        backdrop = backdrop, parallaxTilt = Offset.Zero, savedAccountsCount = 1,
                        onEditGroup = {}, onTilesChange = {}, onOpenTile = { opened = it },
                        onOpenLayout = { settingsOpens++ }, onOpenAccountSwitcher = { profileOpens++ })
                }
            }
        }
        val h = rule.onNodeWithTag("dashboard-light-header").getUnclippedBoundsInRoot()
        val clock = rule.onNodeWithTag("dashboard-light-clock").getUnclippedBoundsInRoot()
        val tile = rule.onNodeWithTag("dashboard-tile-COURSES").getUnclippedBoundsInRoot()
        assertEquals(h.left.value, clock.left.value, 1f)
        assertEquals(clock.left.value, tile.left.value, 1f)
        assertEquals(16f, (clock.top - h.bottom).value, 1f)
        assertEquals(16f, (tile.top - clock.bottom).value, 1f)
        assertEquals((tile.right-tile.left).value, (tile.bottom-tile.top).value, 1f)

        val scene = rule.onNodeWithTag("dashboard-scene")
        val origin = scene.fetchSemanticsNode().boundsInRoot
        val pix = scene.captureToImage().toPixelMap()
        for (tag in listOf("dashboard-light-header", "dashboard-light-clock", "dashboard-tile-COURSES")) {
            val bounds = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val x = (bounds.left - origin.left).toInt()
            val y = (bounds.top - origin.top).toInt()
            val centerX = ((bounds.left+bounds.right)/2f - origin.left).toInt()
            // Top-left corner of every rounded surface must show the wallpaper, not a flat white rectangle.
            assertTrue("$tag must expose the wallpaper at its corner", pix[x+1,y+1].red < 0.35f)
            assertTrue("$tag must have a light glass face", pix[centerX,y+4].red > 0.55f)
        }
        rule.onNodeWithText("Тест").performClick()
        rule.onNodeWithContentDescription("Настройки").performClick()
        rule.onNodeWithTag("dashboard-tile-COURSES").performClick()
        rule.runOnIdle {
            assertEquals(1, profileOpens); assertEquals(1, settingsOpens); assertEquals(TileType.COURSES, opened)
            dark.value = true
        }
        rule.onNodeWithTag("dashboard-light-header").assertDoesNotExist()
        rule.onNodeWithTag("dashboard-light-clock").assertDoesNotExist()
        rule.onNodeWithTag("dashboard-tile-COURSES").assertExists()
    }
}