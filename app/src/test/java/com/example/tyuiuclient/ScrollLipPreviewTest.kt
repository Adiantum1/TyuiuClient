package com.example.tyuiuclient

import org.junit.Assert.*
import org.junit.Test
import java.awt.AlphaComposite
import java.awt.Color as AwtColor
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.Rectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/** Offline AWT illustration of the actual local cells and DstOut operation.
 * Android modifier placement and compositing are checked by the device fixture. */
internal object OfflineCardErosionPreview {
    const val WIDTH=240
    const val HEIGHT=204
    const val CARD_WIDTH=104
    const val CARD_HEIGHT=96
    const val DEPTH=40f
    private const val VIEWPORT_TOP=22
    private const val VIEWPORT_HEIGHT=160
    private val source=BufferedImage(CARD_WIDTH,CARD_HEIGHT,BufferedImage.TYPE_INT_ARGB).apply {
        val g=createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON)
        g.color=AwtColor(42,57,79,235);g.fillRoundRect(0,0,width-1,height-1,18,18)
        g.color=AwtColor(183,225,249,210);g.drawRoundRect(1,1,width-3,height-3,18,18)
        g.color=AwtColor(95,208,240);g.fillRoundRect(12,14,30,30,8,8)
        g.color=AwtColor(230,243,250);g.font=Font("SansSerif",Font.BOLD,13)
        g.drawString("Educon",12,65)
        g.font=Font("SansSerif",Font.PLAIN,10);g.drawString("Assignments",12,79)
        g.dispose()
    }

    private fun background():BufferedImage {
        val out=BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB)
        val colors=moltenColors(DynamicPaletteEngine.defaultForBgMode(MOLTEN_LAVA_BG_MODE))
        for(y in 0 until HEIGHT) for(x in 0 until WIDTH)
            out.setRGB(x,y,MoltenLavaField.pixel(x.toFloat()/WIDTH,y.toFloat()/WIDTH,0f,colors))
        return out
    }

    fun layer(x:Int,y:Int,seed:Int,bottom:Boolean,activation:Float):BufferedImage {
        val out=BufferedImage(CARD_WIDTH,CARD_HEIGHT,BufferedImage.TYPE_INT_ARGB)
        val g=out.createGraphics()
        g.drawImage(source,0,0,null)
        val p=CardErosionPosition(x.toFloat(),y.toFloat(),1f,1f,WIDTH.toFloat(),VIEWPORT_HEIGHT.toFloat())
        val first=(if(bottom) VIEWPORT_HEIGHT-DEPTH-y else -y.toFloat()).coerceIn(0f,CARD_HEIGHT.toFloat())
        val last=(if(bottom) VIEWPORT_HEIGHT-y.toFloat() else DEPTH-y).coerceIn(0f,CARD_HEIGHT.toFloat())
        forEachCardErosionCell(CARD_WIDTH.toFloat(),CARD_HEIGHT.toFloat(),first,last,2.5f,seed,bottom) { cx,cy,cw,ch,rank ->
            val leading=if(bottom) cy+ch else cy
            val removal=1f-cardErosionOpacity(cx+cw/2f,leading,p,DEPTH,activation,bottom,rank)
            if(removal>.0001f) {
                g.composite=AlphaComposite.DstOut.derive(removal)
                g.fill(Rectangle2D.Float(cx,cy,cw,ch))
            }
        }
        g.dispose()
        // There is never new alpha outside the true rounded card geometry, even
        // inside its rectangular bounds; nor can any pixel become more opaque.
        for(py in 0 until CARD_HEIGHT) for(px in 0 until CARD_WIDTH) {
            assertTrue((out.getRGB(px,py) ushr 24)<=(source.getRGB(px,py) ushr 24))
        }
        return out
    }

    fun frame(topY:Int,seed:Int,activation:Float=1f):BufferedImage {
        val out=background()
        val underlying=background()
        val x1=12;val x2=WIDTH-CARD_WIDTH-12
        val bottomY=VIEWPORT_HEIGHT-CARD_HEIGHT-topY
        val g=out.createGraphics()
        g.clipRect(0,VIEWPORT_TOP,WIDTH,VIEWPORT_HEIGHT)
        g.drawImage(layer(x1,topY,seed,false,activation),x1,VIEWPORT_TOP+topY,null)
        g.drawImage(layer(x2,bottomY,seed+19,true,activation),x2,VIEWPORT_TOP+bottomY,null)
        g.dispose()
        for(y in 0 until HEIGHT) for(x in 0 until WIDTH) {
            val inViewport=y in VIEWPORT_TOP until VIEWPORT_TOP+VIEWPORT_HEIGHT
            val inCard1=x in x1 until x1+CARD_WIDTH && y in VIEWPORT_TOP+topY until VIEWPORT_TOP+topY+CARD_HEIGHT
            val inCard2=x in x2 until x2+CARD_WIDTH && y in VIEWPORT_TOP+bottomY until VIEWPORT_TOP+bottomY+CARD_HEIGHT
            if(!inViewport || (!inCard1 && !inCard2))
                assertEquals("Outside cards x=$x y=$y",underlying.getRGB(x,y),out.getRGB(x,y))
        }
        return out
    }

    fun difference(a:BufferedImage,b:BufferedImage):Int {
        var count=0
        for(y in 0 until a.height) for(x in 0 until a.width)
            if(a.getRGB(x,y)!=b.getRGB(x,y)) count++
        return count
    }
}

class ScrollLipPreviewTest {
    @Test fun realLocalCellSequenceAndReverseWithDistinctEncounters() {
        val positions=listOf(44,30,15,0,-12,0,15,30,44)
        val seeds=listOf(173,752)
        val w=OfflineCardErosionPreview.WIDTH
        val h=OfflineCardErosionPreview.HEIGHT
        val preview=BufferedImage(w*positions.size,h*seeds.size,BufferedImage.TYPE_INT_RGB)
        val g=preview.createGraphics()
        val two=seeds.mapIndexed { row,seed ->
            positions.mapIndexed { col,position ->
                val frame=OfflineCardErosionPreview.frame(position,seed)
                g.drawImage(frame,col*w,row*h,null)
                g.font=Font("SansSerif",Font.BOLD,13);g.color=AwtColor.WHITE
                g.drawString("Seed $seed | y=$position",col*w+8,row*h+16)
                frame
            }.also { frames ->
                for(i in 0..4) assertEquals(0,OfflineCardErosionPreview.difference(frames[i],frames[frames.lastIndex-i]))
            }
        }
        g.dispose()
        assertTrue(OfflineCardErosionPreview.difference(two[0][3],two[1][3])>10)
        val file=File("build/card-pixel-erosion-preview.png")
        file.parentFile?.mkdirs();assertTrue(ImageIO.write(preview,"png",file))
    }
}