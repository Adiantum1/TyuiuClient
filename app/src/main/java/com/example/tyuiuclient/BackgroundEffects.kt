package com.example.tyuiuclient

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Helper to detect media type and persist access to a user-picked background URI.
 * Tries persistable URI permission first, with automatic fallback copy into internal filesDir
 * so the background stays available across app restarts and reboots.
 */
suspend fun persistCustomBackgroundMedia(
    context: Context,
    uri: Uri
): Pair<String, CustomBgType>? = withContext(Dispatchers.IO) {
    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
    val pathHint = uri.toString().lowercase()
    val type = when {
        mime.startsWith("video/") || pathHint.endsWith(".mp4") || pathHint.endsWith(".webm") || pathHint.endsWith(".mkv") ->
            CustomBgType.VIDEO
        mime == "image/gif" || pathHint.endsWith(".gif") ->
            CustomBgType.GIF
        mime.startsWith("image/") ->
            CustomBgType.PHOTO
        else -> CustomBgType.PHOTO
    }

    val tookPermission = runCatching {
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
        true
    }.getOrDefault(false)

    if (tookPermission) {
        return@withContext uri.toString() to type
    }

    // Fallback: copy to app-private storage so URI never expires
    val ext = when (type) {
        CustomBgType.VIDEO -> "mp4"
        CustomBgType.GIF -> "gif"
        CustomBgType.PHOTO -> "jpg"
        CustomBgType.NONE -> "bin"
    }
    val dir = File(context.filesDir, "custom_bg").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    val outFile = File(dir, "bg_${System.currentTimeMillis()}.$ext")
    val copied = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            outFile.outputStream().use { output -> input.copyTo(output) }
        }
        outFile.exists() && outFile.length() > 0L
    }.getOrDefault(false)

    if (copied) Uri.fromFile(outFile).toString() to type else null
}

/**
 * Lifecycle-aware active state helper so background animations and players pause when backgrounded.
 */
@Composable
fun rememberIsLifecycleResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return isResumed
}

// ==================== FLOATING PARTICLES (60+ FPS, ZERO PER-FRAME ALLOCATIONS) ====================

private class ParticlePool(val count: Int) {
    val x = FloatArray(count)       // normalized [0..1]
    val y = FloatArray(count)       // normalized [0..1]
    val vx = FloatArray(count)      // normalized units / sec
    val vy = FloatArray(count)
    val baseRadius = FloatArray(count)
    val brightnessPhase = FloatArray(count)
    val brightnessSpeed = FloatArray(count)
    val wobblePhase = FloatArray(count)
    val wobbleSpeed = FloatArray(count)
    val colorSlot = IntArray(count) // 0=primary, 1=secondary, 2=white-ice

    init {
        val rnd = Random(421337)
        for (i in 0 until count) {
            x[i] = rnd.nextFloat()
            y[i] = rnd.nextFloat()
            val angle = rnd.nextFloat() * (2f * PI.toFloat())
            val speed = 0.012f + rnd.nextFloat() * 0.032f
            vx[i] = cos(angle) * speed
            vy[i] = sin(angle) * speed
            baseRadius[i] = 3.2f + rnd.nextFloat() * 7.5f
            brightnessPhase[i] = rnd.nextFloat() * (2f * PI.toFloat())
            brightnessSpeed[i] = 0.7f + rnd.nextFloat() * 1.6f
            wobblePhase[i] = rnd.nextFloat() * (2f * PI.toFloat())
            wobbleSpeed[i] = 1.1f + rnd.nextFloat() * 2.2f
            colorSlot[i] = i % 3
        }
    }

    fun step(dtSec: Float, elapsedSec: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        for (i in 0 until count) {
            // Smooth organic curl drift
            val swirl = sin(elapsedSec * 0.45f + wobblePhase[i]) * 0.012f
            val curVx = vx[i] + swirl * dt
            val curVy = vy[i] + cos(elapsedSec * 0.38f + brightnessPhase[i]) * 0.012f * dt

            // Clamp velocity gently so particles never fly off too fast
            val speed = hypot(curVx, curVy).coerceAtLeast(0.008f)
            val maxSpeed = 0.048f
            if (speed > maxSpeed) {
                val scale = maxSpeed / speed
                vx[i] = curVx * scale
                vy[i] = curVy * scale
            } else {
                vx[i] = curVx
                vy[i] = curVy
            }

            var nx = x[i] + vx[i] * dt
            var ny = y[i] + vy[i] * dt
            if (nx < -0.05f) nx = 1.05f
            if (nx > 1.05f) nx = -0.05f
            if (ny < -0.05f) ny = 1.05f
            if (ny > 1.05f) ny = -0.05f
            x[i] = nx
            y[i] = ny
        }
    }
}

