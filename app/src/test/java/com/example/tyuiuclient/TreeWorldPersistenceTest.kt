package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

class TreeWorldPersistenceTest {
    @Test fun exactRoundTripAndFutureEvolutionMatchWithoutRestart() {
        val original = TreeWorld(seed = 123456L)
        repeat(187) { original.step() }
        val encoded = TreeWorldCodec.encode(original.snapshot())
        val restored = TreeWorld(TreeWorldCodec.decode(encoded))
        assertArrayEquals(encoded, TreeWorldCodec.encode(restored.snapshot()))
        repeat(480) {
            original.step(); restored.step()
            if (it % 48 == 0) assertArrayEquals(TreeWorldCodec.encode(original.snapshot()), TreeWorldCodec.encode(restored.snapshot()))
        }
        assertArrayEquals(TreeWorldCodec.encode(original.snapshot()), TreeWorldCodec.encode(restored.snapshot()))
        assertEquals(667L, restored.ticks)
    }

    @Test fun liveLineageAndFallingSeedGenomesArePreserved() {
        val initial = TreeWorld(seed = 138L).snapshot()
        val tree = initial.trees.first().copy(generation = 12)
        val seed = TreeSeedState(4, 10, tree.genome.copyOf(), tree.hue, 13)
        val snapshot = initial.copy(ticks = 321L, trees = listOf(tree) + initial.trees.drop(1), seeds = listOf(seed))
        val restored = TreeWorld(TreeWorldCodec.decode(TreeWorldCodec.encode(snapshot))).snapshot()
        assertEquals(12, restored.trees.first().generation)
        assertEquals(13, restored.seeds.single().generation)
        assertArrayEquals(tree.genome, restored.seeds.single().genome)
        assertEquals(321L, restored.ticks)
    }

    @Test fun invalidIncompatibleAndTruncatedSnapshotsAreRejected() {
        val state = TreeWorld(seed = 15L).snapshot()
        val valid = TreeWorldCodec.encode(state)
        assertThrows(Exception::class.java) { TreeWorldCodec.decode(valid.copyOf(valid.size / 2)) }
        assertThrows(Exception::class.java) { TreeWorldCodec.decode("{\"format\":\"tyuiu-tree-world\",\"version\":1}".toByteArray()) }
        assertThrows(Exception::class.java) { TreeWorldCodec.encode(state.copy(version = 3)) }
        assertThrows(Exception::class.java) { TreeWorldCodec.encode(state.copy(cells = state.cells.dropLast(1))) }
        assertThrows(Exception::class.java) {
            TreeWorldCodec.encode(state.copy(trees = listOf(state.trees.first().copy(genome = IntArray(64) { 32 })) + state.trees.drop(1)))
        }
    }

    @Test fun explicitlyFreshWorldStartsAtOriginalPopulationAndCounters() {
        val old = TreeWorld(seed = 42L)
        repeat(185) { old.step() }
        val fresh = TreeWorld(seed = 43L).snapshot()
        assertEquals(0L, fresh.ticks)
        assertEquals(0, fresh.naturalReseeds)
        assertEquals(5, fresh.trees.size)
        assertEquals(5, fresh.cells.size)
        assertTrue(fresh.trees.all { it.generation == 0 && it.age == 0 && it.energy == 260 })
        assertTrue(fresh.seeds.isEmpty())
        assertNotEquals(old.snapshot().rngState, fresh.rngState)
    }
}