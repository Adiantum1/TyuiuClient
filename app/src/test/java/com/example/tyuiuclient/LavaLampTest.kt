package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class LavaLampTest {
    @Test fun presetIdIsAppendedAndSettingsBackupRoundTrips() {
        assertEquals(8, LAVA_LAMP_BG_MODE)
        val backup = SettingsBackup(listOf(TileType.COURSES),
            BackupAppearance(LAVA_LAMP_BG_MODE, false, true, true, true, 0xFFAABBCC.toInt(), 0xFF223344.toInt()))
        val json = SettingsBackupCodec.encode(backup)
        assertEquals(backup, SettingsBackupCodec.decode(json))
        assertThrows(IllegalArgumentException::class.java) { SettingsBackupCodec.encode(backup.copy(appearance = backup.appearance!!.copy(bgMode = 10))) }
        for (mode in listOf(0, 1, 2, 3, 5, 6, 7)) {
            val old = backup.copy(appearance = backup.appearance!!.copy(bgMode = mode))
            assertEquals(old, SettingsBackupCodec.decode(SettingsBackupCodec.encode(old)))
        }
    }

    @Test fun metaballsMergeIntoConnectedSurfaceAndSeparateWhenApart() {
        // Two separate isolated wax balls versus a connected common isosurface.
        val far = floatArrayOf(0.20f, 0.5f, 0.16f, 0.80f, 0.5f, 0.16f)
        val close = floatArrayOf(0.42f, 0.5f, 0.16f, 0.58f, 0.5f, 0.16f)
        assertTrue(LavaLampGeometry.field(0.5f, 0.5f, far) < LavaLampGeometry.ISO)
        assertTrue(LavaLampGeometry.field(0.5f, 0.5f, close) > LavaLampGeometry.ISO)
        assertTrue(LavaLampGeometry.field(0.2f, 0.5f, far) > LavaLampGeometry.ISO)
        for (i in 0..16) assertTrue(LavaLampGeometry.field(0.42f + i * 0.01f, 0.5f, close) > LavaLampGeometry.ISO)
    }

    @Test fun buoyancyMotionsAreContinuousBoundedAndReverseDirection() {
        val first = FloatArray(LavaLampGeometry.BALLS * 3)
        val next = first.copyOf()
        var highest = 0f; var lowest = 2.2f
        for (i in 0..2400) {
            val t = i * 0.05f
            LavaLampGeometry.sample(t, 1f, 2.2f, first)
            LavaLampGeometry.sample(t + 0.05f, 1f, 2.2f, next)
            assertTrue(first.all { it.isFinite() })
            for (j in 0 until LavaLampGeometry.BALLS) {
                assertTrue(first[j*3] in 0f..1f)
                assertTrue(first[j*3+1] in -0.07f..2.27f)
                assertTrue(first[j*3+2] in 0.10f..0.40f)
                assertTrue(hypot(next[j*3] - first[j*3], next[j*3+1] - first[j*3+1]) < 0.02f)
            }
            highest = max(highest, first[7])
            lowest = min(lowest, first[7])
        }
        assertTrue(highest - lowest > 1.8f)
    }

    @Test fun rasterIsBoundedAndWaxIsBrighterThanEmptyBackground() {
        for ((w, h) in listOf(360f to 800f, 1080f to 2400f, 2560f to 1440f, 4000f to 4000f)) {
            val (rw, rh) = LavaLampRaster.resolution(w, h)
            assertTrue(rw > 0 && rh > 0 && rw*rh <= LavaLampRaster.MAX_PIXELS)
        }
        val balls = FloatArray(LavaLampGeometry.BALLS * 3)
        for (i in 0 until LavaLampGeometry.BALLS) { balls[i*3] = 0.5f; balls[i*3+1] = 1f; balls[i*3+2] = 0.14f }
        fun pixel(x: Float, y: Float) = LavaLampRaster.pixel(x, y, x, y/2f, balls, 0.95f, 0.45f, 0.5f, 0.98f, 0.7f, 0.1f)
        val center = pixel(0.5f, 1f)
        val corner = pixel(0.01f, 0.01f)
        assertEquals(255, center ushr 24)
        assertEquals(255, corner ushr 24)
        assertTrue(((center ushr 16) and 255) > ((corner ushr 16) and 255) + 60)
    }
}