package com.example.tyuiuclient

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScrollEdgeFadeRenderTest {
    @get:Rule val rule = createComposeRule()

    @OptIn(ExperimentalTestApi::class)
    @Test fun scrollBoundaryRevealsWallpaperOnlyWhereContentContinues() {
        lateinit var state: LazyListState
        lateinit var scope: CoroutineScope
        rule.setContent {
            state = rememberLazyListState()
            scope = rememberCoroutineScope()
            Box(Modifier.size(200.dp,240.dp).background(Color.Blue).testTag("fade-scene")) {
                EdgeFadedLazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                    items(10) { Box(Modifier.fillMaxWidth().height(100.dp).cardEdgeErosion().background(Color.Red)) }
                }
            }
        }
        val scene = rule.onNodeWithTag("fade-scene")
        fun samples(): List<Color> {
            val pixels = scene.captureToImage().toPixelMap()
            return listOf(pixels[pixels.width/2,2], pixels[pixels.width/2,pixels.height/2],
                pixels[pixels.width/2,pixels.height-3])
        }
        val start = samples()
        assertTrue(start[0].red > .9f)
        assertTrue(start[2].blue > .7f)
        rule.runOnIdle { scope.launch { state.scrollToItem(2, 20) } }
        rule.waitForIdle()
        val middle = samples()
        assertTrue(middle[0].blue > .7f && middle[2].blue > .7f)
        assertTrue(middle[1].red > .9f)
        rule.runOnIdle { scope.launch { state.scrollToItem(9) } }
        rule.waitForIdle()
        val end = samples()
        assertTrue(end[0].blue > .7f)
        assertTrue(end[2].red > .9f)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun nonScrollableContentKeepsBothEdgesOpaque() {
        rule.setContent {
            Box(Modifier.size(150.dp,100.dp).background(Color.Blue).testTag("static-scene")) {
                EdgeFadedLazyColumn(modifier = Modifier.fillMaxSize()) {
                    item { Box(Modifier.fillMaxWidth().height(100.dp).cardEdgeErosion().background(Color.Red)) }
                }
            }
        }
        val pixels = rule.onNodeWithTag("static-scene").captureToImage().toPixelMap()
        assertTrue(pixels[pixels.width/2,2].red>.95f)
        assertTrue(pixels[pixels.width/2,pixels.height-3].red>.95f)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun firstAndLastPixelsDoNotTurnTheEntireLipOnOrOff() {
        lateinit var state: LazyListState
        lateinit var scope: CoroutineScope
        rule.setContent {
            state=rememberLazyListState();scope=rememberCoroutineScope()
            Box(Modifier.size(200.dp,240.dp).background(Color.Blue).testTag("endpoint-scene")) {
                EdgeFadedLazyColumn(state=state,modifier=Modifier.fillMaxSize()) {
                    items(10) { Box(Modifier.fillMaxWidth().height(100.dp).cardEdgeErosion().background(Color.Red)) }
                }
            }
        }
        fun edge(top:Boolean):Color {
            val p=rule.onNodeWithTag("endpoint-scene").captureToImage().toPixelMap()
            return p[p.width/2,if(top)2 else p.height-3]
        }
        for(offset in listOf(0,1,2,1,0)) {
            rule.runOnIdle { scope.launch { state.scrollToItem(0,offset) } }
            rule.waitForIdle()
            assertTrue("Near start $offset",edge(true).red>.93f)
        }
        rule.runOnIdle { scope.launch { state.scrollToItem(9) } };rule.waitForIdle()
        assertTrue(edge(false).red>.95f)
        rule.runOnIdle { scope.launch { state.scrollBy(-1f) } };rule.waitForIdle()
        assertTrue("One pixel before end",edge(false).red>.93f)
        rule.runOnIdle { scope.launch { state.scrollBy(1f) } };rule.waitForIdle()
        assertTrue("Restored at end",edge(false).red>.95f)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun cardErosionCannotPaintAcrossMarginsOrInterCardGaps() {
        lateinit var state: LazyListState
        lateinit var scope: CoroutineScope
        rule.setContent {
            state=rememberLazyListState();scope=rememberCoroutineScope()
            Box(Modifier.size(200.dp,240.dp).background(Color.Blue).testTag("margin-scene")) {
                EdgeFadedLazyColumn(
                    state=state, modifier=Modifier.fillMaxSize(),
                    contentPadding=PaddingValues(horizontal=18.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp)
                ) {
                    items(10) { Box(Modifier.fillMaxWidth().height(100.dp).cardEdgeErosion().background(Color.Red)) }
                }
            }
        }
        rule.runOnIdle { scope.launch { state.scrollToItem(2, 24) } }
        rule.waitForIdle()
        val p=rule.onNodeWithTag("margin-scene").captureToImage().toPixelMap()
        for(y in 0 until p.height) {
            assertTrue("Left margin at $y",p[2,y].blue>.95f && p[2,y].red<.05f)
            assertTrue("Right margin at $y",p[p.width-3,y].blue>.95f && p[p.width-3,y].red<.05f)
        }
        assertTrue((p.height/3 until p.height*2/3).any { y ->
            (p.width/5 until p.width*4/5).all { x -> p[x,y].blue>.95f && p[x,y].red<.05f }
        })
    }
}