/**
 * Mesmerizing 60+ fps floating particle background:
 * - Smooth organic drift
 * - Individual brightness pulsing (brighter / dimmer)
 * - Subtle squash & stretch deformation aligned with motion vector
 * - Pauses automatically when app is backgrounded
 */
@Composable
fun FloatingParticlesBackground(
    modifier: Modifier = Modifier,
    transparentBase: Boolean = false,
    particleCount: Int = 44
) {
    val palette = LocalAppPalette.current
    val isResumed = rememberIsLifecycleResumed()
    val pool = remember(particleCount) { ParticlePool(particleCount) }
    var frameNanos by remember { mutableLongStateOf(0L) }
    var elapsedSec by remember { mutableStateOf(0f) }

    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = (now - lastNanos) / 1_000_000_000f
                    elapsedSec += dt.coerceIn(0f, 0.05f)
                    pool.step(dt, elapsedSec)
                }
                lastNanos = now
                frameNanos = now
            }
        }
    }

    val particleColors = remember(palette) { palette.colors + Color(0xFFE2F1FF) }
    val baseBrush = remember(palette.primary, palette.secondary) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0A0F18),
                Color(0xFF0E1624),
                Color(0xFF080B10)
            )
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(if (transparentBase) Modifier else Modifier.background(baseBrush))
    ) {
        @Suppress("UNUSED_VARIABLE")
        val trigger = frameNanos
        val w = size.width
        val h = size.height
        val t = elapsedSec
        val densityScale = density

        for (i in 0 until pool.count) {
            val px = pool.x[i] * w
            val py = pool.y[i] * h

            // Brightness pulse in [0.22f .. 0.95f]
            val pulse = 0.5f + 0.5f * sin(t * pool.brightnessSpeed[i] + pool.brightnessPhase[i])
            val alpha = 0.20f + pulse * 0.72f

            val baseColor = if (particleColors.size > 3) particleColors[i % particleColors.size] else when (pool.colorSlot[i]) {
                0 -> palette.primary
                1 -> palette.secondary
                else -> Color(0xFFE2F1FF)
            }

            // Squash & stretch deformation along direction of movement
            val vx = pool.vx[i]
            val vy = pool.vy[i]
            val speed = hypot(vx, vy)
            val angleDeg = (atan2(vy, vx) * (180.0 / PI)).toFloat()
            val wobble = sin(t * pool.wobbleSpeed[i] + pool.wobblePhase[i]) * 0.14f
            val stretchFactor = (1.0f + (speed * 7.5f) + wobble).coerceIn(0.84f, 1.48f)
            val squashFactor = (1.0f / stretchFactor).coerceIn(0.68f, 1.20f)

            val r = pool.baseRadius[i] * densityScale * (0.88f + pulse * 0.24f)
            val rx = r * stretchFactor
            val ry = r * squashFactor

            // Soft outer glow halo
            drawCircle(
                color = baseColor.copy(alpha = alpha * 0.18f),
                radius = r * 2.5f,
                center = Offset(px, py)
            )

            // Deformed organic dot body
            rotate(degrees = angleDeg, pivot = Offset(px, py)) {
                drawOval(
                    color = baseColor.copy(alpha = alpha * 0.85f),
                    topLeft = Offset(px - rx, py - ry),
                    size = Size(rx * 2f, ry * 2f)
                )
                // Bright core specular dot
                drawOval(
                    color = Color.White.copy(alpha = alpha * 0.55f),
                    topLeft = Offset(px - rx * 0.42f, py - ry * 0.42f),
                    size = Size(rx * 0.84f, ry * 0.84f)
                )
            }
        }
    }
}

// ==================== CUSTOM MEDIA BACKGROUND (PHOTO / GIF / VIDEO) ====================

