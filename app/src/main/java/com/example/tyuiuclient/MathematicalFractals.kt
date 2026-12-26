package com.example.tyuiuclient

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random

internal enum class MathematicalFractalKind { JULIA, DRAGON }

/** Normalized, aspect-preserving point geometry, generated once per spawn. */
internal class FractalGeometry(val x: FloatArray, val y: FloatArray) {
    val size: Int get() = x.size
    val points: List<Offset> by lazy(LazyThreadSafetyMode.NONE) { List(size) { Offset(x[it], y[it]) } }

    fun rotatedBounds(degrees: Float): FractalBounds {
        val angle = degrees / 180f * PI.toFloat()
        val c = cos(angle)
        val s = sin(angle)
        var left = Float.POSITIVE_INFINITY; var top = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY; var bottom = Float.NEGATIVE_INFINITY
        for (i in x.indices) {
            val rx = x[i] * c - y[i] * s
            val ry = x[i] * s + y[i] * c
            left = min(left, rx); top = min(top, ry)
            right = max(right, rx); bottom = max(bottom, ry)
        }
        return FractalBounds(left, top, right, bottom)
    }
}

internal data class FractalBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = (right - left).coerceAtLeast(0.00001f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.00001f)
    fun quarterTurn() = FractalBounds(-bottom, left, -top, right)
}

internal data class FractalLayout(val degrees: Float, val scale: Float, val pivotX: Float, val pivotY: Float,
                                  val left: Float, val top: Float, val width: Float, val height: Float)

internal data class JuliaPoint(val re: Double, val im: Double)

internal object MathematicalFractals {
    // Spiral-rich quadratic Julia set, related to the Mandelbrot family.
    // z -> z² + c, c = -0.74543 + 0.11301i (MIT mathematical illustration).
    const val JULIA_RE = -0.74543
    const val JULIA_IM = 0.11301
    const val JULIA_POINTS = 6200

    /** Each backward iteration chooses one of the two square roots of z - c. */
    fun juliaInverse(z: JuliaPoint, positive: Boolean): JuliaPoint {
        val a = z.re - JULIA_RE
        val b = z.im - JULIA_IM
        val r = hypot(a, b)
        val sign = if (positive) 1.0 else -1.0
        return JuliaPoint(sign * sqrt(((r + a) / 2.0).coerceAtLeast(0.0)),
            sign * (if (b < 0.0) -1.0 else 1.0) * sqrt(((r - a) / 2.0).coerceAtLeast(0.0)))
    }

    /** Inverse iteration samples the actual Julia boundary, not a decorative spiral. */
    fun julia(seed: Int, count: Int = JULIA_POINTS): FractalGeometry {
        require(count in 2..JULIA_POINTS)
        val rng = Random(seed)
        val x = FloatArray(count)
        val y = FloatArray(count)
        var z = JuliaPoint(0.0, 0.0)
        repeat(64) { z = juliaInverse(z, rng.nextBoolean()) } // converge onto the set
        repeat(count) { i ->
            z = juliaInverse(z, rng.nextBoolean())
            x[i] = z.re.toFloat()
            y[i] = z.im.toFloat()
        }
        val normalized = normalize(x, y)
        // Grow from a chosen edge across the fractal, revealing coherent curls.
        val direction = rng.nextFloat() * (2f * PI.toFloat())
        val c = cos(direction)
        val s = sin(direction)
        val order = (0 until count).sortedBy { normalized.x[it] * c + normalized.y[it] * s }
        return FractalGeometry(FloatArray(count) { normalized.x[order[it]] },
            FloatArray(count) { normalized.y[order[it]] })
    }

    /** Heighway dragon: rotate the reversed polyline ninety degrees about its endpoint. */
    fun dragon(order: Int): FractalGeometry {
        require(order in 1..11)
        val x = FloatArray((1 shl order) + 1)
        val y = FloatArray(x.size)
        x[1] = 1f
        var last = 1
        repeat(order) {
            val endX = x[last]
            val endY = y[last]
            var write = last + 1
            for (i in last - 1 downTo 0) {
                x[write] = endX - (y[i] - endY)
                y[write] = endY + (x[i] - endX)
                write++
            }
            last *= 2
        }
        return normalize(x, y)
    }

    private fun normalize(x: FloatArray, y: FloatArray): FractalGeometry {
        val left = x.minOrNull() ?: 0f; val right = x.maxOrNull() ?: 0f
        val top = y.minOrNull() ?: 0f; val bottom = y.maxOrNull() ?: 0f
        val scale = max(right - left, bottom - top).coerceAtLeast(0.00001f)
        val cx = (left + right) * 0.5f; val cy = (top + bottom) * 0.5f
        for (i in x.indices) { x[i] = (x[i] - cx) / scale; y[i] = (y[i] - cy) / scale }
        return FractalGeometry(x, y)
    }
}

