package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

class MathematicalFractalsTest {
    @Test fun inverseJuliaBranchesAreActualRootsOfQuadraticMap() {
        val point = JuliaPoint(0.42, -0.31)
        for (positive in listOf(true, false)) {
            val root = MathematicalFractals.juliaInverse(point, positive)
            assertEquals(point.re, root.re * root.re - root.im * root.im + MathematicalFractals.JULIA_RE, 1e-10)
            assertEquals(point.im, 2 * root.re * root.im + MathematicalFractals.JULIA_IM, 1e-10)
        }
    }

    @Test fun juliaGeometryIsBoundedReproducibleAndNondegenerate() {
        val a = MathematicalFractals.julia(17)
        val b = MathematicalFractals.julia(17)
        assertEquals(6200, a.size)
        assertArrayEquals(a.x, b.x, 0f); assertArrayEquals(a.y, b.y, 0f)
        assertTrue(a.x.all { it.isFinite() && it in -0.50001f..0.50001f })
        assertTrue(a.y.all { it.isFinite() && it in -0.50001f..0.50001f })
        assertTrue(a.x.distinct().size > 4000)
        assertTrue(a.y.maxOrNull()!! - a.y.minOrNull()!! > 0.3f)
    }

    @Test fun dragonHasPowerOfTwoEqualOrthogonalSteps() {
        val d = MathematicalFractals.dragon(10)
        assertEquals(1025, d.size)
        val step = hypot(d.x[1]-d.x[0], d.y[1]-d.y[0])
        for (i in 1 until d.size) {
            val dx = d.x[i]-d.x[i-1]; val dy = d.y[i]-d.y[i-1]
            assertEquals(step, hypot(dx, dy), 0.00001f)
            assertTrue(abs(dx) < 0.00001f || abs(dy) < 0.00001f)
            if (i > 1) {
                val px = d.x[i-1]-d.x[i-2]; val py = d.y[i-1]-d.y[i-2]
                assertEquals(0f, px*dx + py*dy, 0.00001f)
            }
        }
    }

    @Test fun spawnedFractalsHaveVariablePositionsAndFinishBeforeFernSlot() {
        val first = randomFractalSpawn(MathematicalFractalKind.JULIA, Random(45))
        val second = randomFractalSpawn(MathematicalFractalKind.DRAGON, Random(46))
        for (spawn in listOf(first, second)) {
            assertTrue(spawn.centerX in 0f..1f && spawn.centerY in 0f..1f)
            assertTrue(spawn.delay + spawn.duration < 11f)
            assertEquals(0f, spawn.opacity(0f), 0f)
            val middle = spawn.delay + spawn.duration * 0.4f
            assertTrue(spawn.growth(middle) in 0.1f..0.99f)
            assertEquals(1f, spawn.growth(spawn.delay + spawn.duration * 0.8f), 0.0001f)
            assertEquals(0f, spawn.opacity(11f), 0f)
        }
        assertNotEquals(first.centerX, second.centerX)
        assertNotEquals(first.degrees, second.degrees)
    }
    @Test fun rotatedPortraitFractalsUseMostOfScreenWidthAndRemainInsideViewport() {
        val sizes = listOf(360f to 780f, 411f to 891f, 720f to 1280f)
        for (kind in MathematicalFractalKind.entries) {
            val spawn = randomFractalSpawn(kind, Random(45))
            for ((w, h) in sizes) for (a in 0..345 step 15) for (edge in listOf(0f, 1f)) {
                val candidate = spawn.copy(degrees = a.toFloat(), centerX = edge, centerY = 1f - edge)
                val layout = candidate.layout(w, h)
                assertTrue("$kind $a ${layout.width/w}", layout.width / w in 0.86f..0.951f)
                assertTrue(layout.left >= 0f && layout.left + layout.width <= w + 0.001f)
                assertTrue(layout.top >= 0f && layout.top + layout.height <= h + 0.001f)
                val actual = candidate.geometry.rotatedBounds(layout.degrees)
                assertEquals(layout.width, actual.width * layout.scale, 0.001f)
                assertEquals(layout.height, actual.height * layout.scale, 0.001f)
                assertEquals(layout.left, layout.pivotX + actual.left * layout.scale, 0.001f)
                assertEquals(layout.top, layout.pivotY + actual.top * layout.scale, 0.001f)
            }
        }
    }

    @Test fun landscapeFractalsRetainAspectRatioAndFit() {
        val source = randomFractalSpawn(MathematicalFractalKind.DRAGON, Random(16))
        for (angle in 0..345 step 15) {
            val spawn = source.copy(degrees = angle.toFloat())
            val l = spawn.layout(850f, 390f)
            assertTrue(l.width > 0f && l.height > 0f)
            assertTrue(l.left >= 0f && l.left + l.width <= 850f)
            assertTrue(l.top >= 0f && l.top + l.height <= 390f)
            assertEquals(spawn.bounds.width / spawn.bounds.height, l.width / l.height, 0.0001f)
        }
    }
}