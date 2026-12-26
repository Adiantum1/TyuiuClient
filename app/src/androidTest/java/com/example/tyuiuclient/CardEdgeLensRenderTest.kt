package com.example.tyuiuclient

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion=33)
class CardEdgeLensRenderTest {
    @Test fun localLensBuildsForApproachingAndClippedCardPositions() {
        val lens=CardEdgeLens()
        assertNotNull(lens.effect(160f,160f,CardErosionPosition(12f,15f,1f,1f,350f,600f),40f,1f,.5f,0f))
        assertNotNull(lens.effect(160f,160f,CardErosionPosition(12f,-12f,1f,1f,350f,600f),40f,1f,1f,0f))
        assertNotNull(lens.effect(160f,160f,CardErosionPosition(178f,470f,1f,1f,350f,600f),40f,1f,0f,1f))
        assertNull(lens.effect(0f,160f,CardErosionPosition(0f,0f,1f,1f,350f,600f),40f,1f,1f,0f))
    }
}