package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class DotJellyGeometryTest {
    @Test fun idleMotionIsBoundedAndContinuous() {
        val dot = JellyDot()
        for (i in 0..600) {
            DotJellyGeometry.idle(240f, 130f, 30f, i * 0.016f, dot)
            assertTrue(abs(dot.x - 240f) <= 30f * 0.48f)
            assertTrue(abs(dot.y - 130f) <= 30f * 0.44f)
            assertTrue(dot.radius in 0.52f..1.48f)
        }
        DotJellyGeometry.idle(240f, 130f, 30f, 2f, dot)
        val x = dot.x; val y = dot.y; val radius = dot.radius
        DotJellyGeometry.idle(240f, 130f, 30f, 2.016f, dot)
        assertTrue(hypot(dot.x - x, dot.y - y) < 0.5f)
        assertTrue(abs(dot.radius - radius) < 0.025f)
        assertTrue(dot.x != x || dot.y != y)
    }

    @Test fun tapPushesNearbyPointsOutwardAndThenReturns() {
        val early = JellyDot(30f, 0f, 1f)
        DotJellyGeometry.repulse(early, 0f, 0f, 30f, 0.12f)
        assertTrue(early.x > 40f)
        assertEquals(0f, early.y, 0.0001f)
        val late = JellyDot(30f, 0f, 1f)
        DotJellyGeometry.repulse(late, 0f, 0f, 30f, 2.5f)
        assertTrue(abs(late.x - 30f) < 1f)
        val settled = JellyDot(30f, 0f, 1f)
        DotJellyGeometry.repulse(settled, 0f, 0f, 30f, 3f)
        assertEquals(30f, settled.x, 0.0001f)
    }

    @Test fun exactCenterAndDistantPointsStayFinite() {
        val center = JellyDot(100f, 200f, 1f)
        DotJellyGeometry.repulse(center, 100f, 200f, 30f, 0.13f)
        assertEquals(100f, center.x, 0.0001f)
        assertEquals(200f, center.y, 0.0001f)
        assertTrue(center.radius.isFinite())
        val far = JellyDot(1000f, 1000f, 1f)
        DotJellyGeometry.repulse(far, 0f, 0f, 30f, 0.13f)
        assertEquals(1000f, far.x, 0.0001f)
        assertEquals(1f, far.radius, 0.0001f)
    }

    @Test fun spacingCapsDotsOnPhoneTabletAndLandscape() {
        for ((w, h) in listOf(400f to 900f, 1200f to 2200f, 2500f to 1400f, 320f to 480f)) {
            val step = DotJellyGeometry.spacing(w, h, 30f)
            assertTrue(step >= 30f)
            val columns = ceil(w / step).toInt() + 5
            val rows = ceil(h / (step * DotJellyGeometry.ROW_RATIO)).toInt() + 9
            assertTrue(columns * rows <= DotJellyGeometry.MAX_DOTS)
        }
    }
}