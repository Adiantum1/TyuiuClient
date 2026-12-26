package com.example.tyuiuclient

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlinx.coroutines.delay
import kotlin.coroutines.coroutineContext
import kotlin.math.*

internal const val LAVA_LAMP_BG_MODE = 8

/** Geometry is in units of the shorter viewport side, so wax never stretches. */
internal object LavaLampGeometry {
    const val BALLS = 7
    const val ISO = 1.30f
    private val periods = floatArrayOf(32f, 37f, 43f, 35f, 39f)
    private val phases = floatArrayOf(0.06f, 0.26f, 0.48f, 0.67f, 0.86f)
    private val anchors = floatArrayOf(0.39f, 0.65f, 0.46f, 0.30f, 0.62f)
    private val radii = floatArrayOf(0.19f, 0.21f, 0.17f, 0.16f, 0.22f)

    fun sample(t: Float, width: Float, height: Float, out: FloatArray) {
        require(out.size >= BALLS * 3 && width > 0f && height > 0f)
        fun ball(i: Int, x: Float, y: Float, radius: Float) {
            out[3 * i] = x; out[3 * i + 1] = y; out[3 * i + 2] = radius
        }
        // Wax reservoirs stay near each end of the lamp; nearby rising/sinking
        // masses actually join them through the shared implicit surface.
        ball(0, width * (0.50f + 0.10f * sin(t * 0.085f)), height * 1.025f, 0.34f + 0.035f * sin(t * 0.12f))
        ball(1, width * (0.47f + 0.10f * sin(t * 0.071f + 2f)), -height * 0.025f, 0.25f + 0.028f * sin(t * 0.11f + 1f))
        for (i in periods.indices) {
            val phase = 2f * PI.toFloat() * (t / periods[i] + phases[i])
            // Accelerate gently from the hot bottom, coast up, then cool and sink;
            // the cosine path reverses smoothly, with no teleports or hard resets.
            val rise = 0.5f - 0.5f * cos(phase)
            val x = width * (anchors[i] + 0.13f * sin(phase + i * 1.37f) + 0.065f * sin(t * 0.137f + i * 2.2f))
            val y = height * (0.94f - rise * 0.89f)
            val radius = radii[i] * (1f + 0.13f * cos(phase + 0.35f) + 0.062f * sin(t * 0.21f + i))
            ball(i + 2, x, y, radius)
        }
    }

    fun field(x: Float, y: Float, blobs: FloatArray): Float {
        var f = 0f
        for (i in 0 until blobs.size / 3) {
            val j = i * 3
            val dx = x - blobs[j]; val dy = y - blobs[j + 1]
            val r = blobs[j + 2]
            f += r * r / (dx * dx + dy * dy + 0.0014f)
        }
        return f
    }

    fun smooth(low: Float, high: Float, value: Float): Float {
        val x = ((value - low) / (high - low)).coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}

private const val LAVA_AGSL = """
uniform float2 viewport;
uniform float3 blobs[7];
uniform float3 waxA;
uniform float3 waxB;
uniform float3 waxStops[6];
uniform float waxCount;
half4 main(float2 p) {
    float2 uv = p / viewport;
    float2 q = p / min(viewport.x, viewport.y);
    float f = 0.0;
    float2 g = float2(0.0);
    for (int i = 0; i < 7; ++i) {
        float2 delta = q - blobs[i].xy;
        float d2 = dot(delta, delta) + 0.0014;
        float r2 = blobs[i].z * blobs[i].z;
        f += r2 / d2;
        g -= 2.0 * r2 * delta / (d2 * d2);
    }
    float edge = smoothstep(1.18, 1.42, f);
    float depth = smoothstep(1.30, 3.8, f);
    float rim = clamp((-0.25 * g.x - 0.75 * g.y) / (1.0 + abs(g.x) + abs(g.y)), 0.0, 1.0);
    float warmth = smoothstep(0.10, 0.95, uv.y);
    float3 wax = mix(waxA, waxB, warmth);
    if (waxCount > 2.0) {
        float position = warmth * (waxCount - 1.0);
        // Fixed loop/array to support shader verification on API 33.
        for (int i = 0; i < 5; ++i) {
            if (position >= float(i) && position <= float(i + 1) && float(i + 1) < waxCount) {
                wax = mix(waxStops[i], waxStops[i + 1], position - float(i));
            }
        }
    }
    float vignette = 1.0 - 0.32 * abs(uv.x - 0.5);
    float3 bg = mix(float3(0.048, 0.030, 0.086), float3(0.092, 0.039, 0.065), uv.y) * vignette;
    float glow = smoothstep(0.72, 1.38, f) * 0.075;
    bg += wax * glow;
    float3 waxLit = wax * (0.38 + 0.42 * depth + 0.16 * rim);
    return half4(half3(mix(bg, waxLit, edge)), 1.0);
}
"""

@RequiresApi(33)
internal class LavaGpuRenderer {
    private val shader = RuntimeShader(LAVA_AGSL)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = this@LavaGpuRenderer.shader }
    internal fun configure(width: Float, height: Float, blobs: FloatArray, a: Color, b: Color, extras: List<Color> = emptyList()) {
        shader.setFloatUniform("viewport", width, height)
        shader.setFloatUniform("blobs", blobs)
        shader.setFloatUniform("waxA", a.red, a.green, a.blue)
        shader.setFloatUniform("waxB", b.red, b.green, b.blue)
        val stops = (listOf(a, b) + extras).take(6)
        val channels = FloatArray(18)
        for (i in 0 until 6) {
            val color = stops[minOf(i, stops.lastIndex)]
            channels[i * 3] = color.red
            channels[i * 3 + 1] = color.green
            channels[i * 3 + 2] = color.blue
        }
        shader.setFloatUniform("waxStops", channels)
        shader.setFloatUniform("waxCount", stops.size.toFloat())
    }
    fun draw(canvas: android.graphics.Canvas, width: Float, height: Float, blobs: FloatArray, a: Color, b: Color, extras: List<Color> = emptyList()) {
        configure(width, height, blobs, a, b, extras)
        canvas.drawRect(0f, 0f, width, height, paint)
    }
}

