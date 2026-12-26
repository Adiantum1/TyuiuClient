package com.example.tyuiuclient

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class DashboardGlassTest {
    @Test fun normalTileSamplesSameWallpaperCoordinates() {
        val sample = dashboardTileSample(Offset(120f, 340f), Offset(152f, 340f), Offset(120f, 372f), 32f, 48f)!!
        assertEquals(1f, sample.scaleX, 0.0001f)
        assertEquals(1f, sample.scaleY, 0.0001f)
        assertEquals(-72f, sample.translateX, 0.0001f)
        assertEquals(-292f, sample.translateY, 0.0001f)
    }

    @Test fun enlargedDraggingTileStillMapsBackgroundOriginToBleedMargin() {
        val origin = Offset(278f, 126f)
        val scale = 1.04f
        val sample = dashboardTileSample(origin, origin + Offset(32f * scale, 0f),
            origin + Offset(0f, 32f * scale), 32f, 45f)!!
        assertEquals(1f / scale, sample.scaleX, 0.0001f)
        assertEquals(45f, sample.translateX + origin.x * sample.scaleX, 0.001f)
        assertEquals(45f, sample.translateY + origin.y * sample.scaleY, 0.001f)
    }

    @Test fun rotatedOrDetachedCoordinatesAreRejectedInsteadOfDrawingWrongWallpaper() {
        assertNull(dashboardTileSample(Offset.Unspecified, Offset.Zero, Offset.Zero, 32f, 40f))
        assertNull(dashboardTileSample(Offset.Zero, Offset(0f, 32f), Offset(-32f, 0f), 32f, 40f))
        assertNull(dashboardTileSample(Offset.Zero, Offset.Zero, Offset.Zero, 32f, 40f))
    }

    @Test fun fallbackOnlyForUnsupportedBackgroundSurfaces() {
        assertFalse(dashboardBackdropSupported(1, CustomBgType.NONE, 30))
        assertTrue(dashboardBackdropSupported(1, CustomBgType.NONE, 31))
        assertTrue(dashboardBackdropSupported(4, CustomBgType.PHOTO, 36))
        assertTrue(dashboardBackdropSupported(4, CustomBgType.GIF, 36))
        assertFalse(dashboardBackdropSupported(4, CustomBgType.VIDEO, 36))
        assertFalse(dashboardBackdropSupported(0, CustomBgType.NONE, 36))
    }

    @Test fun standardTilesAreSquareAndAccessibleTextDoesNotShrink() {
        assertEquals(400, dashboardTileHeightPx(400, 1f, 3f))
        assertEquals(960, dashboardTileHeightPx(400, 2f, 3f))
        assertEquals(1000, dashboardTileHeightPx(1000, 2f, 3f))
    }
}
