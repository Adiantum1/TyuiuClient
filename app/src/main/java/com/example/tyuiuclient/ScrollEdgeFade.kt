package com.example.tyuiuclient

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlin.random.Random
/** Limit each edge to half the viewport, so tiny lists cannot overlap masks. */
internal fun scrollFadeLength(viewportHeight: Float, maxFade: Float): Float =
    minOf(viewportHeight * 0.5f, maxFade).coerceAtLeast(0f)

internal const val SCROLL_PIXEL_LIP_DP = 40f

/** Coordinate-based waves and deterministic blocks: no time, random flicker, or
 * dependency on the scrolling content's color. Distances are physical pixels. */
internal fun scrollWaveDepth(x: Float, width: Float, maxDepth: Float, bottom: Boolean): Float {
    if (width <= 0f || maxDepth <= 0f) return 0f
    val phase = if (bottom) 1.65f else 0.35f
    val q = x / width
    return maxDepth * (0.75f + 0.16f * sin((q * 1.25f * 2f * PI).toFloat() + phase) +
        0.065f * sin((q * 2.45f * 2f * PI).toFloat() - phase * 0.7f))
}

private fun lipSmooth(lo: Float, hi: Float, x: Float): Float {
    val t = ((x - lo) / (hi - lo)).coerceIn(0f,1f)
    return t*t*(3f-2f*t)
}

/** Rank fixes when a cell starts eroding, while continuous progress fixes how
 * much remains. Traversing the same progress backward exactly reconstructs it. */
internal fun scrollErosionRank(ix: Int, iy: Int, bottom: Boolean, seed: Int = 0): Float {
    var h = ix * 374761393 + iy * 668265263 + seed * 1013904223 + if (bottom) 1979 else 149
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFF) / 65535f
}

internal fun scrollErosionOpacity(progress: Float, rank: Float): Float {
    val start=0.015f+0.58f*rank.coerceIn(0f,1f)
    val end=start+0.405f
    return 1f-lipSmooth(start,end,progress.coerceIn(0f,1f))
}

/** Ramps the effect with actual available scroll distance, not a binary switch. */
internal fun scrollEdgeActivation(distance: Float, ramp: Float): Float =
    if(distance<=0f || ramp<=0f || distance.isNaN()) 0f
    else if(distance>=ramp) 1f
    else lipSmooth(0f,ramp,distance)

internal fun scrollEdgeCompositedAlpha(mask: Float, activation: Float): Float =
    1f-(1f-mask.coerceIn(0f,1f))*activation.coerceIn(0f,1f)

private const val EDGE_ACTIVATION_DP = 28f

/** Each uninterrupted encounter with a viewport edge owns a new random pattern.
 * A reversal inside the band retains the seed; leaving the band clears it. */
internal class CardErosionEncounter(private val nextSeed: () -> Int = { Random.Default.nextInt() }) {
    private var top: Int? = null
    private var bottom: Int? = null
    fun seed(isBottom: Boolean, active: Boolean): Int? {
        if (isBottom) {
            if (!active) bottom = null
            else if (bottom == null) bottom = nextSeed()
            return bottom
        }
        if (!active) top = null
        else if (top == null) top = nextSeed()
        return top
    }
}

/** Actual local-to-viewport transform. No captured content is ever resampled. */
internal data class CardErosionPosition(val x: Float,val y: Float,val scaleX: Float,val scaleY: Float,val viewportWidth: Float,val viewportHeight: Float)

internal fun cardErosionOpacity(
    localX: Float,localY: Float,position: CardErosionPosition,maxDepth:Float,
    activation:Float,bottom:Boolean,rank:Float
): Float {
    if(activation<=0f || maxDepth<=0f) return 1f
    val vy = position.y + localY * position.scaleY
    val dist = if(bottom) position.viewportHeight-vy else vy
    val vx = position.x + localX * position.scaleX
    val wave = scrollWaveDepth(vx.coerceIn(0f,position.viewportWidth),position.viewportWidth,maxDepth,bottom).coerceAtLeast(0.1f)
    val progress=(1f-dist/wave).coerceIn(0f,1f)
    // An actual pixel retains its own erosion rank during the full approach.
    // Even when the viewport clips half a pixel, its visible half uses the same alpha.
    return scrollEdgeCompositedAlpha(scrollErosionOpacity(progress,rank),activation)
}

