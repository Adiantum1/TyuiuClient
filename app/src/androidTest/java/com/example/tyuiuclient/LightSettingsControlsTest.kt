package com.example.tyuiuclient

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LightSettingsControlsTest {
    @get:Rule val rule = createComposeRule()

    @Test fun greetingCaptionIsSeparateFromEditableFieldAndRetainsEditing() {
        val name = mutableStateOf("Test")
        rule.setContent {
            TechTheme(darkTheme = false) { SettingsGreetingField(name.value, { name.value = it }, "Александр") }
        }
        val caption = rule.onNodeWithText("По умолчанию: Александр").fetchSemanticsNode().boundsInRoot
        val field = rule.onNode(hasSetTextAction())
        val bounds = field.fetchSemanticsNode().boundsInRoot
        assertTrue("Caption must not cut across the field border", caption.bottom <= bounds.top + 1f)
        field.performTextReplacement("Новое имя")
        rule.runOnIdle { assertEquals("Новое имя", name.value) }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun scheduleFilterSelectionKeepsExistingBoundsAndShowsLightSurface() {
        val subgroup = mutableStateOf("all")
        rule.setContent {
            TechTheme(AppAccentPalette(Color(0xFF38BDF8), Color(0xFFFB7185)), darkTheme = false) {
                Box(Modifier.fillMaxSize().background(Color(0xFF182A35)).testTag("schedule-scene")) {
                    ScheduleScreen(diffChanges = emptyList(), title = "Расписание", schedule = emptyList(),
                        isLoading = false, errorText = null, bgMode = 1, subgroupFilter = subgroup.value,
                        onSubgroupFilterChange = { subgroup.value = it }, onBack = {}, onRefresh = {}, onClearDiff = {})
                }
            }
        }
        val filter = rule.onNodeWithText("1 подгр.")
        val prior = filter.getUnclippedBoundsInRoot()
        filter.performClick().assertIsSelected()
        rule.runOnIdle { assertEquals("1", subgroup.value) }
        val after = filter.getUnclippedBoundsInRoot()
        assertEquals(prior, after)
        val scene = rule.onNodeWithTag("schedule-scene")
        val map = scene.captureToImage().toPixelMap()
        val bounds = filter.fetchSemanticsNode().boundsInRoot
        val origin = scene.fetchSemanticsNode().boundsInRoot
        val sampleX = ((bounds.left+bounds.right)/2f-origin.left).toInt()
        val sampleY = (bounds.top-origin.top + bounds.height*0.17f).toInt()
        assertTrue("Selected chip has a visible pale colored surface", map[sampleX,sampleY].luminance() > 0.35f)
    }
}