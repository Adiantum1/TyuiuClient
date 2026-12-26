package com.example.tyuiuclient

import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollEdgeFadeTest {
    @Test fun fadeDepthIsConstantForNormalLargeViewports() {
        assertEquals(26f, scrollFadeLength(800f, 26f), 0f)
        assertEquals(26f, scrollFadeLength(52f, 26f), 0f)
    }

    @Test fun fadeDepthDoesNotOverlapOppositeEdgeInShortViewports() {
        assertEquals(10f, scrollFadeLength(20f, 26f), 0f)
        assertEquals(0f, scrollFadeLength(0f, 26f), 0f)
        assertEquals(0f, scrollFadeLength(100f, -1f), 0f)
    }

    @Test fun waveIsVisibleButBounded() {
        val samples=(0..100).map { scrollWaveDepth(it*3.6f,360f,40f,false) }
        org.junit.Assert.assertTrue(samples.max()-samples.min()>10f)
        org.junit.Assert.assertTrue(samples.all { it in 20f..40f })
        org.junit.Assert.assertNotEquals(scrollWaveDepth(30f,360f,40f,false),scrollWaveDepth(30f,360f,40f,true))
    }

    @Test fun eachCellErodesGraduallyAndRebuildsInReverse() {
        for(rank in listOf(0f,.1f,.35f,.7f,1f)) {
            val eroding=(0..1000).map { scrollErosionOpacity(it/1000f,rank) }
            assertEquals(1f,eroding.first(),0f); assertEquals(0f,eroding.last(),.00001f)
            org.junit.Assert.assertTrue(eroding.zipWithNext().all { it.second<=it.first+.000001f })
            org.junit.Assert.assertTrue(eroding.zipWithNext().all { kotlin.math.abs(it.second-it.first)<.005f })
            val rebuilding=(1000 downTo 0).map { scrollErosionOpacity(it/1000f,rank) }
            assertEquals(eroding.reversed(),rebuilding)
        }
    }

    @Test fun endpointActivationIsNotABooleanSwitch() {
        val ramp=28f
        val samples=(0..280).map { scrollEdgeActivation(it/10f,ramp) }
        assertEquals(0f,samples.first(),0f);assertEquals(1f,samples.last(),0f)
        org.junit.Assert.assertTrue(scrollEdgeActivation(1f,ramp)<.005f)
        org.junit.Assert.assertTrue(scrollEdgeActivation(2f,ramp)<.02f)
        org.junit.Assert.assertTrue(samples.zipWithNext().all { it.second>=it.first && it.second-it.first<.006f })
        assertEquals(samples.reversed(),(280 downTo 0).map { scrollEdgeActivation(it/10f,ramp) })
        assertEquals(1f,scrollEdgeActivation(Float.POSITIVE_INFINITY,ramp),0f)
        assertEquals(1f,scrollEdgeCompositedAlpha(0f,0f),0f)
        assertEquals(0f,scrollEdgeCompositedAlpha(0f,1f),0f)
        assertEquals(.5f,scrollEdgeCompositedAlpha(0f,.5f),0f)
        assertEquals(.8f,scrollEdgeCompositedAlpha(.2f,.25f),.0001f)
        assertEquals(1f,scrollEdgeCompositedAlpha(1f,.8f),0f)
    }

    @Test fun eachCardEncounterIsStableUntilDepartureAndIndependentPerEdge() {
        var next = 41
        val encounter = CardErosionEncounter { next++ }
        assertEquals(41, encounter.seed(false, true))
        repeat(5) { assertEquals(41, encounter.seed(false, true)) }
        assertEquals(42, encounter.seed(true, true))
        assertEquals(null, encounter.seed(false, false))
        assertEquals(43, encounter.seed(false, true))
        assertEquals(42, encounter.seed(true, true))
        assertEquals(null, encounter.seed(true, false))
        assertEquals(44, encounter.seed(true, true))
    }

    private data class Cell(val x:Float,val y:Float,val w:Float,val h:Float,val rank:Float)
    private fun cells(seed:Int,bottom:Boolean,first:Float=0f,last:Float=23f):List<Cell> = buildList {
        forEachCardErosionCell(31f,23f,first,last,2.5f,seed,bottom) { x,y,w,h,rank ->
            add(Cell(x,y,w,h,rank))
        }
    }

    @Test fun cellsPartitionCardGeometryAndKeepLocalRanksDuringMovement() {
        for (bottom in listOf(false,true)) {
            val all=cells(824,bottom)
            org.junit.Assert.assertTrue(all.isNotEmpty())
            assertEquals(31f*23f,all.sumOf { (it.w*it.h).toDouble() }.toFloat(),.001f)
            org.junit.Assert.assertTrue(all.all { it.x>=0f && it.y>=0f && it.w>0 && it.h>0 &&
                it.x+it.w<=31f && it.y+it.h<=23f && it.rank in 0f..1f })
            for(i in all.indices) for(j in i+1 until all.size) {
                val a=all[i];val b=all[j]
                val w=minOf(a.x+a.w,b.x+b.w)-maxOf(a.x,b.x)
                val h=minOf(a.y+a.h,b.y+b.h)-maxOf(a.y,b.y)
                org.junit.Assert.assertTrue(w<=0f || h<=0f)
            }
            assertEquals(all.filter { it.y+it.h>4f && it.y<19f }, cells(824,bottom,4f,19f))
            org.junit.Assert.assertNotEquals(all,cells(825,bottom))
        }
    }

    @Test fun leadingCellOpacityIsMonotonicAndExactlyReversibleAtBothPhysicalEdges() {
        for(bottom in listOf(false,true)) for(cell in cells(43,bottom)) {
            val leading=if(bottom) cell.y+cell.h else cell.y
            val x=cell.x+cell.w/2f
            fun position(distance:Float)=CardErosionPosition(
                12f, if(bottom) 100f-leading-distance else distance-leading,1f,1f,100f,100f)
            fun opacity(distance:Float)=cardErosionOpacity(x,leading,position(distance),40f,1f,bottom,cell.rank)
            val distances=(400 downTo 0).map { it/10f }
            val forward=distances.map(::opacity)
            assertEquals(1f,forward.first(),0f)
            assertEquals(0f,forward.last(),.00001f)
            org.junit.Assert.assertTrue(forward.zipWithNext().all { it.second<=it.first+.00001f })
            assertEquals(forward.reversed(),distances.reversed().map(::opacity))
            assertEquals(1f,cardErosionOpacity(x,leading,position(0f),40f,0f,bottom,cell.rank),0f)
        }
    }
}