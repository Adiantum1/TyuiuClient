package com.example.tyuiuclient

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
class SecondaryFloatingToolbarTest {
    @get:Rule val rule = createComposeRule()

    @Test fun filesToolbarAndMajorCardsHaveEqualSideAndVerticalGaps() {
        var backClicks = 0
        var refreshClicks = 0
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Scaffold(containerColor = Color.Transparent, topBar = {
                    SecondaryFloatingTopBar("Личные файлы", onBack = { backClicks++ }, actions = {
                        IconButton(onClick = { refreshClicks++ }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                        }
                    })
                }) { padding ->
                    LazyColumn(
                        Modifier.fillMaxSize().padding(padding),
                        contentPadding = secondaryListPadding(),
                        verticalArrangement = Arrangement.spacedBy(SecondaryMajorGap)
                    ) {
                        item {
                            SecondaryGlassCard(modifier = Modifier.fillMaxWidth().height(64.dp).testTag("quota-card")) {
                                Text("Место")
                            }
                        }
                        item {
                            SecondaryGlassCard(modifier = Modifier.fillMaxWidth().height(64.dp).testTag("folder-card")) {
                                Text("Папка")
                            }
                        }
                    }
                }
            }
        }
        val toolbar = rule.onNodeWithTag("secondary-floating-toolbar").getUnclippedBoundsInRoot()
        val quota = rule.onNodeWithTag("quota-card").getUnclippedBoundsInRoot()
        val folder = rule.onNodeWithTag("folder-card").getUnclippedBoundsInRoot()
        assertEquals(toolbar.left.value, quota.left.value, 1f)
        assertEquals(toolbar.right.value, quota.right.value, 1f)
        assertEquals(16f, (quota.top - toolbar.bottom).value, 1f)
        assertEquals(16f, (folder.top - quota.bottom).value, 1f)
        rule.onNodeWithContentDescription("Назад").performClick()
        rule.onNodeWithContentDescription("Обновить").performClick()
        rule.runOnIdle {
            assertEquals(1, backClicks)
            assertEquals(1, refreshClicks)
        }
    }
}
