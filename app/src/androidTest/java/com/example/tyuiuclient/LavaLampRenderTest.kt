package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class LavaLampRenderTest {
    @Test fun androidShaderCompilesAndAcceptsAllMetaballUniforms() {
        val renderer = LavaGpuRenderer()
        val blobs = FloatArray(LavaLampGeometry.BALLS * 3)
        LavaLampGeometry.sample(0f, 1f, 2.2f, blobs)
        renderer.configure(1080f, 2376f, blobs, Color(0xFFFB7185), Color(0xFFF59E0B))
        LavaLampGeometry.sample(7.5f, 1f, 2.2f, blobs)
        renderer.configure(1080f, 2376f, blobs, Color(0xFFFB7185), Color(0xFFF59E0B))
    }
}