@Stable
internal class ScrollErosionViewport(
    val backwardDistance: () -> Float,
    val forwardDistance: () -> Float
) {
    var coordinates by mutableStateOf<LayoutCoordinates?>(null)
    var placement by mutableStateOf(Offset.Unspecified)
    fun modifier(): Modifier = Modifier.onGloballyPositioned {
        coordinates=it
        placement=it.positionInRoot()
    }
}

private val LocalScrollErosionViewport=staticCompositionLocalOf<ScrollErosionViewport?>{null}

@Composable
internal fun ScrollErosionGridViewport(state: LazyGridState, content:@Composable (Modifier)->Unit) {
    val viewport=remember(state) {
        ScrollErosionViewport(
            backwardDistance = {
                if(!state.canScrollBackward) 0f
                else if(state.firstVisibleItemIndex==0) state.firstVisibleItemScrollOffset.toFloat()
                else Float.POSITIVE_INFINITY
            },
            forwardDistance = {
                if(!state.canScrollForward) 0f else {
                    val info=state.layoutInfo
                    val last=info.visibleItemsInfo.lastOrNull { it.index==info.totalItemsCount-1 }
                    if(last==null) Float.POSITIVE_INFINITY
                    else (last.offset.y+last.size.height+info.afterContentPadding-info.viewportEndOffset).coerceAtLeast(0).toFloat()
                }
            })
    }
    CompositionLocalProvider(LocalScrollErosionViewport provides viewport) {
        content(viewport.modifier())
    }
}

@Composable
internal fun EdgeFadedLazyColumn(
    modifier: Modifier=Modifier,
    state: LazyListState=rememberLazyListState(),
    contentPadding: PaddingValues=PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical=Arrangement.Top,
    content: LazyListScope.()->Unit
) {
    val viewport=remember(state) {
        ScrollErosionViewport(
            backwardDistance={
                if(!state.canScrollBackward) 0f
                else if(state.firstVisibleItemIndex==0) state.firstVisibleItemScrollOffset.toFloat()
                else Float.POSITIVE_INFINITY
            },
            forwardDistance={
                if(!state.canScrollForward) 0f else {
                    val info=state.layoutInfo
                    val last=info.visibleItemsInfo.lastOrNull { it.index==info.totalItemsCount-1 }
                    if(last==null) Float.POSITIVE_INFINITY
                    else (last.offset+last.size+info.afterContentPadding-info.viewportEndOffset).coerceAtLeast(0).toFloat()
                }
            })
    }
    CompositionLocalProvider(LocalScrollErosionViewport provides viewport) {
        LazyColumn(modifier.then(viewport.modifier()),state=state,contentPadding=contentPadding,
            verticalArrangement=verticalArrangement,content=content)
    }
}

@Composable
internal fun EdgeFadedColumn(
    modifier: Modifier=Modifier,
    state: ScrollState=rememberScrollState(),
    contentModifier: Modifier=Modifier,
    verticalArrangement: Arrangement.Vertical=Arrangement.Top,
    horizontalAlignment: Alignment.Horizontal=Alignment.Start,
    content:@Composable ColumnScope.()->Unit
) {
    val viewport=remember(state) {
        ScrollErosionViewport(
            backwardDistance={state.value.toFloat()},
            forwardDistance={if(!state.canScrollForward) 0f else (state.maxValue-state.value).coerceAtLeast(0).toFloat()})
    }
    CompositionLocalProvider(LocalScrollErosionViewport provides viewport) {
        Column(modifier.then(viewport.modifier()).verticalScroll(state).then(contentModifier),
            verticalArrangement=verticalArrangement,horizontalAlignment=horizontalAlignment,content=content)
    }
}

