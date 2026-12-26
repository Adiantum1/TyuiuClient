package com.example.tyuiuclient

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppThemeModeAndroidTest {
    @get:Rule val rule = createComposeRule()

    @Test fun preferenceRestoresAndOldBackupDoesNotOverwriteIt() {
        val real = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "theme-test-${UUID.randomUUID()}"
        val isolated = object : ContextWrapper(real) {
            override fun getSharedPreferences(n: String?, mode: Int): SharedPreferences = real.getSharedPreferences(name, mode)
        }
        try {
            val prefs = AppPrefs(isolated)
            assertEquals(AppThemeMode.DARK, prefs.themeMode)
            prefs.themeMode = AppThemeMode.SYSTEM
            assertEquals(AppThemeMode.SYSTEM, AppPrefs(isolated).themeMode)
            val old = SettingsBackup(listOf(TileType.COURSES), BackupAppearance(0, false, true, true, true, 0, 0))
            prefs.applySettingsBackup(SettingsBackupCodec.decode(SettingsBackupCodec.encode(old)), "")
            assertEquals(AppThemeMode.SYSTEM, AppPrefs(isolated).themeMode)
            val new = old.copy(appearance = old.appearance!!.copy(themeMode = AppThemeMode.LIGHT))
            prefs.applySettingsBackup(SettingsBackupCodec.decode(SettingsBackupCodec.encode(new)), "")
            assertEquals(AppThemeMode.LIGHT, AppPrefs(isolated).themeMode)
        } finally { real.deleteSharedPreferences(name) }
    }

    @Test fun themeSegmentsSwitchRealMaterialSurfacesAndRespondToSystemMode() {
        var selected by mutableStateOf(AppThemeMode.DARK)
        var systemDark by mutableStateOf(false)
        var surfaceIsLight = false
        var inkIsDark = false
        rule.setContent {
            TechTheme(darkTheme = selected.isDark(systemDark)) {
                val surface = MaterialTheme.colorScheme.surface
                val ink = MaterialTheme.colorScheme.onSurface
                SideEffect { surfaceIsLight = surface.luminance() > 0.45f; inkIsDark = ink.luminance() < 0.2f }
                ThemeModeSelector(selected) { selected = it }
            }
        }
        rule.runOnIdle { assertFalse(surfaceIsLight); assertFalse(inkIsDark) }
        rule.onNodeWithText("Светлая").performClick()
        rule.onNodeWithText("Светлая").assertIsSelected()
        rule.runOnIdle { assertTrue(surfaceIsLight); assertTrue(inkIsDark) }
        rule.onNodeWithText("Системная").performClick()
        rule.runOnIdle { assertTrue(surfaceIsLight); systemDark = true }
        rule.waitForIdle()
        rule.runOnIdle { assertFalse(surfaceIsLight); assertFalse(inkIsDark) }
    }
}