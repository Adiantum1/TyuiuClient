package com.example.tyuiuclient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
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

    val dynamicPalette = remember(animatedPrimary, animatedSecondary) {
        AppAccentPalette(primary = animatedPrimary, secondary = animatedSecondary)
    }

    val colorScheme = remember(animatedPrimary, animatedSecondary) {
        darkColorScheme(
            primary = animatedPrimary,
            secondary = animatedSecondary,
            tertiary = TechColors.AccentGreen,
            background = TechColors.Bg,
            surface = TechColors.SurfaceSolid,
            surfaceVariant = TechColors.Surface,
            onBackground = TechColors.TextPrimary,
            onSurface = TechColors.TextPrimary,
            onSurfaceVariant = TechColors.TextSecondary,
            primaryContainer = animatedPrimary.copy(alpha = 0.22f),
            onPrimaryContainer = animatedPrimary,
            secondaryContainer = animatedSecondary.copy(alpha = 0.22f),
            onSecondaryContainer = animatedSecondary,
            outline = TechColors.Border
        )
    }

    MaterialTheme(colorScheme = colorScheme) {
        CompositionLocalProvider(
            LocalContentColor provides TechColors.TextPrimary,
            LocalAppPalette provides dynamicPalette,
            content = content
        )
    }
}

fun techCardBorder() = BorderStroke(1.dp, TechColors.Border)

@Composable
fun FractalBackground(
    bgMode: Int,
    modifier: Modifier = Modifier
) {
    val baseBg = Brush.verticalGradient(
        colors = listOf(Color(0xFF0D1117), Color(0xFF101620), Color(0xFF090C10))
    )

    when (bgMode) {
        1 -> RandomFractalsCanvas(baseBg = baseBg, modifier = modifier)
        2 -> DigitalTreesEvolutionCanvas(baseBg = baseBg, modifier = modifier)
        else -> Box(modifier = modifier.fillMaxSize().background(baseBg))
    }
}

// ==================== РЕЖИМ 1: СЛУЧАЙНЫЕ ФРАКТАЛЫ + ПАПОРОТНИК ====================

private data class FractalSeed(
    val type: Int, // 0 = дерево, 1 = папоротник Барнсли, 2 = звёздная спираль
    val color: Color,
    val leftAngle: Float,
    val rightAngle: Float,
    val shrink: Float,
    val rays: Int,
    val fernPoints: List<Offset>
)

private fun generateFractalSeed(cycle: Int): FractalSeed {
    val rnd = Random(cycle * 7919 + System.currentTimeMillis().toInt())
    val type = cycle % 3
    val palette = listOf(
        TechColors.AccentCyan,
        TechColors.AccentGreen,
        TechColors.AccentPurple,
        Color(0xFF60A5FA),
        Color(0xFF34D399)
    )
    val color = palette[rnd.nextInt(palette.size)]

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
        leftAngle = 16f + rnd.nextFloat() * 22f,
        rightAngle = 16f + rnd.nextFloat() * 22f,
        shrink = 0.72f + rnd.nextFloat() * 0.08f,
        rays = 5 + rnd.nextInt(4),
        fernPoints = fernPoints
    )
}