private fun cardErosionPosition(viewport:ScrollErosionViewport,card:LayoutCoordinates?):CardErosionPosition? {
    // Read the placement rather than relying on an unobserved mutable coordinates object.
    if(!viewport.placement.x.isFinite()) return null
    val vp=viewport.coordinates ?: return null
    if(card==null || !vp.isAttached || !card.isAttached) return null
    val sample=runCatching {
        val o=vp.localPositionOf(card,Offset.Zero)
        val px=vp.localPositionOf(card,Offset(16f,0f))
        val py=vp.localPositionOf(card,Offset(0f,16f))
        CardErosionPosition(o.x,o.y,(px.x-o.x)/16f,(py.y-o.y)/16f,vp.size.width.toFloat(),vp.size.height.toFloat())
    }.getOrNull() ?: return null
    return sample.takeIf { it.x.isFinite() && it.y.isFinite() && it.scaleX.isFinite() && it.scaleY.isFinite()
        && it.scaleX>0f && it.scaleY>0f && it.viewportHeight>0f && it.viewportWidth>0f }
}

/** Pixel cells are partitioned in non-overlapping 3x3 fine-cell groups. Large
 * fragments are 7.5dp, medium 5dp, fine 2.5dp. Sizes and ranks are stable
 * for each encounter; no per-frame random changes or neighboring-card sampling. */
internal fun forEachCardErosionCell(
    width:Float,height:Float,firstY:Float,lastY:Float,unit:Float,seed:Int,bottom:Boolean,
    emit:(x:Float,y:Float,w:Float,h:Float,rank:Float)->Unit
) {
    if(width<=0f||height<=0f||unit<=0f||lastY<=firstY) return
    val group=unit*3f
    val columns=ceil(width/group).toInt()
    val first=floor(firstY.coerceIn(0f,height)/group).toInt()
    val end=ceil(lastY.coerceIn(0f,height)/group).toInt()
    fun cell(gx:Int,gy:Int,dx:Int,dy:Int,n:Int) {
        val x=(gx*3+dx)*unit
        val y=(gy*3+dy)*unit
        val right=min(x+n*unit,width)
        val lower=min(y+n*unit,height)
        if(right<=x||lower<=y||lower<=firstY||y>=lastY) return
        val rank=scrollErosionRank(gx*3+dx,gy*3+dy,bottom,seed)
        emit(x,y,right-x,lower-y,rank)
    }
    for(gy in first until end) for(gx in 0 until columns) {
        val mode=scrollErosionRank(gx,gy,bottom,seed xor 0x37A84B21)
        when {
            mode<0.24f -> cell(gx,gy,0,0,3)
            mode<0.58f -> {
                cell(gx,gy,0,0,2)
                for(i in 0..2) cell(gx,gy,2,i,1)
                cell(gx,gy,0,2,1);cell(gx,gy,1,2,1)
            }
            else -> for(dy in 0..2) for(dx in 0..2) cell(gx,gy,dx,dy,1)
        }
    }
}

private fun DrawScope.drawCardErosion(
    position:CardErosionPosition,depth:Float,amount:Float,bottom:Boolean,seed:Int
) {
    if(amount<=0f||depth<=0f) return
    val firstY=if(bottom) (position.viewportHeight-depth-position.y)/position.scaleY else -position.y/position.scaleY
    val lastY=if(bottom) (position.viewportHeight-position.y)/position.scaleY else (depth-position.y)/position.scaleY
    val lo=firstY.coerceIn(0f,size.height)
    val hi=lastY.coerceIn(0f,size.height)
    if(hi<=lo) return
    clipRect(0f,0f,size.width,size.height) {
        forEachCardErosionCell(size.width,size.height,lo,hi,2.5.dp.toPx(),seed,bottom) { x,y,w,h,rank ->
            val alpha=1f-cardErosionOpacity(x+w/2f,if(bottom) y+h else y,position,depth,amount,bottom,rank)
            if(alpha>0.0001f) {
                // A tiny reflected glass edge belongs to each surviving
                // fragment, never to its bounding box. SrcAtop preserves
                // its underlying shape/alpha even over the transparent corner.
                val gleam=sin(alpha*PI).toFloat().coerceIn(0f,1f)
                val line=0.65.dp.toPx().coerceAtMost(h*0.25f)
                if(gleam>0.03f) drawRect(Color.White.copy(alpha=0.22f*gleam),
                    topLeft=Offset(x,if(bottom) y+h-line else y),size=Size(w,line),blendMode=BlendMode.SrcAtop)
                drawRect(Color.Black.copy(alpha=alpha),topLeft=Offset(x,y),
                    size=Size(w,h),blendMode=BlendMode.DstOut)
            }
        }
    }
}