internal data class FractalSpawn(
    val kind: MathematicalFractalKind,
    val geometry: FractalGeometry,
    val centerX: Float,
    val centerY: Float,
    val scale: Float,
    val degrees: Float,
    val delay: Float,
    val duration: Float,
    val growthFraction: Float
) {
    // These are calculated once for each generated shape, never for individual frames.
    val bounds = geometry.rotatedBounds(degrees)
    val quarterBounds = bounds.quarterTurn()

    fun layout(width: Float, height: Float): FractalLayout {
        val targetWidth = width * scale
        val targetHeight = height * 0.94f
        fun fit(b: FractalBounds) = min(targetWidth / b.width, targetHeight / b.height)
        val normalScale = fit(bounds)
        val quarterScale = fit(quarterBounds)
        // If a tall random turn makes the visible width too small, choose its equally
        // random perpendicular orientation. This preserves the shape (no stretching).
        val turn = width <= height && bounds.width * normalScale < targetWidth * 0.99f &&
            quarterBounds.width * quarterScale > bounds.width * normalScale
        val b = if (turn) quarterBounds else bounds
        val fit = if (turn) quarterScale else normalScale
        val w = b.width * fit
        val h = b.height * fit
        val margin = min(width, height) * 0.012f
        val left = if (width - w >= 2f * margin) margin + (width - w - 2f * margin) * centerX else (width - w) / 2f
        val top = if (height - h >= 2f * margin) margin + (height - h - 2f * margin) * centerY else (height - h) / 2f
        return FractalLayout(degrees + if (turn) 90f else 0f, fit, left - b.left * fit, top - b.top * fit,
            left, top, w, h)
    }

    fun age(slotSeconds: Float) = ((slotSeconds - delay) / duration).coerceIn(0f, 1f)
    fun growth(slotSeconds: Float) = (age(slotSeconds) / growthFraction).coerceIn(0f, 1f)
    fun opacity(slotSeconds: Float): Float {
        val t = age(slotSeconds)
        return when {
            t < 0.12f -> t / 0.12f
            t > 0.80f -> (1f - t) / 0.20f
            else -> 1f
        }.coerceIn(0f, 1f)
    }
}

internal fun randomFractalSpawn(kind: MathematicalFractalKind, rng: Random): FractalSpawn {
    val geometry = when (kind) {
        MathematicalFractalKind.JULIA -> MathematicalFractals.julia(rng.nextInt())
        MathematicalFractalKind.DRAGON -> MathematicalFractals.dragon(9 + rng.nextInt(2))
    }
    return FractalSpawn(kind, geometry, rng.nextFloat(), rng.nextFloat(),
        0.87f + 0.08f * rng.nextFloat(), 360f * rng.nextFloat(),
        0.10f + 0.95f * rng.nextFloat(), 8.9f + 0.95f * rng.nextFloat(),
        0.52f + 0.19f * rng.nextFloat())
}

internal fun DrawScope.drawMathematicalFractal(spawn: FractalSpawn, color: Color, slotSeconds: Float,
                                               static: Boolean, reusablePath: Path) {
    val alpha = if (static) 1f else spawn.opacity(slotSeconds)
    val growth = if (static) 1f else spawn.growth(slotSeconds)
    if (alpha <= 0f || growth <= 0f) return
    val data = spawn.geometry
    if (size.width <= 0f || size.height <= 0f) return
    val layout = spawn.layout(size.width, size.height)
    val scale = layout.scale
    val pivot = Offset(layout.pivotX, layout.pivotY)
    val count = (data.size * growth).toInt().coerceIn(0, data.size)
    rotate(layout.degrees, pivot) {
        when (spawn.kind) {
            MathematicalFractalKind.JULIA -> {
                val ink = color.copy(alpha = alpha * 0.75f)
                val stroke = 2.2.dp.toPx() / scale
                // One batched point draw, with precomputed geometry and no per-point allocations.
                translate(pivot.x, pivot.y) {
                    scale(scale, scale, pivot = Offset.Zero) {
                        drawPoints(data.points.subList(0, count), PointMode.Points, ink,
                            strokeWidth = stroke, cap = StrokeCap.Round)
                    }
                }
            }
            MathematicalFractalKind.DRAGON -> {
                if (count < 2) return@rotate
                reusablePath.reset()
                reusablePath.moveTo(pivot.x + data.x[0] * scale, pivot.y + data.y[0] * scale)
                for (i in 1 until count) reusablePath.lineTo(pivot.x + data.x[i] * scale, pivot.y + data.y[i] * scale)
                drawPath(reusablePath, color.copy(alpha = alpha * 0.18f), style = Stroke(3.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(reusablePath, color.copy(alpha = alpha * 0.82f), style = Stroke(1.45.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}