/** API 26–32 and shader-error fallback: same scalar field, AA at low resolution. */
internal object LavaLampRaster {
    const val MAX_PIXELS = 17_000

    /** Same piecewise-linear wax gradient as the shader, in the original warm coordinate. */
    fun waxColor(stops: List<Color>, v: Float): Color {
        require(stops.size >= 2)
        val position = LavaLampGeometry.smooth(0.10f, 0.95f, v) * stops.lastIndex
        val low = position.toInt().coerceIn(0, stops.lastIndex - 1)
        val fraction = position - low
        val a = stops[low]
        val b = stops[low + 1]
        fun mix(x: Float, y: Float) = x + (y - x) * fraction
        return Color(mix(a.red, b.red), mix(a.green, b.green), mix(a.blue, b.blue))
    }
    fun resolution(width: Float, height: Float): Pair<Int, Int> {
        if (width <= 0f || height <= 0f) return 1 to 1
        val scale = min(96f / min(width, height), sqrt(MAX_PIXELS.toFloat() / (width * height)))
        return (width * scale).toInt().coerceIn(1, MAX_PIXELS) to (height * scale).toInt().coerceIn(1, MAX_PIXELS)
    }

    // CPU scalar field and analytic gradient equivalent to the GPU shader.
    fun pixel(x: Float, y: Float, u: Float, v: Float, blobs: FloatArray,
              ar: Float, ag: Float, ab: Float, br: Float, bg: Float, bb: Float): Int {
        var field = 0f; var gx = 0f; var gy = 0f
        for (i in 0 until LavaLampGeometry.BALLS) {
            val j = i * 3
            val dx = x - blobs[j]; val dy = y - blobs[j + 1]
            val d2 = dx * dx + dy * dy + 0.0014f
            val r2 = blobs[j + 2] * blobs[j + 2]
            field += r2 / d2
            val gradient = -2f * r2 / (d2 * d2)
            gx += gradient * dx; gy += gradient * dy
        }
        val edge = LavaLampGeometry.smooth(1.18f, 1.42f, field)
        val depth = LavaLampGeometry.smooth(1.30f, 3.8f, field)
        val rim = ((-0.25f * gx - 0.75f * gy) / (1f + abs(gx) + abs(gy))).coerceIn(0f, 1f)
        val warmth = LavaLampGeometry.smooth(0.10f, 0.95f, v)
        val vignette = 1f - 0.32f * abs(u - 0.5f)
        val glow = LavaLampGeometry.smooth(0.72f, 1.38f, field) * 0.075f
        val shade = 0.38f + 0.42f * depth + 0.16f * rim
        fun channel(a: Float, b: Float, low: Float, high: Float): Int {
            val wax = a + (b - a) * warmth
            val base = (low + (high - low) * v) * vignette + wax * glow
            return ((base + (wax * shade - base) * edge).coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        }
        return (0xFF shl 24) or (channel(ar, br, 0.048f, 0.092f) shl 16) or
            (channel(ag, bg, 0.030f, 0.039f) shl 8) or channel(ab, bb, 0.086f, 0.065f)
    }
}

private class LavaCpuRenderer {
    private var bitmap: Bitmap? = null
    private var pixels = IntArray(0)
    private val target = RectF()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var lastTime = Float.NaN
    private var lastWidth = 0f
    private var lastHeight = 0f
    private var lastA = Color.Unspecified
    private var lastB = Color.Unspecified
    private var lastExtras: List<Color> = emptyList()
    fun draw(canvas: android.graphics.Canvas, width: Float, height: Float, blobs: FloatArray, a: Color, b: Color, time: Float, extras: List<Color> = emptyList()) {
        val (w, h) = LavaLampRaster.resolution(width, height)
        if (bitmap?.width != w || bitmap?.height != h) {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            pixels = IntArray(w * h)
        }
        val current = requireNotNull(bitmap)
        if (time != lastTime || width != lastWidth || height != lastHeight || a != lastA || b != lastB || extras != lastExtras) {
            val side = min(width, height)
            val unitW = width / side; val unitH = height / side
            val ar = a.red; val ag = a.green; val ab = a.blue; val br = b.red; val bg = b.green; val bb = b.blue
            val stops = if (extras.isEmpty()) emptyList() else (listOf(a, b) + extras).take(6)
            for (row in 0 until h) {
                val v = (row + 0.5f) / h
                val y = v * unitH
                val wax = if (stops.isEmpty()) null else LavaLampRaster.waxColor(stops, v)
                val ra = wax?.red ?: ar; val ga = wax?.green ?: ag; val ba = wax?.blue ?: ab
                val rb = wax?.red ?: br; val gb = wax?.green ?: bg; val bbRow = wax?.blue ?: bb
                for (col in 0 until w) {
                    val u = (col + 0.5f) / w
                    pixels[row * w + col] = LavaLampRaster.pixel(u * unitW, y, u, v, blobs, ra, ga, ba, rb, gb, bbRow)
                }
            }
            current.setPixels(pixels, 0, w, 0, 0, w, h)
            lastTime = time; lastWidth = width; lastHeight = height; lastA = a; lastB = b; lastExtras = extras.toList()
        }
        target.set(0f, 0f, width, height)
        canvas.drawBitmap(current, null, target, paint)
    }
}

@Composable
internal fun LavaLampBackground(modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val resumed = rememberIsLifecycleResumed()
    var seconds by remember { mutableFloatStateOf(0f) }
    val balls = remember { FloatArray(LavaLampGeometry.BALLS * 3) }
    var gpu by remember {
        mutableStateOf(if (Build.VERSION.SDK_INT >= 33) runCatching { LavaGpuRenderer() }.getOrNull() else null)
    }
    val cpu = remember { LavaCpuRenderer() }
    LaunchedEffect(resumed, gpu != null) {
        if (!resumed) return@LaunchedEffect
        var last = 0L
        var sinceDraw = 0f
        val motion = coroutineContext[MotionDurationScale]
        while (true) {
            val speed = motion?.scaleFactor ?: 1f
            if (speed <= 0f) { last = 0L; sinceDraw = 0f; delay(250L); continue }
            withFrameNanos { now ->
                if (last != 0L) {
                    sinceDraw += ((now - last) / 1_000_000_000f).coerceIn(0f, 0.08f)
                    // Wax evolves slowly; 30 FPS is sufficient and lighter on the glass backdrop.
                    val interval = if (gpu != null) 1f / 30f else 1f / 24f
                    if (sinceDraw >= interval) {
                        seconds += sinceDraw / speed.coerceAtLeast(0.5f)
                        sinceDraw = 0f
                    }
                }
                last = now
            }
        }
    }
    Canvas(modifier.fillMaxSize()) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val side = min(size.width, size.height)
        LavaLampGeometry.sample(seconds, size.width / side, size.height / side, balls)
        drawIntoCanvas { composeCanvas ->
            val canvas = composeCanvas.nativeCanvas
            val renderer = gpu
            if (Build.VERSION.SDK_INT >= 33 && renderer != null) {
                try { renderer.draw(canvas, size.width, size.height, balls, palette.primary, palette.secondary, palette.extraColors) }
                catch (_: RuntimeException) {
                    gpu = null
                    cpu.draw(canvas, size.width, size.height, balls, palette.primary, palette.secondary, seconds, palette.extraColors)
                }
            } else cpu.draw(canvas, size.width, size.height, balls, palette.primary, palette.secondary, seconds, palette.extraColors)
        }
    }
}