/** Apply erosion only to this card's own offscreen layer, never the viewport.
 * DstOut removes alpha. The optional local lens keeps the resulting alpha
 * unchanged; it cannot create a new pixel or sample a neighboring tile. */
@Composable
internal fun Modifier.cardEdgeErosion(): Modifier {
    val viewport=LocalScrollErosionViewport.current ?: return this
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var placement by remember { mutableStateOf(Offset.Unspecified) }
    val encounter=remember(viewport) { CardErosionEncounter() }
    val lensHolder=remember { CardLensHolder() }
    val maxDepthPx=with(LocalDensity.current) { SCROLL_PIXEL_LIP_DP.dp.toPx() }
    DisposableEffect(encounter) {
        onDispose { encounter.seed(false,false);encounter.seed(true,false) }
    }
    fun position():CardErosionPosition? {
        if(!placement.x.isFinite()) return null
        return cardErosionPosition(viewport,coordinates)
    }
    return this.onGloballyPositioned {
        coordinates=it;placement=it.positionInRoot()
        // Clear an encounter from layout as well as draw. A lazy prefetch
        // item can leave the viewport without being drawn again.
        cardErosionPosition(viewport,it)?.let { p ->
            val depth=scrollFadeLength(p.viewportHeight,maxDepthPx)
            val bottomY=p.y+it.size.height*p.scaleY
            if(p.y>=depth || bottomY<=0f) encounter.seed(false,false)
            if(bottomY<=p.viewportHeight-depth || p.y>=p.viewportHeight) encounter.seed(true,false)
        }
    }.graphicsLayer {
        val p=position()
        val depth=if(p!=null) scrollFadeLength(p.viewportHeight,SCROLL_PIXEL_LIP_DP.dp.toPx()) else 0f
        val top=scrollEdgeActivation(viewport.backwardDistance(),EDGE_ACTIVATION_DP.dp.toPx())
        val bottom=scrollEdgeActivation(viewport.forwardDistance(),EDGE_ACTIVATION_DP.dp.toPx())
        val intersects=p!=null && ((top>0f && p.y<depth && p.y+size.height*p.scaleY>0f) ||
            (bottom>0f && p.y+size.height*p.scaleY>p.viewportHeight-depth && p.y<p.viewportHeight))
        compositingStrategy=if(intersects) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        renderEffect=if(Build.VERSION.SDK_INT>=33 && intersects) {
            runCatching {
                lensHolder.get()?.effect(size.width,size.height,p,depth,1.dp.toPx(),top,bottom)
            }.getOrNull()
        } else null
    }.drawWithContent {
        drawContent()
        val p=position()
        if(p==null) { encounter.seed(false,false);encounter.seed(true,false);return@drawWithContent }
        val depth=scrollFadeLength(p.viewportHeight,SCROLL_PIXEL_LIP_DP.dp.toPx())
        val top=scrollEdgeActivation(viewport.backwardDistance(),EDGE_ACTIVATION_DP.dp.toPx())
        val bottom=scrollEdgeActivation(viewport.forwardDistance(),EDGE_ACTIVATION_DP.dp.toPx())
        val bottomY=p.y+size.height*p.scaleY
        val topSeed=encounter.seed(false,top>0f&&p.y<depth&&bottomY>0f)
        val bottomSeed=encounter.seed(true,bottom>0f&&bottomY>p.viewportHeight-depth&&p.y<p.viewportHeight)
        if(topSeed!=null) drawCardErosion(p,depth,top,false,topSeed)
        if(bottomSeed!=null) drawCardErosion(p,depth,bottom,true,bottomSeed)
    }
}
private class CardLensHolder {
    private var tried=false
    private var lens:CardEdgeLens?=null
    @RequiresApi(33)
    fun get():CardEdgeLens? {
        if(!tried) {
            tried=true
            lens=runCatching { CardEdgeLens() }.getOrNull()
        }
        return lens
    }
}

