package com.example.tyuiuclient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

object TechColors {
    val Bg = Color(0xFF0D1117)
    val Surface = Color(0xCC161B22)
    val SurfaceSolid = Color(0xFF161B22)
    val Border = Color(0xFF30363D)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentPurple = Color(0xFFA855F7)
    val AccentGreen = Color(0xFF10B981)
    val TextPrimary = Color(0xFFE6EDF3)
    val TextSecondary = Color(0xFF8B949E)
}

@Composable
fun TechTheme(
    palette: AppAccentPalette = AppAccentPalette(),
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val animatedPrimary by androidx.compose.animation.animateColorAsState(
        targetValue = palette.primary,
        animationSpec = androidx.compose.animation.core.tween(500),
        label = "theme_primary"
    )
    val animatedSecondary by androidx.compose.animation.animateColorAsState(
        targetValue = palette.secondary,
        animationSpec = androidx.compose.animation.core.tween(500),
        label = "theme_secondary"
    )

    val dynamicPalette = remember(animatedPrimary, animatedSecondary, palette.extraColors, palette.manual) {
        AppAccentPalette(primary = animatedPrimary, secondary = animatedSecondary, extraColors = palette.extraColors, manual = palette.manual)
    }

    val colorScheme = remember(animatedPrimary, animatedSecondary, palette.extraColors, palette.manual, darkTheme) {
        val primaryDark = if (palette.manual) darkManualPaletteInk(animatedPrimary) else animatedPrimary
        val secondaryDark = if (palette.manual) darkManualPaletteInk(animatedSecondary) else animatedSecondary
        if (darkTheme) darkColorScheme(
            primary = primaryDark,
            secondary = secondaryDark,
            tertiary = TechColors.AccentGreen,
            background = TechColors.Bg,
            surface = TechColors.SurfaceSolid,
            surfaceVariant = TechColors.Surface,
            onBackground = TechColors.TextPrimary,
            onSurface = TechColors.TextPrimary,
            onSurfaceVariant = TechColors.TextSecondary,
            primaryContainer = primaryDark.copy(alpha = 0.22f),
            onPrimaryContainer = primaryDark,
            secondaryContainer = secondaryDark.copy(alpha = 0.22f),
            onSecondaryContainer = secondaryDark,
            outline = TechColors.Border
        ) else {
            val primary = themeAccentForSurface(animatedPrimary, false)
            val secondary = themeAccentForSurface(animatedSecondary, false)
            val tertiary = themeAccentForSurface(TechColors.AccentGreen, false)
            lightColorScheme(
                primary = primary, onPrimary = Color.White,
                secondary = secondary, onSecondary = Color.White,
                tertiary = tertiary, onTertiary = Color.White,
                background = Color(0xFFF0F4F7), onBackground = LightGlassInk,
                surface = Color(0xFFF7F9FA), onSurface = LightGlassInk,
                surfaceVariant = Color(0xFFE2E9ED), onSurfaceVariant = Color(0xFF101A22),
                primaryContainer = lightAccentTint(animatedPrimary, 0.22f),
                onPrimaryContainer = primary,
                secondaryContainer = lightAccentTint(animatedSecondary, 0.22f),
                onSecondaryContainer = secondary,
                tertiaryContainer = Color(0xFFDCEFE7), onTertiaryContainer = tertiary,
                outline = Color(0xFF899CA9), outlineVariant = Color(0xFFC9D4DA),
                surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F6F8),
                surfaceContainer = Color(0xFFE9EFF2), surfaceContainerHigh = Color(0xFFE2E9ED),
                surfaceContainerHighest = Color(0xFFDBE4E9), surfaceTint = primary,
                error = Color(0xFF65121D), onError = Color.White, errorContainer = Color(0xFFFFDAD9),
                onErrorContainer = Color(0xFF640F18)
            )
        }
    }

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalContentColor provides colorScheme.onSurface,
            LocalAppPalette provides dynamicPalette,
            content = content
        )
    }
}

