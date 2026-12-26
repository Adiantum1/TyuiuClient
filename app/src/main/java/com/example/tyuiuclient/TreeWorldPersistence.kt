package com.example.tyuiuclient

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.GsonBuilder
import com.google.gson.Strictness
import java.io.ByteArrayOutputStream
import java.io.File

internal data class TreeGenomeState(val id: Int, val genome: IntArray, val hue: Float, val generation: Int,
                                    val energy: Int, val age: Int, val maxAge: Int, val cellCount: Int)
internal data class TreeCellState(val index: Int, val treeId: Int, val isShoot: Boolean, val activeGene: Int, val shootEnergy: Int)
internal data class TreeSeedState(val x: Int, val y: Int, val genome: IntArray, val hue: Float, val generation: Int)
internal data class TreeWorldSnapshot(
    val format: String = "tyuiu-tree-world",
    val version: Int = 1,
    val width: Int = 40,
    val height: Int = 64,
    val ticks: Long,
    val naturalReseeds: Int,
    val nextId: Int,
    val rngState: String,
    val trees: List<TreeGenomeState>,
    val cells: List<TreeCellState>,
    val seeds: List<TreeSeedState>
)

internal object TreeWorldCodec {
    const val MAX_BYTES = 4 * 1024 * 1024
    private val gson = GsonBuilder().setStrictness(Strictness.STRICT).setPrettyPrinting().create()
    private val topFields = setOf("format", "version", "width", "height", "ticks", "naturalReseeds", "nextId", "rngState", "trees", "cells", "seeds")
    private val treeFields = setOf("id", "genome", "hue", "generation", "energy", "age", "maxAge", "cellCount")
    private val cellFields = setOf("index", "treeId", "isShoot", "activeGene", "shootEnergy")
    private val seedFields = setOf("x", "y", "genome", "hue", "generation")

    fun encode(snapshot: TreeWorldSnapshot): ByteArray {
        validate(snapshot)
        return gson.toJson(snapshot).toByteArray(Charsets.UTF_8).also { require(it.size <= MAX_BYTES) }
    }

    fun decode(bytes: ByteArray): TreeWorldSnapshot {
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES)
        val json = gson.fromJson(bytes.toString(Charsets.UTF_8), com.google.gson.JsonElement::class.java).asJsonObject
        require(json.keySet().containsAll(topFields))
        require(json.get("version").asInt == 1 && json.get("format").asString == "tyuiu-tree-world")
        for ((key, fields) in listOf("trees" to treeFields, "cells" to cellFields, "seeds" to seedFields)) {
            require(json.getAsJsonArray(key).all { it.isJsonObject && it.asJsonObject.keySet().containsAll(fields) })
        }
        val snapshot = gson.fromJson(json, TreeWorldSnapshot::class.java)
        validate(snapshot)
        return snapshot
    }

    fun validate(s: TreeWorldSnapshot) {
        require(s.format == "tyuiu-tree-world" && s.version == 1 && s.width == 40 && s.height == 64)
        require(s.ticks >= 0L && s.naturalReseeds >= 0 && s.nextId > 0 && s.rngState.toLongOrNull()?.let { it != 0L } == true)
        val gridSize = s.width * s.height
        require(s.cells.size <= gridSize && s.trees.size <= gridSize && s.seeds.size <= gridSize * s.height)
        fun genome(g: IntArray, hue: Float, generation: Int) {
            require(g.size == 64 && g.all { it in 0..31 } && hue.isFinite() && hue >= 0f && hue < 360f && generation >= 0)
        }
        val byId = s.trees.associateBy { it.id }
        require(byId.size == s.trees.size)
        s.trees.forEach {
            genome(it.genome, it.hue, it.generation)
            require(it.id in 1 until s.nextId && it.maxAge in 72..93 && it.age in 0 until it.maxAge && it.cellCount in 1..gridSize && it.energy >= 0)
        }
        val occupied = HashSet<Int>()
        val counts = HashMap<Int, Int>()
        s.cells.forEach {
            require(it.index in 0 until gridSize && occupied.add(it.index) && byId.containsKey(it.treeId) && it.activeGene in 0..15 && it.shootEnergy >= 0)
            counts[it.treeId] = (counts[it.treeId] ?: 0) + 1
        }
        require(s.trees.all { counts[it.id] == it.cellCount })
        s.seeds.forEach { genome(it.genome, it.hue, it.generation); require(it.x in 0 until s.width && it.y in 0 until s.height) }
        require(s.trees.isNotEmpty() || s.seeds.isNotEmpty())
    }
}