/** Local, alpha-preserving optical lip. The shader never clamps a source
 * coordinate to an edge. A missing/transparent/outside source contributes
 * nothing and the original pixel is kept, so no smeared vertical edge is possible. */
@RequiresApi(33)
internal class CardEdgeLens {
    private val shader=RuntimeShader("""
        uniform shader content;
        uniform float2 cardSize;
        uniform float2 viewport;
        uniform float2 origin;
        uniform float2 scale;
        uniform float depth;
        uniform float dp;
        uniform float2 edges;
        float wave(float x,float phase) {
            return depth*(0.75+0.16*sin(x*7.85398163+phase)+0.065*sin(x*15.393804-0.7*phase));
        }
        half4 main(float2 p) {
            half4 base=content.eval(p);
            if(base.a<0.015||depth<=0.0) return base;
            float2 screen=origin+p*scale;
            float top=edges.x>0.0?screen.y:depth;
            float bottom=edges.y>0.0?viewport.y-screen.y:depth;
            float d=min(top,bottom);
            if(d<=0.0||d>=depth) return base;
            float activation=top<bottom?edges.x:edges.y;
            float phase=top<bottom?0.35:1.65;
            float direction=top<bottom?1.0:-1.0;
            float x=screen.x/max(viewport.x,1.0);
            float local=clamp(d/max(wave(x,phase),0.1),0.0,1.0);
            float bend=sin(local*3.14159265)*activation;
            if(bend<0.001) return base;
            float ripple=sin(x*7.85398163+phase)+0.3*sin(x*15.393804-0.7*phase);
            float2 shift=float2(-sin((x-0.5)*3.14159265)*dp*1.6,
                direction*dp*(2.1+1.6*ripple))*bend;
            float2 q=p+shift/max(scale,float2(0.1));
            float2 s=origin+q*scale;
            if(q.x<0.0||q.y<0.0||q.x>=cardSize.x||q.y>=cardSize.y||
               s.x<0.0||s.y<0.0||s.x>=viewport.x||s.y>=viewport.y) return base;
            half4 bent=content.eval(q);
            if(bent.a<0.03) return base;
            // Color interpolation in premultiplied space with EXACT original
            // output coverage: source cannot expand the card or fill a hole.
            half3 tint=bent.rgb*base.a/bent.a;
            return half4(mix(base.rgb,tint,half(0.42*bend)),base.a);
        }
    """.trimIndent())
    private data class Params(val w:Float,val h:Float,val p:CardErosionPosition,val depth:Float,val dp:Float,val top:Float,val bottom:Float)
    private var prior:Params?=null
    private var cached:RenderEffect?=null
    fun effect(w:Float,h:Float,p:CardErosionPosition,depth:Float,dp:Float,top:Float,bottom:Float):RenderEffect? {
        if(w<=0f||h<=0f||depth<=0f||!w.isFinite()||!h.isFinite()) return null
        val params=Params(w,h,p,depth,dp,top,bottom)
        if(params==prior&&cached!=null) return cached
        shader.setFloatUniform("cardSize",w,h)
        shader.setFloatUniform("viewport",p.viewportWidth,p.viewportHeight)
        shader.setFloatUniform("origin",p.x,p.y)
        shader.setFloatUniform("scale",p.scaleX,p.scaleY)
        shader.setFloatUniform("depth",depth)
        shader.setFloatUniform("dp",dp)
        shader.setFloatUniform("edges",top,bottom)
        cached=android.graphics.RenderEffect.createRuntimeShaderEffect(shader,"content").asComposeRenderEffect()
        prior=params
        return cached
    }
}