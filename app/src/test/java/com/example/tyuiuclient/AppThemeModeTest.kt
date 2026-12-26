package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class AppThemeModeTest {
    @Test fun allThreeModesResolveAgainstBothSystemModes() {
        assertFalse(AppThemeMode.LIGHT.isDark(false)); assertFalse(AppThemeMode.LIGHT.isDark(true))
        assertTrue(AppThemeMode.DARK.isDark(false)); assertTrue(AppThemeMode.DARK.isDark(true))
        assertFalse(AppThemeMode.SYSTEM.isDark(false)); assertTrue(AppThemeMode.SYSTEM.isDark(true))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStored(null))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromStored("unknown"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStored("system"))
    }

    @Test fun portableThemeRoundTripsAndOldBackupOmitsTheme() {
        val old = SettingsBackup(listOf(TileType.COURSES),
            BackupAppearance(0, false, true, true, true, 0xFFAABBCC.toInt(), 0xFF223344.toInt()))
        val legacyAppearance = SettingsBackupCodec.decode(SettingsBackupCodec.encode(old))
        assertNull(legacyAppearance.appearance!!.themeMode)
        for (mode in AppThemeMode.entries) {
            val next = old.copy(appearance = old.appearance!!.copy(themeMode = mode))
            val json = SettingsBackupCodec.encode(next)
            assertTrue(json.contains("\"themeMode\": \"${mode.id}\""))
            assertEquals(next, SettingsBackupCodec.decode(json))
            assertThrows(IllegalArgumentException::class.java) {
                SettingsBackupCodec.decode(json.replace("\"themeMode\": \"${mode.id}\"", "\"themeMode\": \"invalid\""))
            }
        }
        assertNull(SettingsBackupCodec.decode("""{"tiles":["COURSES"]}""").appearance)
    }

    @Test fun lightAccentInkIsReadableWithoutChangingStoredHueOrDarkTheme() {
        for (color in listOf(Color.White, Color(0xFF38BDF8), Color(0xFFFDE047), Color(0xFFFB7185), Color(0xFF10B981))) {
            assertEquals(color, themeAccentForSurface(color, true))
            val ink = themeAccentForSurface(color, false)
            assertTrue(ink.luminance() <= 0.095f)
            val contrast = (Color(0xFFE2E9ED).luminance() + 0.05f) / (ink.luminance() + 0.05f)
            assertTrue(contrast >= 4.5f)
        }
    }
    @Test fun lightWallpaperRetainsMostOriginalContrastAndSolidModeNeedsNoVeil() {
        assertEquals(0f, themeWallpaperVeilAlpha(true, 1), 0f)
        assertEquals(0f, themeWallpaperVeilAlpha(false, 0), 0f)
        for (mode in 1..MOLTEN_LAVA_BG_MODE) {
            val alpha = themeWallpaperVeilAlpha(false, mode)
            assertTrue(alpha in 0f..0.15f)
            // Straight-alpha compositing retains (1-alpha) of each source-channel difference.
            val black = 0f * (1f - alpha) + alpha
            val cyan = 0.8f * (1f - alpha) + alpha
            assertTrue((cyan - black) / 0.8f >= 0.85f)
        }
        val oldHidden = 0.74f
        assertTrue((1f - themeWallpaperVeilAlpha(false, 1)) / (1f - oldHidden) > 3f)
    }
}