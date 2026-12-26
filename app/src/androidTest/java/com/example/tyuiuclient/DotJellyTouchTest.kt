package com.example.tyuiuclient

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DotJellyTouchTest {
    @get:Rule val rule = createComposeRule()

    @Test fun touchObserverDoesNotConsumeButtonTapOrListSwipe() {
        val input = DotJellyInput()
        var clicks = 0
        var firstVisible = { 0 }
        rule.setContent {
            val list = rememberLazyListState()
            firstVisible = { list.firstVisibleItemIndex }
            Column(Modifier.fillMaxSize().observeDotJellyTouches(input)) {
                Button(onClick = { clicks++ }) { Text("Открыть") }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("scroll"), state = list) {
                    items(100) { index -> Text("Строка $index", Modifier.height(64.dp)) }
                }
            }
        }
        rule.onNodeWithText("Открыть").performTouchInput { click() }
        rule.runOnIdle {
            assertEquals(1, clicks)
            assertTrue(input.started.any { it >= 0f })
        }
        rule.onNodeWithTag("scroll").performTouchInput { swipeUp() }
        rule.runOnIdle { assertTrue(firstVisible() > 0) }
    }
}