@OptIn(UnstableApi::class)
@Composable
fun CustomMediaBackground(
    uriString: String,
    type: CustomBgType,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isResumed = rememberIsLifecycleResumed()

    if (uriString.isBlank() || type == CustomBgType.NONE) {
        FloatingParticlesBackground(modifier = modifier)
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (type) {
            CustomBgType.PHOTO, CustomBgType.GIF -> {
                val imageLoader = remember(context) {
                    ImageLoader.Builder(context)
                        .components {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                add(ImageDecoderDecoder.Factory())
                            } else {
                                add(GifDecoder.Factory())
                            }
                        }
                        .build()
                }
                DisposableEffect(imageLoader) {
                    onDispose { imageLoader.shutdown() }
                }
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(Uri.parse(uriString))
                        .crossfade(true)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            CustomBgType.VIDEO -> {
                val exoPlayer = remember(uriString) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(Uri.parse(uriString)))
                        repeatMode = Player.REPEAT_MODE_ALL
                        volume = 0f
                        playWhenReady = true
                        prepare()
                    }
                }

                LaunchedEffect(exoPlayer, isResumed) {
                    if (isResumed) exoPlayer.play() else exoPlayer.pause()
                }

                DisposableEffect(exoPlayer) {
                    onDispose {
                        exoPlayer.stop()
                        exoPlayer.release()
                    }
                }

                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = exoPlayer
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) {
                            view.player = exoPlayer
                        }
                    }
                )
            }

            CustomBgType.NONE -> Unit
        }

        // Subtle dark scrim so frosted tiles and text always remain effortlessly readable
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070A0F).copy(alpha = 0.42f))
        )
    }
}

// ==================== UNIFIED BACKGROUND HOST WITH PARALLAX ====================

@Composable
internal fun AppBackgroundHost(
    bgMode: Int,
    customBgUri: String,
    customBgType: CustomBgType,
    particlesOverlayOnCustomBg: Boolean,
    parallaxTilt: Offset,
    modifier: Modifier = Modifier,
    dotJellyInput: DotJellyInput? = null,
    treeController: TreeSimulationController? = null
) {
    val maxShiftPx = 28f
    val lightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.45f
    val parallaxModifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
            // Slight overscan (1.07x) so parallax tilt never reveals black screen edges
            val hasTilt = parallaxTilt != Offset.Zero
            scaleX = if (hasTilt) 1.07f else 1f
            scaleY = if (hasTilt) 1.07f else 1f
            translationX = parallaxTilt.x * maxShiftPx
            translationY = parallaxTilt.y * maxShiftPx
        }

    Box(modifier = modifier.fillMaxSize()) {
        when (bgMode) {
            0 -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (lightTheme) listOf(Color(0xFFF7FAFC), Color(0xFFE9EFF4), Color(0xFFF0F4F7))
                            else listOf(Color(0xFF0D1117), Color(0xFF101620), Color(0xFF090C10))
                        )
                    )
            )
            1 -> DotJellyBackground(input = dotJellyInput ?: remember { DotJellyInput() },
                parallaxTilt = parallaxTilt, modifier = parallaxModifier)
            2 -> FractalBackground(bgMode = 1, modifier = parallaxModifier)
            3 -> FractalBackground(bgMode = 2, modifier = parallaxModifier, treeController = treeController)
            4 -> {
                CustomMediaBackground(
                    uriString = customBgUri,
                    type = customBgType,
                    modifier = parallaxModifier
                )
                if (particlesOverlayOnCustomBg) {
                    FloatingParticlesBackground(
                        modifier = parallaxModifier,
                        transparentBase = true,
                        particleCount = 26
                    )
                }
            }
            5 -> AuroraBackground(parallaxTilt = parallaxTilt, modifier = Modifier.fillMaxSize())
            6 -> ConstellationsBackground(parallaxTilt = parallaxTilt, modifier = Modifier.fillMaxSize())
            7 -> MatrixGridBackground(parallaxTilt = parallaxTilt, modifier = Modifier.fillMaxSize())
            LAVA_LAMP_BG_MODE -> LavaLampBackground(modifier = parallaxModifier)
            MOLTEN_LAVA_BG_MODE -> MoltenLavaBackground(modifier = parallaxModifier)
            else -> FloatingParticlesBackground(modifier = parallaxModifier)
        }
        // Keep 88% of the original wallpaper contrast even in the light theme.
        // Readability belongs to the foreground surfaces, not a full-screen white film.
        ThemeWallpaperVeil(dark = !lightTheme, bgMode = bgMode)
    }
}

@Composable
internal fun ThemeWallpaperVeil(dark: Boolean, bgMode: Int) {
    val alpha = themeWallpaperVeilAlpha(dark, bgMode)
    if (alpha > 0f) Box(Modifier.fillMaxSize().background(Color(0xFFF7FAFC).copy(alpha = alpha)))
}