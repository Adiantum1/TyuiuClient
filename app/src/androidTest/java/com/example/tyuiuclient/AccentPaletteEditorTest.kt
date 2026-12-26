package com.example.tyuiuclient

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccentPaletteEditorTest {
    @get:Rule val rule = createComposeRule()

    @Test fun changingHarmonyRequiresConfirmationAndManualKeepsGeneratedColors() {
        val starting = listOf(0xFFDC3040.toInt(), 0xFF2277DD.toInt())
        val config = mutableStateOf(AccentPaletteConfig(starting))
        rule.setContent {
            TechTheme(config.value.toPalette(), darkTheme = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    AccentPaletteEditor(config.value) { config.value = it }
                }
            }
        }
        rule.onNodeWithContentDescription("Добавить цвет").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(3, config.value.colors.size) }
        rule.onNodeWithText("Тетрада").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(AccentHarmony.MANUAL, config.value.mode) }
        rule.onNodeWithText("Продолжить").performClick()
        rule.runOnIdle {
            assertEquals(4, config.value.colors.size)
            assertEquals(starting[0], config.value.colors[0])
            assertEquals(AccentHarmony.TETRAD, config.value.mode)
        }
        val generated = config.value.colors.toList()
        rule.onNodeWithText("Ручной").performScrollTo().performClick()
        rule.runOnIdle {
            assertEquals(generated, config.value.colors)
            assertEquals(AccentHarmony.MANUAL, config.value.mode)
        }
    }

    @Test fun editorIsSeparateAndOpeningDoesNotDisableAutomaticPalette() {
        val starting = listOf(0xFFDC3040.toInt(), 0xFF2277DD.toInt())
        val config = mutableStateOf(AccentPaletteConfig(starting))
        val auto = mutableStateOf(true)
        val open = mutableStateOf(false)
        rule.setContent {
            TechTheme(config.value.toPalette(), darkTheme = false) {
                if (open.value) AccentPaletteScreen(
                    config.value, auto.value, { auto.value = it },
                    { config.value = it; auto.value = false }, { open.value = false }
                ) else AccentPaletteSettingsRow(config.value) { open.value = true }
            }
        }
        rule.onNodeWithText("Цветовая гармония").assertDoesNotExist()
        rule.onNodeWithText("Редактор цветов").performClick()
        rule.onNodeWithText("Цветовая гармония").assertExists()
        rule.runOnIdle { assertTrue(auto.value); assertEquals(starting, config.value.colors) }
        rule.onNodeWithContentDescription("Добавить цвет").performScrollTo().performClick()
        rule.runOnIdle { assertFalse(auto.value); assertEquals(3, config.value.colors.size) }
        rule.onNodeWithContentDescription("Назад").performClick()
        rule.onNodeWithText("Цветовая гармония").assertDoesNotExist()
        rule.onNodeWithText("Редактор цветов").assertExists()
    }
}