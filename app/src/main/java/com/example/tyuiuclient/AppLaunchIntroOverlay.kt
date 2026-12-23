package com.example.tyuiuclient

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private class IntroSparkPool(val count: Int = 36) {
    val angle = FloatArray(count)
    val speed = FloatArray(count)
    val radius = FloatArray(count)
    val colorSlot = IntArray(count)

    init {
        val rnd = Random(202612)
        for (i in 0 until count) {
            angle[i] = (i.toFloat() / count) * (2f * PI.toFloat()) + (rnd.nextFloat() - 0.5f) * 0.22f
            speed[i] = 0.24f + rnd.nextFloat() * 0.34f
            radius[i] = 2.0f + rnd.nextFloat() * 3.4f
            colorSlot[i] = i % 3
        }
    }
}

/**
 * High-impact 60+ fps cinematic cold-launch intro overlay (~1.35s total, tap to skip):
 * - Phase 1 (0..450ms): 3 neon shockwave rings, 36-spark radial burst, elastic emblem pop-in.
 * - Phase 2 (400..950ms): Specular light sweep across emblem, kinetic "TIU CLIENT" reveal, neon energy bar.
 * - Phase 3 (950..1350ms): Cinematic zoom-out + alpha dissolve unveiling the app cleanly.
 */