fun techCardBorder() = BorderStroke(1.dp, TechColors.Border)

@Composable
internal fun FractalBackground(
    bgMode: Int,
    modifier: Modifier = Modifier,
    treeController: TreeSimulationController? = null
) {
    val baseBg = Brush.verticalGradient(
        colors = listOf(Color(0xFF0D1117), Color(0xFF101620), Color(0xFF090C10))
    )

    when (bgMode) {
        1 -> RandomFractalsCanvas(baseBg = baseBg, modifier = modifier)
        2 -> DigitalTreesEvolutionCanvas(baseBg = baseBg, modifier = modifier, controller = requireNotNull(treeController))
        else -> Box(modifier = modifier.fillMaxSize().background(baseBg))
    }
}

// ==================== РЕЖИМ 1: СЛУЧАЙНЫЕ ФРАКТАЛЫ + ПАПОРОТНИК ====================

private data class FractalSeed(
    val type: Int, // 0 = Жюлиа, 1 = папоротник Барнсли, 2 = дракон Хейтуэя
    val color: Color,
    val fernPoints: List<Offset>,
    val spawn: FractalSpawn?
)

private fun generateFractalSeed(cycle: Int, extraPalette: List<Color> = emptyList()): FractalSeed {
    val rnd = Random(cycle * 7919 + System.currentTimeMillis().toInt())
    val type = cycle % 3
    val palette = listOf(
        TechColors.AccentCyan,
        TechColors.AccentGreen,
        TechColors.AccentPurple,
        Color(0xFF60A5FA),
        Color(0xFF34D399)
    )
    val existingColor = palette[rnd.nextInt(palette.size)]
    val color = if (extraPalette.size > 2) extraPalette[cycle % extraPalette.size] else existingColor

    val fernPoints = if (type == 1) {
        // Папоротник Барнсли со случайным изгибом листа
        val curl = 0.025f + rnd.nextFloat() * 0.045f
        val flip = if (rnd.nextBoolean()) 1f else -1f
        val pts = ArrayList<Offset>(2200)
        var x = 0f
        var y = 0f
        repeat(2200) {
            val r = rnd.nextFloat()
            val nx: Float
            val ny: Float
            when {
                r < 0.01f -> {
                    nx = 0f
                    ny = 0.16f * y
                }
                r < 0.86f -> {
                    nx = 0.85f * x + curl * y
                    ny = -curl * x + 0.85f * y + 1.6f
                }
                r < 0.93f -> {
                    nx = 0.20f * x - 0.26f * y
                    ny = 0.23f * x + 0.22f * y + 1.6f
                }
                else -> {
                    nx = -0.15f * x + 0.28f * y
                    ny = 0.26f * x + 0.24f * y + 0.44f
                }
            }
            x = nx
            y = ny
            pts.add(Offset(x * flip, y))
        }
        // Сортируем снизу вверх, чтобы папоротник рос от стебля к макушке
        pts.sortBy { it.y }
        pts
    } else {
        emptyList()
    }

    return FractalSeed(
        type = type,
        color = color,
        fernPoints = fernPoints,
        spawn = when (type) {
            0 -> randomFractalSpawn(MathematicalFractalKind.JULIA, rnd)
            2 -> randomFractalSpawn(MathematicalFractalKind.DRAGON, rnd)
            else -> null
        }
    )
}

