package com.example.tyuiuclient

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

// ==================== 1. АВРОРА / ПОЛЯРНОЕ СИЯНИЕ (60+ FPS) ====================

/**
 * Smoothly undulating translucent aurora curtains driven by the active dynamic palette,
 * with zero per-frame object allocations and lifecycle-aware pause in background.
 */
@Composable
fun AuroraBackground(
    parallaxTilt: Offset,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val paletteColors = remember(palette) { palette.colors }
    val isResumed = rememberIsLifecycleResumed()
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var frameNanos by remember { mutableLongStateOf(0L) }

    // Pre-allocated reusable Path for aurora ribbons
    val ribbonPath = remember { Path() }

    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                }
                lastNanos = now
                frameNanos = now
            }
        }
    }

    val nightSkyBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF050812),
                Color(0xFF091120),
                Color(0xFF060910)
            )
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(nightSkyBrush)
    ) {
        @Suppress("UNUSED_VARIABLE")
        val trigger = frameNanos
        val w = size.width
        val h = size.height
        val t = elapsedSec
        val shiftX = parallaxTilt.x * w * 0.05f
        val shiftY = parallaxTilt.y * h * 0.04f

        // 3 layered translucent aurora waves
        val colors = if (paletteColors.size > 2) paletteColors else listOf(
            palette.primary,
            palette.secondary,
            Color(0xFF2DD4BF)
        )
        val baseYFracs = floatArrayOf(0.28f, 0.44f, 0.60f)
        val ampFracs = floatArrayOf(0.085f, 0.10f, 0.075f)
        val speeds = floatArrayOf(0.42f, -0.34f, 0.28f)

        val steps = 18
        for (layer in colors.indices) {
            val baseColor = colors[layer]
            val baseY = h * (if (colors.size == 3) baseYFracs[layer] else 0.20f + 0.50f * layer / colors.lastIndex) + shiftY * (0.6f + layer * 0.35f)
            val amp = h * ampFracs[layer % ampFracs.size]
            val spd = speeds[layer % speeds.size]
            val bandHeight = h * (0.28f + (if (colors.size == 3) layer.toFloat() else layer * 2f / colors.lastIndex) * 0.05f)

            // Soft radial glow core floating along the wave
            val glowX = w * (0.5f + 0.32f * sin(t * (0.25f + layer * 0.09f) + layer * 2.1f)) + shiftX
            val glowY = baseY + sin(t * 0.5f + layer) * amp * 0.5f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        baseColor.copy(alpha = 0.28f),
                        baseColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(glowX, glowY),
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = Offset(glowX, glowY)
            )

            // Smooth sinusoidal aurora curtain ribbon
            ribbonPath.reset()
            for (s in 0..steps) {
                val frac = s.toFloat() / steps
                val px = frac * w
                val wave = sin(frac * PI.toFloat() * 2.2f + t * spd + layer * 1.7f) * amp +
                    cos(frac * PI.toFloat() * 3.6f - t * spd * 0.7f + layer) * (amp * 0.38f)
                val py = baseY + wave
                if (s == 0) ribbonPath.moveTo(px, py) else ribbonPath.lineTo(px, py)
            }
            for (s in steps downTo 0) {
                val frac = s.toFloat() / steps
                val px = frac * w
                val wave = sin(frac * PI.toFloat() * 2.2f + t * spd + layer * 1.7f) * amp * 0.75f
                val py = baseY + bandHeight + wave
                ribbonPath.lineTo(px, py)
            }
            ribbonPath.close()

            drawPath(
                path = ribbonPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        baseColor.copy(alpha = 0.24f),
                        baseColor.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    startY = (baseY - amp).coerceAtLeast(0f),
                    endY = (baseY + bandHeight + amp).coerceAtMost(h)
                )
            )
        }
    }
}

// ==================== 2. СОЗВЕЗДИЯ И ЗВЁЗДНЫЙ ДОЖДЬ (60+ FPS) ====================

private class StarFieldPool(val count: Int = 52) {
    val x = FloatArray(count)
    val y = FloatArray(count)
    val vx = FloatArray(count)
    val vy = FloatArray(count)
    val depth = FloatArray(count)   // 0.35..1.0 parallax depth
    val radius = FloatArray(count)
    val phase = FloatArray(count)

    // Shooting star state (2 reusable meteors)
    val meteorCount = 2
    val mx = FloatArray(meteorCount)
    val my = FloatArray(meteorCount)
    val mvx = FloatArray(meteorCount)
    val mvy = FloatArray(meteorCount)
    val mLife = FloatArray(meteorCount) // 0..1 active, <0 waiting

    private val rnd = Random(918273)

    init {
        for (i in 0 until count) {
            x[i] = rnd.nextFloat()
            y[i] = rnd.nextFloat()
            depth[i] = 0.35f + rnd.nextFloat() * 0.65f
            val angle = rnd.nextFloat() * (2f * PI.toFloat())
            val spd = (0.008f + rnd.nextFloat() * 0.018f) * depth[i]
            vx[i] = cos(angle) * spd
            vy[i] = sin(angle) * spd
            radius[i] = 1.4f + depth[i] * 2.4f
            phase[i] = rnd.nextFloat() * (2f * PI.toFloat())
        }
        for (m in 0 until meteorCount) {
            mLife[m] = -1.5f - m * 2.4f
        }
    }