@Composable
private fun RandomFractalsCanvas(baseBg: Brush, modifier: Modifier = Modifier) {
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    val isResumed = rememberIsLifecycleResumed()
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastTime = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = (now - lastTime) / 1_000_000_000f
                lastTime = now
                elapsedSec += dt.coerceAtMost(0.05f)
            }
        }
    }

    val cycleDuration = 11f
    val cycleIndex = (elapsedSec / cycleDuration).toInt()
    val seed = remember(cycleIndex) { generateFractalSeed(cycleIndex) }

    val t = (elapsedSec % cycleDuration) / cycleDuration
    val growth = (t / 0.62f).coerceIn(0f, 1f)
    val alpha = when {
        t < 0.08f -> t / 0.08f
        t > 0.84f -> ((1f - t) / 0.16f).coerceIn(0f, 1f)
        else -> 1f
    }

    Box(modifier = modifier.fillMaxSize().background(baseBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            when (seed.type) {
                0 -> {
                    drawBranch(
                        start = Offset(w * 0.5f, h * 0.94f),
                        length = h * 0.21f,
                        angleDeg = -90f,
                        depth = 7,
                        growth = growth,
                        leftAngle = seed.leftAngle,
                        rightAngle = seed.rightAngle,
                        shrink = seed.shrink,
                        color = seed.color,
                        alpha = alpha
                    )
                }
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
                else -> {
                    val center = Offset(w * 0.5f, h * 0.48f)
                    val rot = elapsedSec * 7f
                    for (i in 0 until seed.rays) {
                        drawBranch(
                            start = center,
                            length = w * 0.20f,
                            angleDeg = rot + i * (360f / seed.rays),
                            depth = 5,
                            growth = growth,
                            leftAngle = seed.leftAngle,
                            rightAngle = seed.rightAngle,
                            shrink = seed.shrink,
                            color = seed.color,
                            alpha = alpha
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawGlowLine(start: Offset, end: Offset, color: Color, alpha: Float, width: Float) {
    drawLine(
        color = color.copy(alpha = alpha * 0.16f),
        start = start,
        end = end,
        strokeWidth = width * 3.2f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color.copy(alpha = alpha * 0.65f),
        start = start,
        end = end,
        strokeWidth = width.coerceAtLeast(1.8f),
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawBranch(
    start: Offset,
    length: Float,
    angleDeg: Float,
    depth: Int,
    growth: Float,
    leftAngle: Float,
    rightAngle: Float,
    shrink: Float,
    color: Color,
    alpha: Float
) {
    if (depth <= 0 || growth <= 0.01f) return
    val rad = angleDeg * (PI / 180.0)
    val segProgress = (growth * 1.45f).coerceIn(0f, 1f)
    val actualLen = length * segProgress
    val end = Offset(
        x = start.x + (cos(rad) * actualLen).toFloat(),
        y = start.y + (sin(rad) * actualLen).toFloat()
    )

    // Кончики теперь не исчезают: минимальная яркость 0.55 и толщина 1.8px
    val depthAlpha = alpha * (0.55f + 0.45f * (depth / 7f))
    drawGlowLine(start, end, color, depthAlpha, (depth * 0.9f).coerceAtLeast(1.8f))

    val nextGrowth = ((growth - 0.10f) / 0.90f).coerceIn(0f, 1f)
    if (nextGrowth > 0f) {
        drawBranch(end, length * shrink, angleDeg - leftAngle, depth - 1, nextGrowth, leftAngle, rightAngle, shrink, color, alpha)
        drawBranch(end, length * shrink, angleDeg + rightAngle, depth - 1, nextGrowth, leftAngle, rightAngle, shrink, color, alpha)
    }
}

// ==================== РЕЖИМ 2: ЭВОЛЮЦИЯ ЦИФРОВЫХ ДЕРЕВЬЕВ (foo52ru) ====================

private class DigitalTree(
    val id: Int,
    val genome: IntArray, // 16 генов * 4 направления (0..31: <16 = расти с этим геном)
    val hue: Float,
    var energy: Int = 260,
    var age: Int = 0,
    val maxAge: Int = 72 + Random.nextInt(22),
    var cellCount: Int = 1
)

private class TreeCell(
    val tree: DigitalTree,
    var isShoot: Boolean,
    var activeGene: Int,
    var shootEnergy: Int = 0
)

private class FallingSeed(
    var x: Int,
    var y: Int,
    val genome: IntArray,
    val hue: Float
)

private class TreeWorld(val width: Int = 40, val height: Int = 64) {
    val grid = arrayOfNulls<TreeCell>(width * height)
    val trees = mutableListOf<DigitalTree>()
    val seeds = mutableListOf<FallingSeed>()
    private var nextId = 1

    private val dx = intArrayOf(-1, 0, 1, 0) // Влево, Вверх, Вправо, Вниз
    private val dy = intArrayOf(0, -1, 0, 1)

    init {
        seedInitialPopulation()
    }

    private fun makeStarterGenome(): IntArray {
        val g = IntArray(64) { 20 + Random.nextInt(12) } // >15 = пусто
        // Ген 0: вверх -> ген 1
        g[0 * 4 + 1] = 1
        // Ген 1: влево -> 2, вверх -> 3, вправо -> 2
        g[1 * 4 + 0] = 2
        g[1 * 4 + 1] = 3
        g[1 * 4 + 2] = 2
        // Ген 2: вверх -> 4
        g[2 * 4 + 1] = 4
        // Ген 3: влево -> 4, вверх -> 1, вправо -> 4
        g[3 * 4 + 0] = 4
        g[3 * 4 + 1] = 1
        g[3 * 4 + 2] = 4
        // Ген 4: просто отросток для семян
        g[4 * 4 + 1] = 16
        return g
    }

    private fun makeRandomGenome(): IntArray = IntArray(64) { Random.nextInt(32) }

    private fun mutateGenome(parent: IntArray, parentHue: Float): Pair<IntArray, Float> {
        val copy = parent.copyOf()
        var hue = parentHue
        // Шанс мутации 25%, как в ролике ТехноШамана
        if (Random.nextFloat() < 0.25f) {
            copy[Random.nextInt(64)] = Random.nextInt(32)
            hue = (hue + (Random.nextFloat() * 34f - 17f) + 360f) % 360f
        }
        return copy to hue
    }

    private fun seedInitialPopulation() {
        val spots = listOf(5, 13, 21, 29, 36)
        spots.forEachIndexed { idx, x ->
            val genome = if (idx % 2 == 0) makeStarterGenome() else makeRandomGenome()
            val hue = (idx * 65f + Random.nextFloat() * 30f) % 360f
            spawnTree(x, height - 1, genome, hue)
        }
    }

    private fun spawnTree(x: Int, y: Int, genome: IntArray, hue: Float) {
        val idx = y * width + x
        if (grid[idx] != null) return
        val tree = DigitalTree(id = nextId++, genome = genome, hue = hue)
        trees.add(tree)
        grid[idx] = TreeCell(tree = tree, isShoot = true, activeGene = 0)
    }

    fun step() {
        // 1. Солнце сверху вниз: пробивает максимум 3 слоя древесины
        for (x in 0 until width) {
            var shade = 0
            for (y in 0 until height) {
                val cell = grid[y * width + x] ?: continue
                if (shade < 3) {
                    val level = (height - y) / 3 + 4
                    val sun = level * (3 - shade)
                    if (cell.isShoot) {
                        cell.shootEnergy += sun
                    } else {
                        cell.tree.energy += sun
                    }
                }
                shade++
            }
        }

        // 2. Расход энергии и старение деревьев
        val deadTrees = HashSet<Int>()
        val oldTrees = HashSet<Int>()
        for (tree in trees) {
            tree.energy -= tree.cellCount * 10
            tree.age++
            if (tree.age >= tree.maxAge) {
                oldTrees.add(tree.id)
            } else if (tree.energy < 0) {
                deadTrees.add(tree.id)
            }
        }

        // Убираем погибшие и состарившиеся (состарившиеся сбрасывают белые отростки как семена)
        if (deadTrees.isNotEmpty() || oldTrees.isNotEmpty()) {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    val cell = grid[y * width + x] ?: continue
                    val tid = cell.tree.id
                    if (tid in oldTrees) {
                        if (cell.isShoot) {
                            val (mutGenome, mutHue) = mutateGenome(cell.tree.genome, cell.tree.hue)
                            seeds.add(FallingSeed(x, y, mutGenome, mutHue))
                        }
                        grid[y * width + x] = null
                    } else if (tid in deadTrees) {
                        grid[y * width + x] = null
                    }
                }
            }
            trees.removeAll { it.id in deadTrees || it.id in oldTrees }
        }

        // 3. Рост активных отростков
        val toGrow = mutableListOf<Pair<Int, Int>>()
        for (y in 0 until height) {
            for (x in 0 until width) {
                val cell = grid[y * width + x] ?: continue
                if (cell.isShoot && cell.shootEnergy >= 18) {
                    toGrow.add(x to y)
                }
            }
        }

        for ((x, y) in toGrow) {
            val cell = grid[y * width + x] ?: continue
            val tree = cell.tree
            val base = (cell.activeGene and 15) * 4
            for (dir in 0 until 4) {
                val nextGene = tree.genome[base + dir]
                if (nextGene in 0..15) {
                    val nx = (x + dx[dir] + width) % width // Мир замкнут по горизонтали
                    val ny = y + dy[dir]
                    if (ny in 0 until height && grid[ny * width + nx] == null) {
                        grid[ny * width + nx] = TreeCell(tree = tree, isShoot = true, activeGene = nextGene)
                        tree.cellCount++
                    }
                }
            }
            cell.isShoot = false
        }

        // 4. Падение семян
        val seedIter = seeds.iterator()
        while (seedIter.hasNext()) {
            val s = seedIter.next()
            val ny = s.y + 1
            if (ny >= height) {
                if (grid[s.y * width + s.x] == null) {
                    spawnTree(s.x, s.y, s.genome, s.hue)
                }
                seedIter.remove()
            } else if (grid[ny * width + s.x] != null) {
                // Врезалось в чужую крону — погибло
                seedIter.remove()
            } else {
                s.y = ny
            }
        }

        // Если мир опустел — засеваем заново
        if (trees.isEmpty() && seeds.isEmpty()) {
            seedInitialPopulation()
        }
    }
}

@Composable
private fun DigitalTreesEvolutionCanvas(baseBg: Brush, modifier: Modifier = Modifier) {
    val world = remember { TreeWorld() }
    var tick by remember { mutableIntStateOf(0) }

    val isResumed = rememberIsLifecycleResumed()
    LaunchedEffect(isResumed) {
        if (!isResumed) return@LaunchedEffect
        while (true) {
            world.step()
            tick++
            delay(110L) // ~9 шагов в секунду — плавно, залипательно и почти 0% нагрузки на CPU
        }
    }

    Box(modifier = modifier.fillMaxSize().background(baseBg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Привязываем перерисовку к tick
            @Suppress("UNUSED_VARIABLE")
            val frame = tick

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