/** Serial ordering is global for this app process, so old queued saves cannot overwrite a reset. */
internal object TreeCheckpointStore {
    data class Write(val revision: Long, val snapshot: TreeWorldSnapshot)
    private var revision = 0L
    private var committed = 0L
    @Synchronized fun capture(snapshot: TreeWorldSnapshot) = Write(++revision, snapshot)
    private fun file(context: Context) = AtomicFile(File(context.filesDir, "tree_world_v1.json"))

    @Synchronized fun load(context: Context): TreeWorldSnapshot? = runCatching {
        val atomic = file(context)
        if (!atomic.baseFile.exists() && !File(atomic.baseFile.path + ".bak").exists()) return null
        val bytes = atomic.openRead().use { input ->
            val out = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                require(out.size() + n <= TreeWorldCodec.MAX_BYTES)
                out.write(chunk, 0, n)
            }
            out.toByteArray()
        }
        TreeWorldCodec.decode(bytes)
    }.getOrNull()

    fun save(context: Context, write: Write): Boolean {
        val bytes = runCatching { TreeWorldCodec.encode(write.snapshot) }.getOrElse { return false }
        return synchronized(this) {
            if (write.revision <= committed) return@synchronized true
            val atomic = file(context)
            runCatching {
                val stream = atomic.startWrite()
                try {
                    stream.write(bytes)
                    atomic.finishWrite(stream)
                } catch (e: Exception) {
                    atomic.failWrite(stream)
                    throw e
                }
                committed = write.revision
                true
            }.getOrDefault(false)
        }
    }
}

/** World mutation is on the UI thread. IO receives only immutable copies. */
internal class TreeSimulationController(context: Context) {
    private val context = context.applicationContext
    var world by mutableStateOf<TreeWorld?>(null)
        private set
    var tick by mutableLongStateOf(0L)
        private set

    private var lastSyncedWorld: TreeWorld? = null
    private var lastSyncedTick = -1L

    fun ensureLoaded() {
        if (world != null) return
        val prior = TreeCheckpointStore.load(context)
        world = TreeWorld(prior)
        tick = world!!.ticks
        if (prior == null) saveNow() else {
            lastSyncedWorld = world
            lastSyncedTick = tick
        }
    }

    fun step(): TreeCheckpointStore.Write? {
        val current = world ?: return null
        current.step()
        tick = current.ticks
        // About every ten seconds of active simulation; no work offscreen.
        return if (tick % 90L == 0L) TreeCheckpointStore.capture(current.snapshot()) else null
    }

    fun writeCheckpoint(write: TreeCheckpointStore.Write) = TreeCheckpointStore.save(context, write)
    fun saveNow(): Boolean {
        val current = world ?: return true
        if (lastSyncedWorld === current && lastSyncedTick == current.ticks) return true
        val ok = writeCheckpoint(TreeCheckpointStore.capture(current.snapshot()))
        if (ok) { lastSyncedWorld = current; lastSyncedTick = current.ticks }
        return ok
    }

    fun export(): ByteArray {
        ensureLoaded()
        return TreeWorldCodec.encode(requireNotNull(world).snapshot())
    }

    fun reset(): Boolean {
        val fresh = TreeWorld()
        if (!writeCheckpoint(TreeCheckpointStore.capture(fresh.snapshot()))) return false
        world = fresh
        tick = fresh.ticks
        lastSyncedWorld = fresh
        lastSyncedTick = fresh.ticks
        return true
    }
}