@Composable
fun AppLaunchIntroOverlay(
    selectedVariant: AppIconVariant,
    customIconVersion: Long,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalAppPalette.current
    val sparks = remember { IntroSparkPool(36) }

    val customIconFile = remember(customIconVersion) { AppIconManager.customIconFile(context) }
    val hasCustomIcon = remember(customIconFile, customIconVersion) {
        customIconFile.exists() && customIconFile.length() > 0L
    }

    val emblemScale = remember { Animatable(0.35f) }
    val emblemAlpha = remember { Animatable(0f) }
    val sweepProgress = remember { Animatable(-0.4f) }
    val barProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    val letters = remember { "TIU CLIENT".toList() }
    val letterAnims = remember { letters.map { Animatable(0f) } }

    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var skipping by remember { mutableStateOf(false) }
    var exitRequested by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }
    val finish by rememberUpdatedState(onFinished)

    // Continuous 60+ fps frame clock for shockwaves & sparks
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                elapsedSec = ((now - startNanos) / 1_000_000_000f).coerceAtLeast(0f)
            }
        }
    }

    // Master choreographed timeline
    LaunchedEffect(Unit) {
        // Phase 1: Elastic emblem pop-in
        launch {
            emblemAlpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }

        // Phase 2: Specular light sweep + kinetic title + neon energy bar
        delay(320L)
        launch {
            sweepProgress.animateTo(1.45f, tween(580, easing = FastOutSlowInEasing))
        }
        launch {
            barProgress.animateTo(1f, tween(540, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)))
        }
        val letterEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
        letters.forEachIndexed { idx, _ ->
            launch {
                delay(idx * 28L)
                letterAnims[idx].animateTo(1f, tween(320, easing = letterEase))
            }
        }

        // Phase 3: Cinematic zoom-dissolve out
        delay(660L)
        exitRequested = true
    }

    LaunchedEffect(exitRequested, skipping) {
        if (exitRequested && !finished) {
            exitProgress.animateTo(1f, tween(if (skipping) 180 else 360, easing = FastOutSlowInEasing))
            finished = true
            finish()
        }
    }

    val exit = exitProgress.value.coerceIn(0f, 1f)
    val rootAlpha = (1f - exit).coerceIn(0f, 1f)
    val rootScale = 1f + exit * 0.12f

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .zIndex(25f)
            .graphicsLayer {
                alpha = rootAlpha
                scaleX = rootScale
                scaleY = rootScale
            }
            .background(Color(0xFF07090F))
            .pointerInput(Unit) {
                detectTapGestures {
                    skipping = true
                    exitRequested = true
                }
            }
    ) {
        // Shockwave rings + 36-spark radial burst + ambient aura
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f - 28.dp.toPx()
            val maxR = size.minDimension * 0.62f
            val t = elapsedSec

            // Ambient radial core glow
            val glowProgress = (t / 0.55f).coerceIn(0f, 1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primary.copy(alpha = 0.30f * glowProgress),
                        palette.secondary.copy(alpha = 0.14f * glowProgress),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = maxR * (0.45f + 0.35f * glowProgress)
                ),
                radius = maxR * (0.45f + 0.35f * glowProgress),
                center = Offset(cx, cy)
            )

            // 3 concentric expanding shockwave rings
            for (rIdx in 0 until 3) {
                val ringT = ((t - rIdx * 0.11f) / 0.85f).coerceIn(0f, 1f)
                if (ringT <= 0f || ringT >= 1f) continue
                val eased = 1f - (1f - ringT).pow(3)
                val ringRadius = 36.dp.toPx() + eased * maxR * (0.85f + rIdx * 0.14f)
                val ringAlpha = (1f - ringT).pow(1.6f) * 0.68f
                val ringColor = if (rIdx % 2 == 0) palette.primary else palette.secondary
                drawCircle(
                    color = ringColor.copy(alpha = ringAlpha),
                    radius = ringRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = (3.6f - ringT * 2.4f).coerceAtLeast(0.8f).dp.toPx())
                )
            }

            // 36 radial micro-sparks decelerating outward
            val sparkT = (t / 0.95f).coerceIn(0f, 1f)
            if (sparkT > 0f && sparkT < 1f) {
                val distEase = 1f - (1f - sparkT).pow(2.8f)
                val fadeAlpha = (1f - sparkT).pow(1.3f)
                for (i in 0 until sparks.count) {
                    val dist = 30.dp.toPx() + distEase * maxR * sparks.speed[i] * 2.1f
                    val px = cx + cos(sparks.angle[i]) * dist
                    val py = cy + sin(sparks.angle[i]) * dist
                    val c = when (sparks.colorSlot[i]) {
                        0 -> palette.primary
                        1 -> palette.secondary
                        else -> Color.White
                    }
                    val dotR = sparks.radius[i] * density * (1f - sparkT * 0.55f)
                    drawCircle(
                        color = c.copy(alpha = fadeAlpha * 0.30f),
                        radius = dotR * 2.2f,
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = c.copy(alpha = fadeAlpha * 0.95f),
                        radius = dotR,
                        center = Offset(px, py)
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // App emblem with elastic pop-in & diagonal specular light sweep
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(106.dp)
                    .graphicsLayer {
                        scaleX = emblemScale.value
                        scaleY = emblemScale.value
                        alpha = emblemAlpha.value
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(selectedVariant.previewBg))
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(listOf(palette.primary, palette.secondary)),
                        shape = RoundedCornerShape(28.dp)
                    )
            ) {
                if (hasCustomIcon) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(customIconFile)
                            .memoryCacheKey("custom_app_icon_$customIconVersion")
                            .diskCacheKey("custom_app_icon_$customIconVersion")
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .border(
                                width = 2.2.dp,
                                color = selectedVariant.previewAccent.copy(alpha = 0.9f),
                                shape = RoundedCornerShape(18.dp)
                            )
                    ) {
                        Text(
                            text = "T",
                            color = selectedVariant.previewFg,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = selectedVariant.fontFamily
                        )
                    }
                }

                // Diagonal specular sheen sweeping across the emblem
                val sw = sweepProgress.value
                if (sw > -0.35f && sw < 1.4f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val bandX = sw * size.width
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.48f),
                                    Color.Transparent
                                ),
                                start = Offset(bandX - size.width * 0.28f, 0f),
                                end = Offset(bandX + size.width * 0.28f, size.height)
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))

            // Kinetic letter-by-letter "TIU CLIENT" reveal
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                letters.forEachIndexed { idx, ch ->
                    val p = letterAnims[idx].value
                    Text(
                        text = ch.toString(),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp,
                        color = Color.White,
                        style = TextStyle(
                            shadow = Shadow(
                                color = palette.primary.copy(alpha = 0.85f),
                                offset = Offset(0f, 0f),
                                blurRadius = 14f
                            )
                        ),
                        modifier = Modifier.graphicsLayer {
                            alpha = p.coerceIn(0f, 1f)
                            translationY = (1f - p) * 28f
                            scaleX = 0.85f + 0.15f * p
                            scaleY = 0.85f + 0.15f * p
                        }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Thin glowing neon energy bar
            Canvas(
                modifier = Modifier
                    .width(148.dp)
                    .height(4.dp)
            ) {
                val filledW = size.width * barProgress.value.coerceIn(0f, 1f)
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.10f),
                    size = size,
                    cornerRadius = CornerRadius(8f, 8f)
                )
                if (filledW > 1f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(palette.primary, palette.secondary)),
                        size = Size(filledW, size.height),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
            }
        }
    }
}