@Composable
private fun RandomFractalsCanvas(baseBg: Brush, modifier: Modifier = Modifier) {
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var reducedMotion by remember { mutableStateOf(false) }
    val isResumed = rememberIsLifecycleResumed()
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastTime = 0L
        val motion = coroutineContext[MotionDurationScale]
        while (true) {
            reducedMotion = (motion?.scaleFactor ?: 1f) <= 0f
            if (reducedMotion) {
                lastTime = 0L
                delay(250L)
                continue
            }
            withFrameNanos { now ->
                if (lastTime != 0L) {
                    val dt = (now - lastTime) / 1_000_000_000f
                    elapsedSec += dt.coerceAtMost(0.05f)
                }
                lastTime = now
            }
        }
    }

    val cycleDuration = 11f
    val cycleIndex by remember { derivedStateOf { (elapsedSec / cycleDuration).toInt() } }
    val activePalette = LocalAppPalette.current
    val fractalColors = remember(activePalette) { activePalette.colors.takeIf { it.size > 2 }.orEmpty() }
    val seed = remember(cycleIndex, fractalColors) { generateFractalSeed(cycleIndex, fractalColors) }
    val reusablePath = remember { Path() }

    Box(modifier = modifier.fillMaxSize().background(baseBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val slotTime = elapsedSec % cycleDuration
            val t = slotTime / cycleDuration
            val growth = if (reducedMotion) 1f else (t / 0.62f).coerceIn(0f, 1f)
            val alpha = if (reducedMotion) 1f else when {
                t < 0.08f -> t / 0.08f
                t > 0.84f -> ((1f - t) / 0.16f).coerceIn(0f, 1f)
                else -> 1f
            }
            when (seed.type) {
                1 -> {
                    // Папоротник Барнсли
                    val count = (seed.fernPoints.size * growth).toInt().coerceAtMost(seed.fernPoints.size)
                    val scaleX = w * 0.15f
                    val scaleY = h * 0.075f
                    val baseX = w * 0.5f
                    val baseY = h * 0.94f
                    for (i in 0 until count) {
                        val p = seed.fernPoints[i]
                        val px = baseX + p.x * scaleX
                        val py = baseY - p.y * scaleY
                        drawCircle(
                            color = seed.color.copy(alpha = alpha * 0.55f),
                            radius = 2.6f,
                            center = Offset(px, py)
                        )
                    }
                }
                else -> seed.spawn?.let {
                    drawMathematicalFractal(it, seed.color, slotTime, reducedMotion, reusablePath)
                }
            }
        }
    }
}

// ==================== РЕЖИМ 2: ЭВОЛЮЦИЯ ЦИФРОВЫХ ДЕРЕВЬЕВ (foo52ru) ====================

@Composable
private fun DigitalTreesEvolutionCanvas(baseBg: Brush, modifier: Modifier = Modifier, controller: TreeSimulationController) {
    val isResumed = rememberIsLifecycleResumed()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(controller, owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) controller.saveNow()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            controller.saveNow()
        }
    }
    LaunchedEffect(isResumed, controller) {
        if (!isResumed) return@LaunchedEffect
        controller.ensureLoaded()
        while (true) {
            controller.step()?.let { write -> launch(Dispatchers.IO) { controller.writeCheckpoint(write) } }
            delay(110L) // unchanged simulation speed; no ticks while inactive
        }
    }

    Box(modifier = modifier.fillMaxSize().background(baseBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Привязываем перерисовку к tick
            @Suppress("UNUSED_VARIABLE")
            val frame = controller.tick
            val world = controller.world ?: return@Canvas

            val cellW = size.width / world.width
            val cellH = size.height / world.height
            val pad = 1.2f
            val radius = CornerRadius(3f, 3f)

            for (y in 0 until world.height) {
                for (x in 0 until world.width) {
                    val cell = world.grid[y * world.width + x] ?: continue
                    val color = if (cell.isShoot) {
                        Color.White.copy(alpha = 0.72f)
                    } else {
                        Color.hsv(cell.tree.hue, 0.70f, 0.88f, alpha = 0.50f)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x * cellW + pad, y * cellH + pad),
                        size = Size((cellW - pad * 2).coerceAtLeast(1f), (cellH - pad * 2).coerceAtLeast(1f)),
                        cornerRadius = radius
                    )
                }
            }

            // Падающие семена
            for (s in world.seeds) {
                drawCircle(
                    color = Color(0xFFFDE047).copy(alpha = 0.8f),
                    radius = (cellW * 0.28f).coerceAtLeast(2.5f),
                    center = Offset((s.x + 0.5f) * cellW, (s.y + 0.5f) * cellH)
                )
            }
        }
    }
}