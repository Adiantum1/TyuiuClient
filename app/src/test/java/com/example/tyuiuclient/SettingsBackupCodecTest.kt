package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class SettingsBackupCodecTest {
    private val currentAccount = "example@example.test"

    @Test fun versionedRoundTripPreservesPortableSettings() {
        val backup = SettingsBackup(
            listOf(TileType.COURSES, TileType.TEACHERS, TileType.DOCUMENTS),
            BackupAppearance(2, true, false, true, false, 0xFFAABBCC.toInt(), 0xFF112233.toInt()),
            BackupAccountSettings(
                settingsAccountFingerprint(currentAccount),
                setOf("42"), setOf("43"), setOf("Семинар | пятница"),
                "2", mapOf("course:42" to listOf("Сдать", "Тег с \"кавычками\""),
                    "activity:" + "a".repeat(64) to listOf("Важное")),
                mapOf("42" to CourseActivitySort.TITLE_DESC)
            )
        )
        val encoded = SettingsBackupCodec.encode(backup)
        assertTrue(encoded.contains("\"format\""))
        assertTrue(encoded.contains("\"version\": 1"))
        assertTrue(encoded.contains("\n"))
        assertFalse(encoded.contains(currentAccount))
        assertEquals(backup, SettingsBackupCodec.decode(encoded))
        assertEquals(backup, SettingsBackupCodec.read(ByteArrayInputStream(encoded.toByteArray(Charsets.UTF_8))))
    }

    @Test fun legacyLayoutAcceptedWithoutChangingNewMetadata() {
        val backup = SettingsBackupCodec.decode("""{"tiles":["COURSES","SCHEDULE"],"hiddenCourses":["22"],"hiddenGrades":[],"hiddenEvents":["Доклад"]}""")
        assertTrue(backup.legacy)
        assertEquals(listOf(TileType.COURSES, TileType.SCHEDULE), backup.tiles)
        assertEquals(setOf("22"), backup.account?.hiddenCourses)
        assertNull(backup.appearance)
        assertNull(backup.account?.tags)
        assertNull(backup.account?.sort)
        assertTrue(backup.account!!.matches(currentAccount))
        assertFalse(backup.account.matches(""))
    }

    @Test fun accountMetadataOnlyMatchesSameAccount() {
        val account = BackupAccountSettings(settingsAccountFingerprint(currentAccount), emptySet(), emptySet(), emptySet())
        assertTrue(account.matches(currentAccount))
        assertTrue(account.matches("  EXAMPLE@example.test  "))
        assertFalse(account.matches("different@example.test"))
        assertFalse(account.matches(""))
    }

    @Test fun emptyTileLayoutRoundTrips() {
        val value = SettingsBackup(emptyList())
        assertEquals(value, SettingsBackupCodec.decode(SettingsBackupCodec.encode(value)))
    }

    @Test fun malformedOrUnknownSchemaRejected() {
        val invalid = listOf(
            "",
            "{bad",
            """{"tiles": [SCHEDULE]}""",
            """{"tiles":[],"tiles":["COURSES"]}""",
            """{"tiles":["COURSES"]} trailing""",
            """{"tiles":["COURSES","COURSES"]}""",
            """{"tiles":["UNKNOWN"]}""",
            """{"tiles":["COURSES"],"hiddenGrades":[1]}""",
            """{"tiles":["COURSES"],"password":"no"}""",
            """{"format":"bad","version":1,"tiles":[]}""",
            """{"format":"tyuiu-client-settings","version":99,"tiles":[]}""",
            """{"format":"tyuiu-client-settings","version":"1","tiles":[]}""",
            """{"format":"tyuiu-client-settings","version":1,"tiles":[],"account":{"fingerprint":"bad","hiddenCourses":[],"hiddenGrades":[],"hiddenEvents":[]}}"""
        )
        invalid.forEach { raw ->
            assertTrue("Unexpectedly accepted: $raw", runCatching { SettingsBackupCodec.decode(raw) }.isFailure)
        }
    }

    @Test fun sizeAndEncodingValidatedBeforeParse() {
        assertTrue(runCatching {
            SettingsBackupCodec.read(ByteArrayInputStream(ByteArray(SETTINGS_BACKUP_MAX_BYTES + 1)))
        }.isFailure)
        assertTrue(runCatching {
            SettingsBackupCodec.read(ByteArrayInputStream(byteArrayOf(0xC3.toByte(), 0x28)))
        }.isFailure)
    }
}
