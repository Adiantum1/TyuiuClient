package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion=33)
class MoltenLavaRenderTest {
    @Test fun shaderAcceptsTwoAndSixColors() {
        val renderer=MoltenLavaGpu()
        renderer.configure(1080f,2376f,0f,listOf(Color.Red,Color.Blue))
        renderer.configure(1080f,2376f,8f,listOf(Color.Red,Color.Blue,Color.Green,Color.Cyan,Color.Magenta,Color.Yellow))
    }
}