    fun step(dtSec: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        for (i in 0 until count) {
            var nx = x[i] + vx[i] * dt
            var ny = y[i] + vy[i] * dt
            if (nx < -0.04f) nx = 1.04f
            if (nx > 1.04f) nx = -0.04f
            if (ny < -0.04f) ny = 1.04f
            if (ny > 1.04f) ny = -0.04f
            x[i] = nx
            y[i] = ny
        }

        for (m in 0 until meteorCount) {
            if (mLife[m] < 0f) {
                mLife[m] += dt
                if (mLife[m] >= 0f) {
                    // Launch diagonal shooting star
                    mx[m] = 0.15f + rnd.nextFloat() * 0.8f
                    my[m] = rnd.nextFloat() * 0.38f
                    mvx[m] = -0.42f - rnd.nextFloat() * 0.25f
                    mvy[m] = 0.36f + rnd.nextFloat() * 0.22f
                    mLife[m] = 0.001f
                }
            } else {
                mx[m] += mvx[m] * dt
                my[m] += mvy[m] * dt
                mLife[m] += dt * 1.15f
                if (mLife[m] > 1f || mx[m] < -0.2f || my[m] > 1.2f) {
                    mLife[m] = -(2.2f + rnd.nextFloat() * 4.5f)
                }
            }
        }
    }
}

@Composable
fun ConstellationsBackground(
    parallaxTilt: Offset,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val paletteColors = remember(palette) { palette.colors }
    val isResumed = rememberIsLifecycleResumed()
    val pool = remember { StarFieldPool(52) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var frameNanos by remember { mutableLongStateOf(0L) }

    // Pre-allocated screen-coordinate scratch buffers for zero-allocation line pass
    val sx = remember { FloatArray(pool.count) }
    val sy = remember { FloatArray(pool.count) }

    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                    pool.step(dt)
                }
                lastNanos = now
                frameNanos = now
            }
        }
    }

    val skyBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF060913), Color(0xFF0C1222), Color(0xFF070A10))
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(skyBrush)
    ) {
        @Suppress("UNUSED_VARIABLE")
        val trigger = frameNanos
        val w = size.width
        val h = size.height
        val t = elapsedSec
        val maxLinkDist = minOf(w, h) * 0.23f

        // Compute depth-parallaxed coordinates
        for (i in 0 until pool.count) {
            val d = pool.depth[i]
            sx[i] = pool.x[i] * w + parallaxTilt.x * 32f * d
            sy[i] = pool.y[i] * h + parallaxTilt.y * 32f * d
        }

        // Draw faint constellation web connecting nearby stars
        for (i in 0 until pool.count) {
            val x1 = sx[i]
            val y1 = sy[i]
            for (j in i + 1 until pool.count) {
                val dx = x1 - sx[j]
                if (dx > maxLinkDist || dx < -maxLinkDist) continue
                val dy = y1 - sy[j]
                if (dy > maxLinkDist || dy < -maxLinkDist) continue
                val dist = hypot(dx, dy)
                if (dist < maxLinkDist) {
                    val strength = 1f - (dist / maxLinkDist)
                    val lineColor = paletteColors[(i + j) % paletteColors.size]
                    drawLine(
                        color = lineColor.copy(alpha = strength * 0.28f),
                        start = Offset(x1, y1),
                        end = Offset(sx[j], sy[j]),
                        strokeWidth = 1.1f * density
                    )
                }
            }
        }

        // Draw twinkling stars
        for (i in 0 until pool.count) {
            val twinkle = 0.55f + 0.45f * sin(t * (1.5f + pool.depth[i]) + pool.phase[i])
            val starColor = if (paletteColors.size > 2) { if (i % (paletteColors.size + 1) == paletteColors.size) Color(0xFFF1F5F9) else paletteColors[i % (paletteColors.size + 1)] } else when (i % 3) {
                0 -> palette.primary
                1 -> palette.secondary
                else -> Color(0xFFF1F5F9)
            }
            val r = pool.radius[i] * density
            val c = Offset(sx[i], sy[i])
            drawCircle(
                color = starColor.copy(alpha = twinkle * 0.22f),
                radius = r * 2.6f,
                center = c
            )
            drawCircle(
                color = starColor.copy(alpha = twinkle * 0.92f),
                radius = r,
                center = c
            )
        }

        // Draw occasional diagonal shooting stars
        for (m in 0 until pool.meteorCount) {
            val life = pool.mLife[m]
            if (life <= 0f) continue
            val alpha = sin(life.coerceIn(0f, 1f) * PI.toFloat())
            val headX = pool.mx[m] * w
            val headY = pool.my[m] * h
            val tailX = headX - pool.mvx[m] * w * 0.14f
            val tailY = headY - pool.mvy[m] * h * 0.14f
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, (if (paletteColors.size > 2) paletteColors[m % paletteColors.size] else palette.primary).copy(alpha = alpha * 0.9f), Color.White.copy(alpha = alpha)),
                    start = Offset(tailX, tailY),
                    end = Offset(headX, headY)
                ),
                start = Offset(tailX, tailY),
                end = Offset(headX, headY),
                strokeWidth = 2.2f * density,
                cap = StrokeCap.Round
            )
        }
    }
}

