package com.example.tyuiuclient

import kotlin.random.Random

/** Explicit-state PRNG; restoring a snapshot restores the next stochastic decision. */
internal class TreeRandom(seed: Long) : Random() {
    var state: Long = if (seed == 0L) 0x6A09E667F3BCC909L else seed
        private set
    override fun nextBits(bitCount: Int): Int {
        if (bitCount == 0) return 0
        var x = state
        x = x xor (x ushr 12)
        x = x xor (x shl 25)
        x = x xor (x ushr 27)
        state = x
        return ((x * 2685821657736338717L) ushr (64 - bitCount)).toInt()
    }
}

internal class DigitalTree(
    val id: Int,
    val genome: IntArray, // 16 генов * 4 направления (0..31: <16 = расти с этим геном)
    val hue: Float,
    val generation: Int = 0,
    var energy: Int = 260,
    var age: Int = 0,
    val maxAge: Int,
    var cellCount: Int = 1
)

internal class TreeCell(
    val tree: DigitalTree,
    var isShoot: Boolean,
    var activeGene: Int,
    var shootEnergy: Int = 0
)

internal class FallingSeed(
    var x: Int,
    var y: Int,
    val genome: IntArray,
    val hue: Float,
    val generation: Int
)

internal class TreeWorld(snapshot: TreeWorldSnapshot? = null, seed: Long = System.nanoTime()) {
    val width = 40
    val height = 64
    private val random = TreeRandom(snapshot?.rngState?.toLong() ?: seed)
    var ticks = snapshot?.ticks ?: 0L
        private set
    var naturalReseeds = snapshot?.naturalReseeds ?: 0
        private set
    val grid = arrayOfNulls<TreeCell>(width * height)
    val trees = mutableListOf<DigitalTree>()
    val seeds = mutableListOf<FallingSeed>()
    private var nextId = snapshot?.nextId ?: 1

    private val dx = intArrayOf(-1, 0, 1, 0) // Влево, Вверх, Вправо, Вниз
    private val dy = intArrayOf(0, -1, 0, 1)

    init {
        if (snapshot == null) seedInitialPopulation() else restore(snapshot)
    }

    private fun restore(snapshot: TreeWorldSnapshot) {
        val byId = snapshot.trees.associate { state ->
            val tree = DigitalTree(state.id, state.genome.copyOf(), state.hue, state.generation,
                state.energy, state.age, state.maxAge, state.cellCount)
            trees.add(tree)
            state.id to tree
        }
        snapshot.cells.forEach { state ->
            grid[state.index] = TreeCell(byId.getValue(state.treeId), state.isShoot, state.activeGene, state.shootEnergy)
        }
        snapshot.seeds.forEach { state ->
            seeds.add(FallingSeed(state.x, state.y, state.genome.copyOf(), state.hue, state.generation))
        }
    }

    fun snapshot(): TreeWorldSnapshot = TreeWorldSnapshot(
        ticks = ticks, naturalReseeds = naturalReseeds, nextId = nextId, rngState = random.state.toString(),
        trees = trees.map { TreeGenomeState(it.id, it.genome.copyOf(), it.hue, it.generation, it.energy, it.age, it.maxAge, it.cellCount) },
        cells = grid.mapIndexedNotNull { index, c -> c?.let { TreeCellState(index, it.tree.id, it.isShoot, it.activeGene, it.shootEnergy) } },
        seeds = seeds.map { TreeSeedState(it.x, it.y, it.genome.copyOf(), it.hue, it.generation) }
    )

    private fun makeStarterGenome(): IntArray {
        val g = IntArray(64) { 20 + random.nextInt(12) } // >15 = пусто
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

    private fun makeRandomGenome(): IntArray = IntArray(64) { random.nextInt(32) }

    private fun mutateGenome(parent: IntArray, parentHue: Float): Pair<IntArray, Float> {
        val copy = parent.copyOf()
        var hue = parentHue
        // Шанс мутации 25%, как в ролике ТехноШамана
        if (random.nextFloat() < 0.25f) {
            copy[random.nextInt(64)] = random.nextInt(32)
            hue = (hue + (random.nextFloat() * 34f - 17f) + 360f) % 360f
        }
        return copy to hue
    }

    private fun seedInitialPopulation() {
        val spots = listOf(5, 13, 21, 29, 36)
        spots.forEachIndexed { idx, x ->
            val genome = if (idx % 2 == 0) makeStarterGenome() else makeRandomGenome()
            val hue = (idx * 65f + random.nextFloat() * 30f) % 360f
            spawnTree(x, height - 1, genome, hue)
        }
    }

    private fun spawnTree(x: Int, y: Int, genome: IntArray, hue: Float, generation: Int = 0) {
        val idx = y * width + x
        if (grid[idx] != null) return
        val tree = DigitalTree(id = nextId++, genome = genome, hue = hue, generation = generation, maxAge = 72 + random.nextInt(22))
        trees.add(tree)
        grid[idx] = TreeCell(tree = tree, isShoot = true, activeGene = 0)
    }

    fun step() {
        ticks++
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
                            seeds.add(FallingSeed(x, y, mutGenome, mutHue, cell.tree.generation + 1))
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
                    spawnTree(s.x, s.y, s.genome, s.hue, s.generation)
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
            naturalReseeds++
            seedInitialPopulation()
        }
    }
}

