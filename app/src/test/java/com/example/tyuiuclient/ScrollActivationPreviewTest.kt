package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

/** Endpoint activation is a gradual change of the per-card mask, no viewport
 * shader, sampling, or displacement. */
class ScrollActivationPreviewTest {
    @Test fun renderEndpointSequenceAndMeasureInitialFrameDifference() {
        val samples=listOf(0f,1f,2f,8f,16f,28f,16f,8f,2f,1f,0f)
        val frames=samples.map { distance ->
            OfflineCardErosionPreview.frame(-8,173,scrollEdgeActivation(distance,28f))
        }
        val untouched=OfflineCardErosionPreview.layer(12,-8,173,false,0f)
        val untouchedOtherSeed=OfflineCardErosionPreview.layer(12,-8,752,false,0f)
        assertEquals(0,OfflineCardErosionPreview.difference(untouched,untouchedOtherSeed))
        val initial=OfflineCardErosionPreview.difference(frames[0],frames[1])
        val full=OfflineCardErosionPreview.difference(frames[0],frames[5])
        assertTrue(full>100)
        assertTrue(initial<full)
        for(i in 0..5) assertEquals(0,OfflineCardErosionPreview.difference(frames[i],frames[frames.lastIndex-i]))
    }
}