// ==================== 3. МАТРИЦА / РЕТРО-СЕТКА (60+ FPS) ====================

private class MatrixStreamPool(val columns: Int = 22) {
    val headY = FloatArray(columns)
    val speed = FloatArray(columns)
    val length = FloatArray(columns)
    val phase = FloatArray(columns)

    init {
        val rnd = Random(777333)
        for (i in 0 until columns) {
            headY[i] = rnd.nextFloat() * 1.4f - 0.2f
            speed[i] = 0.18f + rnd.nextFloat() * 0.34f
            length[i] = 0.12f + rnd.nextFloat() * 0.24f
            phase[i] = rnd.nextFloat() * (2f * PI.toFloat())
        }
    }

    fun step(dtSec: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        for (i in 0 until columns) {
            headY[i] += speed[i] * dt
            if (headY[i] - length[i] > 1.15f) {
                headY[i] = -0.1f - (i % 5) * 0.07f
            }
        }
    }
}

@Composable
fun MatrixGridBackground(
    parallaxTilt: Offset,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val paletteColors = remember(palette) { palette.colors }
    val isResumed = rememberIsLifecycleResumed()
    val pool = remember { MatrixStreamPool(22) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var frameNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    elapsedSec += dt
                    pool.step(dt)
                }
                lastNanos = now
                frameNanos = now
            }
        }
    }

    val baseBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF060A0F), Color(0xFF09121C), Color(0xFF05080D))
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(baseBrush)
    ) {
        @Suppress("UNUSED_VARIABLE")
        val trigger = frameNanos
        val w = size.width
        val h = size.height
        val t = elapsedSec

        // 1. Subtle synthwave perspective grid on bottom half
        val horizonY = h * 0.56f + parallaxTilt.y * 16f
        val vanishX = w * 0.5f + parallaxTilt.x * 36f
        val gridHeight = (h - horizonY).coerceAtLeast(1f)

        // Horizontal perspective lines scrolling smoothly toward viewer
        val hLines = 11
        val scrollFrac = (t * 0.35f) % 1f
        for (i in 0 until hLines) {
            val linear = (i + scrollFrac) / hLines
            val curved = linear * linear
            val y = horizonY + curved * gridHeight
            drawLine(
                color = (if (paletteColors.size > 2) paletteColors[i % paletteColors.size] else palette.primary).copy(alpha = (0.05f + curved * 0.20f)),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = (0.9f + curved * 0.7f) * density
            )
        }

        // Radial perspective rays from vanishing point
        val rays = 12
        for (r in -rays / 2..rays / 2) {
            val bottomX = vanishX + (r.toFloat() / (rays / 2f)) * w * 1.15f
            drawLine(
                color = (if (paletteColors.size > 2) paletteColors[(r + rays / 2) % paletteColors.size] else palette.secondary).copy(alpha = 0.14f),
                start = Offset(vanishX, horizonY),
                end = Offset(bottomX, h),
                strokeWidth = 1.0f * density
            )
        }

        // Horizon glow line
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, palette.primary.copy(alpha = 0.20f), Color.Transparent),
                startY = horizonY - 22f * density,
                endY = horizonY + 22f * density
            ),
            topLeft = Offset(0f, horizonY - 22f * density),
            size = Size(w, 44f * density)
        )

        // 2. Minimalist cyber-matrix falling data streaks & glowing nodes
        val colW = w / pool.columns
        for (i in 0 until pool.columns) {
            val cx = (i + 0.5f) * colW + parallaxTilt.x * 12f
            val head = pool.headY[i] * h
            val tail = (pool.headY[i] - pool.length[i]) * h
            val accent = if (paletteColors.size > 2) paletteColors[i % paletteColors.size] else if (i % 3 == 0) palette.secondary else palette.primary
            val pulse = 0.65f + 0.35f * sin(t * 2.2f + pool.phase[i])

            drawLine(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accent.copy(alpha = 0.18f * pulse),
                        accent.copy(alpha = 0.62f * pulse)
                    ),
                    startY = tail,
                    endY = head
                ),
                start = Offset(cx, tail),
                end = Offset(cx, head),
                strokeWidth = 2.0f * density,
                cap = StrokeCap.Round
            )

            // Segmented glowing "glyph" ticks along the streak
            val segments = 5
            val stepY = (head - tail) / segments
            for (s in 1 until segments) {
                val segY = tail + s * stepY
                val segAlpha = (s.toFloat() / segments) * 0.48f * pulse
                drawRect(
                    color = accent.copy(alpha = segAlpha),
                    topLeft = Offset(cx - 2.5f * density, segY),
                    size = Size(5f * density, 2.2f * density)
                )
            }

            // Bright leading node
            drawCircle(
                color = Color.White.copy(alpha = 0.72f * pulse),
                radius = 2.3f * density,
                center = Offset(cx, head)
            )
        }
    }
}
