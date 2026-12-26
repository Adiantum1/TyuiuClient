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

internal const val MOLTEN_LAVA_BG_MODE = 9

/** Domain-warped, multi-scale value noise. Time only advects/deforms the continuous field,
 * never re-randomizes pixels. All coordinates use the shorter physical viewport side. */
internal object MoltenLavaField {
    private fun fract(x: Float) = x - floor(x)
    private fun hash(x: Float, y: Float): Float {
        val a = fract(x * 0.1031f + 0.17f)
        val b = fract(y * 0.1030f + 0.31f)
        val c = a * (b + 19.19f) + b * (a + 11.73f)
        return fract((a + c) * (b + c))
    }
    private fun mix(a: Float, b: Float, f: Float) = a + (b - a) * f
    internal fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    private fun noise(x: Float, y: Float): Float {
        val i = floor(x); val j = floor(y)
        var u = x - i; var v = y - j
        u *= u * (3f - 2f * u); v *= v * (3f - 2f * v)
        return mix(mix(hash(i, j), hash(i + 1, j), u),
            mix(hash(i, j + 1), hash(i + 1, j + 1), u), v)
    }
    private fun fbm(x0: Float, y0: Float): Float {
        var x = x0; var y = y0; var weight = 0.55f; var result = 0f
        repeat(4) {
            result += weight * noise(x, y)
            val nx = 1.65f * x - 1.19f * y + 9.2f
            y = 1.19f * x + 1.65f * y + 2.7f
            x = nx; weight *= 0.5f
        }
        return result / 1.03125f
    }
    fun terrain(x: Float, y: Float, seconds: Float): Float {
        val t = seconds * 0.038f
        val px = x * 2.75f + t * 0.32f + 1.8f
        val py = y * 2.75f - t * 0.42f + 4.1f
        val wx = fbm(px * 0.71f + t * 0.11f, py * 0.71f + 2.2f)
        val wy = fbm(px * 0.71f + 4.3f, py * 0.71f - t * 0.13f)
        return fbm(px + 2.3f * (wx - 0.5f), py + 2.3f * (wy - 0.5f))
    }
    /** The channels cut through the solid field; rough edges and directional shadow add relief. */
    fun pixel(x: Float, y: Float, seconds: Float, palette: List<Color>): Int {
        val t = seconds * 0.038f
        val rock = terrain(x, y, seconds)
        val fine = noise(x * 31f + 0.2f * t, y * 31f - 0.5f * t)
        val fold = fbm(x * 9f + rock * 2.7f + t * 0.18f, y * 9f - rock * 3.2f)
        val d = abs(rock - 0.49f) + 0.024f * (fold - 0.5f)
        val edge = 1f - smooth(0.055f, 0.100f, d)
        val heat = (1f - smooth(0.008f, 0.065f, d)) * (0.66f + 0.34f * fold)
        val rim = (1f - smooth(0.102f, 0.167f, d)) * (1f - edge)
        val step = 0.009f
        val slope = (terrain(x - step, y - step, seconds) - rock) * 15f
        val relief = (0.36f + 0.58f * fold + 0.55f * slope + 0.08f * fine).coerceIn(0.08f, 1f)
        val tint = palette[0]; val cobalt = palette[1]
        val ridge = 0.5f + 0.5f * sin(fold * 43f + t + rock * 9f)
        val strata = 0.35f + 0.36f * ridge + 0.29f * fine
        val shade = (0.22f + 0.78f * relief) * strata
        val huePos = (fold * 0.72f + fine * 0.28f).coerceIn(0f, 1f)
        val accent = if (palette.size <= 2) tint else {
            val pos = huePos * (palette.size - 2)
            val i = pos.toInt().coerceIn(0, palette.size - 3)
            val a = if (i == 0) tint else palette[i + 1]
            val b = palette[i + 2]
            androidx.compose.ui.graphics.lerp(a, b, pos - i)
        }
        val spark = smooth(0.93f, 0.998f, noise(x * 83f + t * 0.12f, y * 83f - t * 0.26f)) *
            (0.24f + 0.76f * fine) * edge
        fun channel(hot: Float, cold: Float, extra: Float, dark: Float, burnt: Float, gold: Float, white: Float): Int {
            val stone = dark + cold * (0.16f * shade + 0.11f * smooth(0.72f, 1f, ridge) * relief + rim * (0.19f + 0.18f * relief))
            val molten = mix(burnt, mix(hot, extra, 0.37f), smooth(0.04f, 0.58f, heat))
            val core = mix(molten, gold, smooth(0.42f, 0.85f, heat))
            val lit = core * (0.80f + 0.20f * relief) + white * spark * 0.20f
            val v = mix(stone, lit, edge) + rim * heat * gold * 0.08f
            return (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        }
        return (0xFF shl 24) or (channel(tint.red,cobalt.red,accent.red,0.018f,0.38f,1f,1f) shl 16) or
            (channel(tint.green,cobalt.green,accent.green,0.024f,0.045f,0.80f,0.9f) shl 8) or
            channel(tint.blue,cobalt.blue,accent.blue,0.042f,0.018f,0.17f,0.55f)
    }
    fun resolution(width: Float, height: Float): Pair<Int, Int> {
        if (width <= 0f || height <= 0f) return 1 to 1
        val scale = min(94f / min(width,height), sqrt(12_000f / (width * height)))
        return (width * scale).toInt().coerceIn(1,12_000) to (height * scale).toInt().coerceIn(1,12_000)
    }
}

private const val MOLTEN_AGSL = """
uniform float2 viewport;
uniform float time;
uniform float3 stops[6];
uniform float count;
float h(float2 p) {
    float a=fract(p.x*0.1031+0.17), b=fract(p.y*0.1030+0.31);
    float c=a*(b+19.19)+b*(a+11.73);
    return fract((a+c)*(b+c));
}
float n(float2 p) {
    float2 i=floor(p), u=fract(p);
    u=u*u*(3.0-2.0*u);
    return mix(mix(h(i),h(i+float2(1,0)),u.x),mix(h(i+float2(0,1)),h(i+float2(1,1)),u.x),u.y);
}
float fb(float2 p) {
    float w=0.55, s=0.0;
    for(int i=0;i<4;i++) {
        s+=w*n(p);
        p=float2(1.65*p.x-1.19*p.y+9.2,1.19*p.x+1.65*p.y+2.7);
        w*=0.5;
    }
    return s/1.03125;
}
float terrain(float2 q,float t) {
    float2 p=q*2.75+float2(t*0.32+1.8,-t*0.42+4.1);
    float2 warp=float2(fb(p*0.71+float2(t*0.11,2.2)),fb(p*0.71+float2(4.3,-t*0.13)));
    return fb(p+2.3*(warp-0.5));
}
half4 main(float2 p) {
    float2 q=p/min(viewport.x,viewport.y);
    float t=time*0.038, rock=terrain(q,t);
    float fine=n(q*31.0+float2(0.2*t,-0.5*t));
    float fold=fb(q*9.0+float2(rock*2.7+t*0.18,-rock*3.2));
    float d=abs(rock-0.49)+0.024*(fold-0.5);
    float edge=1.0-smoothstep(0.055,0.100,d);
    float heat=(1.0-smoothstep(0.008,0.065,d))*(0.66+0.34*fold);
    float rim=(1.0-smoothstep(0.102,0.167,d))*(1.0-edge);
    float slope=(terrain(q-float2(0.009),t)-rock)*15.0;
    float relief=clamp(0.36+0.58*fold+0.55*slope+0.08*fine,0.08,1.0);
    float ridge=0.5+0.5*sin(fold*43.0+t+rock*9.0);
    float strata=0.35+0.36*ridge+0.29*fine;
    float shade=(0.22+0.78*relief)*strata;
    float3 accent=stops[0];
    float pos=clamp(fold*0.72+fine*0.28,0.0,1.0)*(count-2.0);
    if(count>2.0) {
        for(int i=0;i<4;i++) {
            if(pos>=float(i)&&pos<=float(i+1)&&float(i+2)<count) {
                float3 start=stops[0];
                if(i>0) start=stops[i+1];
                accent=mix(start,stops[i+2],pos-float(i));
            }
        }
    }
    float spark=smoothstep(0.93,0.998,n(q*83.0+float2(t*0.12,-t*0.26)))*(0.24+0.76*fine)*edge;
    float3 stone=float3(0.018,0.024,0.042)+stops[1]*(0.16*shade+0.11*smoothstep(0.72,1.0,ridge)*relief+rim*(0.19+0.18*relief));
    float3 gold=float3(1.0,0.80,0.17);
    float3 molten=mix(float3(0.38,0.045,0.018),mix(stops[0],accent,0.37),smoothstep(0.04,0.58,heat));
    float3 core=mix(molten,gold,smoothstep(0.42,0.85,heat));
    float3 lit=core*(0.80+0.20*relief)+float3(1.0,0.9,0.55)*spark*0.20;
    return half4(half3(clamp(mix(stone,lit,edge)+rim*heat*gold*0.08,0.0,1.0)),1.0);
}
"""

/** Preserve the defining hot/cold contrast; manual swatches influence the full field. */
internal fun moltenColors(palette: AppAccentPalette): List<Color> {
    val hot = Color(0xFFFF6519)
    val cool = Color(0xFF376DD0)
    if (!palette.manual) return listOf(hot, cool)
    return listOf(
        androidx.compose.ui.graphics.lerp(hot,palette.primary,0.70f),
        androidx.compose.ui.graphics.lerp(cool,palette.secondary,0.65f)
    ) + palette.extraColors.map { androidx.compose.ui.graphics.lerp(hot,it,0.72f) }
}

@RequiresApi(33)
internal class MoltenLavaGpu {
    private val shader=RuntimeShader(MOLTEN_AGSL)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { shader=this@MoltenLavaGpu.shader }
    private val stops=FloatArray(18)
    fun configure(width:Float,height:Float,time:Float,colors:List<Color>) {
        shader.setFloatUniform("viewport",width,height)
        shader.setFloatUniform("time",time)
        for(i in 0..5) {
            val c=colors[i.coerceAtMost(colors.lastIndex)]
            stops[i*3]=c.red;stops[i*3+1]=c.green;stops[i*3+2]=c.blue
        }
        shader.setFloatUniform("stops",stops)
        shader.setFloatUniform("count",colors.size.toFloat())
    }
    fun draw(canvas:android.graphics.Canvas,width:Float,height:Float,time:Float,colors:List<Color>) {
        configure(width,height,time,colors)
        canvas.drawRect(0f,0f,width,height,paint)
    }
}

private class MoltenLavaCpu {
    private var bitmap: Bitmap?=null
    private var pixels=IntArray(0)
    private val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    private val target=RectF()
    private var lastTime=Float.NaN
    private var lastColors:List<Color> = emptyList()
    fun draw(canvas:android.graphics.Canvas,width:Float,height:Float,time:Float,colors:List<Color>) {
        val (w,h)=MoltenLavaField.resolution(width,height)
        val resize=bitmap?.width!=w||bitmap?.height!=h
        if(resize) {
            bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            pixels=IntArray(w*h)
        }
        val image=requireNotNull(bitmap)
        if(resize||time!=lastTime||colors!=lastColors) {
            val side=min(width,height)
            for(row in 0 until h) for(col in 0 until w) {
                pixels[row*w+col]=MoltenLavaField.pixel(
                    (col+0.5f)/w*width/side,(row+0.5f)/h*height/side,time,colors)
            }
            image.setPixels(pixels,0,w,0,0,w,h)
            lastTime=time;lastColors=colors
        }
        target.set(0f,0f,width,height)
        canvas.drawBitmap(image,null,target,paint)
    }
}

@Composable
internal fun MoltenLavaBackground(modifier:Modifier=Modifier) {
    val palette=LocalAppPalette.current
    val colors=remember(palette) { moltenColors(palette) }
    val resumed=rememberIsLifecycleResumed()
    var time by remember { mutableFloatStateOf(0f) }
    var gpu by remember {
        mutableStateOf(if(Build.VERSION.SDK_INT>=33) runCatching { MoltenLavaGpu() }.getOrNull() else null)
    }
    val cpu=remember { MoltenLavaCpu() }
    LaunchedEffect(resumed,gpu!=null) {
        if(!resumed) return@LaunchedEffect
        val motion=coroutineContext[MotionDurationScale]
        var last=0L;var elapsed=0f
        while(true) {
            val speed=motion?.scaleFactor?:1f
            if(speed<=0f) { last=0L;elapsed=0f;delay(250L);continue }
            withFrameNanos { now ->
                if(last!=0L) {
                    elapsed+=((now-last)/1_000_000_000f).coerceIn(0f,0.12f)
                    if(elapsed>=if(gpu!=null) 1f/24f else 1f/12f) {
                        time+=elapsed/speed.coerceAtLeast(0.5f);elapsed=0f
                    }
                }
                last=now
            }
        }
    }
    Canvas(modifier.fillMaxSize()) {
        if(size.width<=0f||size.height<=0f) return@Canvas
        drawIntoCanvas {
            val canvas=it.nativeCanvas
            val renderer=gpu
            if(Build.VERSION.SDK_INT>=33&&renderer!=null) {
                try { renderer.draw(canvas,size.width,size.height,time,colors) }
                catch(_:RuntimeException) { gpu=null;cpu.draw(canvas,size.width,size.height,time,colors) }
            } else cpu.draw(canvas,size.width,size.height,time,colors)
        }
    }
}