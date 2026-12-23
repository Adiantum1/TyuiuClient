package com.example.tyuiuclient

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor

private data class TabBounds(val left: Float, val width: Float)

/**
 * Animated day-of-week selector ("тележка"):
 * A glowing pill carriage that slides smoothly across days of the week with spring inertia,
 * velocity-based elastic stretch, and a fading light trail behind its movement direction.
 */
@Composable
fun ScheduleDaySwitcher(
    days: List<String>,
    pagerState: PagerState,
    onSelectDay: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (days.isEmpty()) return

    val palette = LocalAppPalette.current
    val scrollState = rememberScrollState()
    val boundsMap = remember(days.size) { mutableStateMapOf<Int, TabBounds>() }

    // Target continuous position synced with HorizontalPager swipe & taps
    val rawPagePos = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, (days.lastIndex).toFloat().coerceAtLeast(0f))

    // Spring-driven carriage position & lagging trail position for inertia + light trail
    val carriagePos = remember { Animatable(rawPagePos) }
    val trailPos = remember { Animatable(rawPagePos) }

    LaunchedEffect(rawPagePos, pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            // Immediate responsive tracking while dragging pager
            carriagePos.snapTo(rawPagePos)
            trailPos.animateTo(
                targetValue = rawPagePos,
                animationSpec = tween(durationMillis = 160)
            )
        } else {
            // Elastic spring overshoot when clicking a tab or settling
            carriagePos.animateTo(
                targetValue = rawPagePos,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    LaunchedEffect(carriagePos.value) {
        if (!pagerState.isScrollInProgress) {
            trailPos.animateTo(
                targetValue = carriagePos.value,
                animationSpec = tween(durationMillis = 190)
            )
        }
    }

    // Auto-scroll horizontal strip to keep active day visible
    LaunchedEffect(pagerState.currentPage, boundsMap.size) {
        val b = boundsMap[pagerState.currentPage] ?: return@LaunchedEffect
        val targetScroll = (b.left - 180f).toInt().coerceAtLeast(0)
        scrollState.animateScrollTo(targetScroll)
    }

    fun interpolateBounds(pos: Float): TabBounds? {
        val maxIdx = days.lastIndex
        val clamped = pos.coerceIn(0f, maxIdx.toFloat())
        val low = floor(clamped).toInt().coerceIn(0, maxIdx)
        val high = (low + 1).coerceIn(0, maxIdx)
        val frac = clamped - low
        val bLow = boundsMap[low] ?: return null
        val bHigh = boundsMap[high] ?: bLow
        return TabBounds(
            left = bLow.left + (bHigh.left - bLow.left) * frac,
            width = bLow.width + (bHigh.width - bLow.width) * frac
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0E141E).copy(alpha = 0.55f))
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(scrollState)
        ) {
            // Sliding glowing carriage ("тележка") + motion trail drawn behind tabs
            Canvas(
                modifier = Modifier
                    .matchParentSize()
            ) {
                val cBounds = interpolateBounds(carriagePos.value) ?: return@Canvas
                val tBounds = interpolateBounds(trailPos.value) ?: cBounds

                val velocityDelta = cBounds.left - tBounds.left
                val stretch = (abs(velocityDelta) * 0.20f).coerceAtMost(24f)
                val pillTop = 2.dp.toPx()
                val pillHeight = (size.height - 4.dp.toPx()).coerceAtLeast(1f)
                val corner = CornerRadius(12.dp.toPx(), 12.dp.toPx())

                // 1. Motion trail behind the carriage
                if (abs(velocityDelta) > 2f) {
                    val trailLeft = minOf(tBounds.left, cBounds.left)
                    val trailRight = maxOf(tBounds.left + tBounds.width, cBounds.left + cBounds.width)
                    val trailWidth = (trailRight - trailLeft).coerceAtLeast(1f)
                    val movingRight = velocityDelta > 0f
                    val trailColors = if (movingRight) {
                        listOf(
                            Color.Transparent,
                            palette.secondary.copy(alpha = 0.24f),
                            palette.primary.copy(alpha = 0.36f)
                        )
                    } else {
                        listOf(
                            palette.primary.copy(alpha = 0.36f),
                            palette.secondary.copy(alpha = 0.24f),
                            Color.Transparent
                        )
                    }
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = trailColors,
                            startX = trailLeft,
                            endX = trailRight
                        ),
                        topLeft = Offset(trailLeft, pillTop + 2.dp.toPx()),
                        size = Size(trailWidth, (pillHeight - 4.dp.toPx()).coerceAtLeast(1f)),
                        cornerRadius = corner
                    )
                }

                val pillLeft = (cBounds.left - stretch * 0.4f).coerceAtLeast(0f)
                val pillWidth = (cBounds.width + stretch * 0.8f).coerceAtLeast(1f)

                // 2. Soft radial ambient glow beneath the carriage
                val center = Offset(pillLeft + pillWidth / 2f, size.height / 2f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.38f),
                            palette.secondary.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = maxOf(pillWidth * 0.85f, pillHeight * 1.1f)
                    ),
                    radius = maxOf(pillWidth * 0.85f, pillHeight * 1.1f),
                    center = center
                )

                // 3. Main frosted neon carriage pill
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.34f),
                            palette.secondary.copy(alpha = 0.28f)
                        ),
                        start = Offset(pillLeft, 0f),
                        end = Offset(pillLeft + pillWidth, size.height)
                    ),
                    topLeft = Offset(pillLeft, pillTop),
                    size = Size(pillWidth, pillHeight),
                    cornerRadius = corner
                )

                // 4. Crisp bottom neon runner bar ("рельса тележки")
                val barWidth = (pillWidth * 0.56f).coerceAtLeast(12f)
                val barLeft = pillLeft + (pillWidth - barWidth) / 2f
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(palette.primary, palette.secondary),
                        startX = barLeft,
                        endX = barLeft + barWidth
                    ),
                    topLeft = Offset(barLeft, size.height - 3.5.dp.toPx()),
                    size = Size(barWidth, 2.5.dp.toPx()),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                days.forEachIndexed { idx, label ->
                    val selected = pagerState.currentPage == idx
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(220),
                        label = "day_tab_color"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(40.dp)
                            .widthIn(min = 56.dp)
                            .onGloballyPositioned { coords ->
                                boundsMap[idx] = TabBounds(
                                    left = coords.positionInParent().x,
                                    width = coords.size.width.toFloat()
                                )
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelectDay(idx) }
                            .padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
