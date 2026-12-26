package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class MoltenLavaTest {
    @Test fun presetKeepsStableIdAndBackupRoundTrips() {
        assertEquals(9, MOLTEN_LAVA_BG_MODE)
        assertEquals(8, LAVA_LAMP_BG_MODE)
        val backup = SettingsBackup(tiles = emptyList(),
            appearance = BackupAppearance(MOLTEN_LAVA_BG_MODE, false,true,true,true,0xFFAABBCC.toInt(),0xFF223344.toInt()))
        assertEquals(MOLTEN_LAVA_BG_MODE, SettingsBackupCodec.decode(SettingsBackupCodec.encode(backup)).appearance!!.bgMode)
    }

    @Test fun smoothContinuousTerrainAndBoundedFallback() {
        val (w,h) = MoltenLavaField.resolution(1080f,2376f)
        assertTrue(w*h<=12000 && w>0 && h>0)
        var rangeMin=1f;var rangeMax=0f
        for(i in 0..36) for(j in 0..64) {
            val x=i/36f;val y=j/36f
            val v=MoltenLavaField.terrain(x,y,7f)
            assertTrue(v.isFinite() && v in 0f..1f)
            assertTrue(abs(v-MoltenLavaField.terrain(x,y,7.02f))<.025f)
            rangeMin=minOf(rangeMin,v);rangeMax=maxOf(rangeMax,v)
        }
        assertTrue(rangeMax-rangeMin>.35f)
    }

    @Test fun colorFieldHasCooledCrustAndMoltenChannels() {
        val colors=moltenColors(DynamicPaletteEngine.defaultForBgMode(MOLTEN_LAVA_BG_MODE))
        val image=BufferedImage(200,350,BufferedImage.TYPE_INT_RGB)
        var dark=0;var hot=0;var changed=0
        for(y in 0 until 350) for(x in 0 until 200) {
            val u=(x+.5f)/200f;val v=(y+.5f)/200f
            val c=MoltenLavaField.pixel(u,v,0f,colors)
            image.setRGB(x,y,c)
            val r=(c ushr 16) and 255;val g=(c ushr 8) and 255;val b=c and 255
            if(r<65&&b>r) dark++
            if(r>170&&g>45&&r>b+60) hot++
            if(x%7==0&&y%7==0&&MoltenLavaField.pixel(u,v,10f,colors)!=c) changed++
        }
        val preview=File("build/molten-lava-preview.png")
        preview.parentFile?.mkdirs()
        ImageIO.write(image,"png",preview)
        assertTrue("Dark crust pixels: $dark",dark>7000)
        assertTrue("Glowing seams: $hot",hot>7000)
        assertTrue(changed>600)
    }

    @Test fun manualSwatchesKeepAllSixColors() {
        val colors=moltenColors(AppAccentPalette(Color.Red,Color.Blue,listOf(Color.Green,Color.Cyan,Color.Yellow,Color.Magenta),manual=true))
        assertEquals(6,colors.size)
        assertEquals(6,colors.distinct().size)
    }
}