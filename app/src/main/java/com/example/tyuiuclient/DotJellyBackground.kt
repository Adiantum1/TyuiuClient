package com.example.tyuiuclient

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.coroutines.coroutineContext
import kotlin.math.*

// A deterministic but non-repeating-looking, spatially coherent displacement field.
// Output is reused in the Canvas loop, so no per-dot objects are allocated every frame.
internal class JellyDot(var x: Float = 0f, var y: Float = 0f, var radius: Float = 1f)

internal object DotJellyGeometry {
    const val MAX_DOTS = 1200
    const val ROW_RATIO = 0.53f
    const val PULSE_LIFETIME = 2.8f

    fun spacing(width: Float, height: Float, desired: Float): Float {
        var step = desired.coerceAtLeast(1f)
        while ((ceil(width / step).toInt() + 5) * (ceil(height / (step * ROW_RATIO)).toInt() + 9) > MAX_DOTS) {
            step *= 1.08f
        }
        return step
    }

    fun idle(x: Float, y: Float, step: Float, t: Float, out: JellyDot) {
        val u = x / step
        val v = y / step
        // Three travelling waves with incommensurate spatial directions/speeds.
        val a = sin(u * 0.65f + v * 0.31f + t * 0.82f)
        val b = sin(u * -0.37f + v * 0.72f - t * 0.63f + 1.81f)
        val c = sin(u * 0.24f - v * 0.51f + t * 0.47f + 4.13f)
        out.x = x + step * (0.25f * a + 0.13f * b + 0.09f * c)
        out.y = y + step * (0.21f * b + 0.14f * c - 0.08f * a)
        // Radius "breathes" with the local wave rather than flickering randomly.
        out.radius = (1f + 0.24f * a - 0.18f * b + 0.09f * c).coerceIn(0.52f, 1.48f)
    }

    fun repulse(dot: JellyDot, touchX: Float, touchY: Float, step: Float, age: Float, strength: Float = 1f) {
        if (age <= 0f || age >= PULSE_LIFETIME) return
        val dx = dot.x - touchX
        val dy = dot.y - touchY
        val r2 = dx * dx + dy * dy
        val reach = step * 4.6f
        if (r2 >= reach * reach) return
        val distance = sqrt(r2)
        // Compact smooth falloff. A fast outward shove becomes a small damped
        // elastic rebound that propagates away from the contact point.
        val edge = 1f - r2 / (reach * reach)
        val envelope = (1f - exp(-age * 21f)) * exp(-age * 2.15f)
        val wave = cos(age * 5.2f - distance / step * 0.48f)
        val shift = step * 1.48f * strength * edge * edge * envelope * wave
        val normalization = sqrt(r2 + step * step * 0.09f)
        dot.x += dx / normalization * shift
        dot.y += dy / normalization * shift
        dot.radius = (dot.radius * (1f + 0.19f * edge * envelope * wave)).coerceIn(0.48f, 1.55f)
    }
}

/** Small fixed ring of contacts; lives only while the dot preset is selected. */
internal class DotJellyInput {
    private val slots = 8
    val x = FloatArray(slots)
    val y = FloatArray(slots)
    val started = FloatArray(slots) { -100f }
    val strength = FloatArray(slots)
    var elapsed = 0f
    private var next = 0
    private var lastMoveX = 0f
    private var lastMoveY = 0f
    private var lastMoveAt = -100f

    fun clearPulses() { started.fill(-100f) }

    fun press(position: Offset) = add(position, 1f)

    fun move(position: Offset, threshold: Float) {
        val dx = position.x - lastMoveX
        val dy = position.y - lastMoveY
        if (elapsed - lastMoveAt >= 0.075f && dx * dx + dy * dy >= threshold * threshold) add(position, 0.50f)
    }

    private fun add(position: Offset, force: Float) {
        if (!position.x.isFinite() || !position.y.isFinite()) return
        x[next] = position.x; y[next] = position.y
        started[next] = elapsed; strength[next] = force
        next = (next + 1) % slots
        lastMoveX = position.x; lastMoveY = position.y; lastMoveAt = elapsed
    }
}

/** Observe the initial pointer pass at the parent; never consume any change. */
internal fun Modifier.observeDotJellyTouches(input: DotJellyInput): Modifier = pointerInput(input) {
    val moveDistance = 16.dp.toPx()
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            for (change in event.changes) {
                if (change.pressed && !change.previousPressed) input.press(change.position)
                else if (change.pressed && change.position != change.previousPosition) input.move(change.position, moveDistance)
            }
        }
    }
}

