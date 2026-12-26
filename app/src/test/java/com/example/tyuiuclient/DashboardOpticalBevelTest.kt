package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test

class DashboardOpticalBevelTest {
    @Test fun opticalScaleOnlyMovesEdgeAFewPixelsAndRemainsBounded() {
        for (length in listOf(160f, 280f, 620f)) {
            val zoom = dashboardLensZoom(length, 5f)
            assertEquals(5f,(zoom-1f)*length/2f,0.001f)
        }
        assertEquals(1.12f,dashboardLensZoom(20f,50f),0.0001f)
        assertEquals(1f,dashboardLensZoom(0f,5f),0f)
        assertEquals(1f,dashboardLensZoom(200f,Float.NaN),0f)
    }
}