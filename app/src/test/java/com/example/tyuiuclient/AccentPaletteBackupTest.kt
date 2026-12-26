package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

class AccentPaletteBackupTest {
    private val colors = listOf(0xFF123456.toInt(), 0xFFAABBCC.toInt(), 0xFF37AB91.toInt(), 0xFF8655AC.toInt())
    private val config = AccentPaletteConfig(colors, AccentHarmony.TETRAD, 77.5f)
    private val appearance = BackupAppearance(2, true, true, false, false, colors[0], colors[1], accentPalette = config)

    @Test fun paletteAndFullBackupRoundTrip() {
        assertEquals(config, SettingsBackupCodec.decodeAccentPalette(SettingsBackupCodec.encodeAccentPalette(config)))
        val backup = SettingsBackup(listOf(TileType.COURSES), appearance)
        assertEquals(backup, SettingsBackupCodec.decode(SettingsBackupCodec.encode(backup)))
    }

    @Test fun legacyPairRemainsAvailableWithoutPaletteField() {
        val old = appearance.copy(accentPalette = null)
        val decoded = SettingsBackupCodec.decode(SettingsBackupCodec.encode(SettingsBackup(listOf(TileType.COURSES), old))).appearance!!
        assertNull(decoded.accentPalette)
        assertEquals(colors.take(2), listOf(decoded.manualPrimary, decoded.manualSecondary))
    }

    @Test fun invalidPaletteSchemasRejected() {
        val invalid = listOf(
            """{"colors":[-1],"mode":"MANUAL","angle":60}""",
            """{"colors":[-1,-2,-3],"mode":"CONTRAST","angle":60}""",
            """{"colors":[-1,-2],"mode":"TRIAD","angle":60}""",
            """{"colors":[-1,-2],"mode":"TETRAD","angle":60}""",
            """{"colors":[-1,-2],"mode":"UNKNOWN","angle":60}""",
            """{"colors":[-1,0],"mode":"MANUAL","angle":60}""",
            """{"colors":[-1,-2],"mode":"MANUAL","angle":90.0000001}""",
            """{"colors":[-1,-2],"mode":"MANUAL","angle":"60"}""",
            """{"colors":[-1,-2],"mode":"MANUAL","angle":60,"extra":true}""",
            """{"colors":[-1,-2],"mode":"MANUAL","mode":"MONO","angle":60}"""
        )
        invalid.forEach { raw ->
            assertTrue(raw, runCatching { SettingsBackupCodec.decodeAccentPalette(raw) }.isFailure)
        }
    }

    @Test fun mismatchedCompatibilityPairRejectedInFullBackup() {
        val inconsistent = appearance.copy(manualPrimary = 0xFF000000.toInt())
        assertTrue(runCatching {
            SettingsBackupCodec.encode(SettingsBackup(listOf(TileType.COURSES), inconsistent))
        }.isFailure)
    }
}