@Composable
internal fun DotJellyBackground(
    input: DotJellyInput,
    parallaxTilt: Offset,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val resumed = rememberIsLifecycleResumed()
    var time by remember(input) { mutableFloatStateOf(0f) }
    val output = remember { JellyDot() }
    val localTouchX = remember(input) { FloatArray(input.x.size) }
    val localTouchY = remember(input) { FloatArray(input.y.size) }
    val ages = remember(input) { FloatArray(input.started.size) }
    val base = remember {
        Brush.verticalGradient(listOf(Color(0xFF0A0F18), Color(0xFF0E1624), Color(0xFF080B10)))
    }
    // Same palette as the previous preset; tiny points rather than oversized glows.
    val colors = remember(palette) {
        val stops = palette.colors
        if (stops.size == 2) Array(16) { i -> lerp(palette.primary, palette.secondary, i / 15f).copy(alpha = 0.69f) }
        else Array((stops.size - 1) * 15 + 1) { i ->
            val start = (i / 15).coerceAtMost(stops.lastIndex - 1)
            lerp(stops[start], stops[start + 1], (i - start * 15) / 15f).copy(alpha = 0.69f)
        }
    }
    LaunchedEffect(resumed, input) {
        if (!resumed) return@LaunchedEffect
        var last = 0L
        val motion = coroutineContext[MotionDurationScale]
        while (true) {
            val motionScale = motion?.scaleFactor ?: 1f
            if (motionScale <= 0f) {
                // No scheduled display frames when Android animations are disabled.
                input.clearPulses()
                last = 0L
                delay(250L)
                continue
            }
            withFrameNanos { now ->
                if (last != 0L) {
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f) / motionScale.coerceAtLeast(0.5f)
                    input.elapsed += dt
                    time = input.elapsed
                }
                last = now
            }
        }
    }
    Canvas(modifier.fillMaxSize().background(base)) {
        val t = time
        val step = DotJellyGeometry.spacing(size.width, size.height, 30.dp.toPx())
        val rowStep = step * DotJellyGeometry.ROW_RATIO
        val radius = 1.55.dp.toPx()
        val columns = ceil(size.width / step).toInt()
        val rows = ceil(size.height / rowStep).toInt()
        // Invert the existing parallax layer, preserving contact location on screen.
        val scale = if (parallaxTilt != Offset.Zero) 1.07f else 1f
        val sx = parallaxTilt.x * 28f
        val sy = parallaxTilt.y * 28f
        for (i in input.started.indices) {
            ages[i] = t - input.started[i]
            localTouchX[i] = (input.x[i] - size.width / 2f - sx) / scale + size.width / 2f
            localTouchY[i] = (input.y[i] - size.height / 2f - sy) / scale + size.height / 2f
        }
        for (row in -4..rows + 4) {
            val y = row * rowStep
            val stagger = if (row and 1 == 0) 0f else step * 0.5f
            for (column in -2..columns + 2) {
                val x = column * step + stagger
                DotJellyGeometry.idle(x, y, step, t, output)
                val idleX = output.x
                val idleY = output.y
                for (i in ages.indices) {
                    val age = ages[i]
                    if (age > 0f && age < DotJellyGeometry.PULSE_LIFETIME) {
                        DotJellyGeometry.repulse(output, localTouchX[i], localTouchY[i], step, age, input.strength[i])
                    }
                }
                // Overlapping contacts remain elastic, not explosive.
                val dx = output.x - idleX
                val dy = output.y - idleY
                val cap = step * 1.65f
                val distanceSquared = dx * dx + dy * dy
                if (distanceSquared > cap * cap) {
                    val factor = cap / sqrt(distanceSquared)
                    output.x = idleX + dx * factor
                    output.y = idleY + dy * factor
                }
                val tint = if (colors.size == 16) ((output.radius - 0.48f) * 14f).toInt().coerceIn(0, colors.lastIndex)
                else {
                    val band = 0.5f + 0.5f * sin(column * 0.22f + row * 0.31f + t * 0.12f)
                    (band * colors.lastIndex).toInt().coerceIn(0, colors.lastIndex)
                }
                drawCircle(colors[tint], radius * output.radius, Offset(output.x, output.y))
            }
        }
    }
}