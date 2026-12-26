package com.example.tyuiuclient

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One shared, unblurred display list of the existing Compose background. Only dashboard
 * tiles consume it. Unlike a conventional Modifier.blur(), this contains the actual
 * wallpaper/procedural scene, not the tile's foreground or a flat color.
 */
@Stable
internal class DashboardBackdrop(val sourceLayer: GraphicsLayer) {
    var coordinates by mutableStateOf<LayoutCoordinates?>(null)
        private set
    var placement by mutableStateOf(Offset.Unspecified)
        private set

    fun capture(): Modifier = Modifier
        .onGloballyPositioned {
            coordinates = it
            placement = it.positionInRoot()
        }
        .drawWithContent {
            // Record once, then draw the same sharp scene normally. Tile layers will
            // reference this display list; they do not decode or animate a second wallpaper.
            sourceLayer.record { this@drawWithContent.drawContent() }
            drawLayer(sourceLayer)
        }
}

@Composable
internal fun rememberDashboardBackdrop(): DashboardBackdrop {
    val source = rememberGraphicsLayer()
    return remember(source) { DashboardBackdrop(source) }
}

/** SurfaceView video and pre-Android 12 do not expose a compatible backdrop render effect. */
internal fun dashboardBackdropSupported(bgMode: Int, type: CustomBgType, api: Int = Build.VERSION.SDK_INT): Boolean =
    api >= 31 && bgMode != 0 && !(bgMode == 4 && type == CustomBgType.VIDEO)

internal data class DashboardTileSample(
    val scaleX: Float,
    val scaleY: Float,
    val translateX: Float,
    val translateY: Float
)

/**
 * The inverse of the tile's actual placement relative to the background.
 * Sampling in this coordinate system keeps the wallpaper aligned during grid scrolling,
 * parallax, overscan and the temporary drag enlargement. The extra margin is blurred
 * before clipping to the rounded tile, avoiding hard/transparent blur seams.
 */
internal fun dashboardTileSample(origin: Offset, xProbe: Offset, yProbe: Offset, probeDistance: Float, pad: Float): DashboardTileSample? {
    if (probeDistance <= 0f || !probeDistance.isFinite() ||
        !origin.x.isFinite() || !origin.y.isFinite()) return null
    val sx = (xProbe.x - origin.x) / probeDistance
    val sy = (yProbe.y - origin.y) / probeDistance
    if (!sx.isFinite() || !sy.isFinite() || sx < 0.1f || sy < 0.1f ||
        abs(xProbe.y - origin.y) > 0.05f * probeDistance ||
        abs(yProbe.x - origin.x) > 0.05f * probeDistance) return null
    return DashboardTileSample(1f / sx, 1f / sy, pad - origin.x / sx, pad - origin.y / sy)
}

/** A GPU blur of only this visible tile's cropped backdrop with a small bleed margin. */
@Composable
private fun DashboardBlurUnderlay(
    backdrop: DashboardBackdrop,
    motion: Offset,
    motionScale: Float,
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp
) {
    val sampleLayer = rememberGraphicsLayer()
    var tileCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var tilePlacement by remember { mutableStateOf(Offset.Unspecified) }

    Box(
        modifier = modifier
            .onGloballyPositioned {
                tileCoordinates = it
                tilePlacement = it.positionInRoot()
            }
            .drawWithCache {
                val radius = 15.dp.toPx()
                val pad = (radius * 2f).roundToInt().coerceAtLeast(1)
                val layerSize = IntSize(
                    size.width.roundToInt().coerceAtLeast(1) + pad * 2,
                    size.height.roundToInt().coerceAtLeast(1) + pad * 2
                )
                sampleLayer.renderEffect = BlurEffect(null, radius, radius, TileMode.Clamp)
                sampleLayer.clip = true

                // Refract the existing blurred scene just inside the rounded perimeter.
                // This is a second draw of the same captured texture, not another blur or decode.
                val rimWidth = 5.dp.toPx().coerceAtMost(size.minDimension * 0.18f)
                val rounded = corner.toPx().coerceAtMost(size.minDimension / 2f)
                val rim = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRoundRect(RoundRect(Rect(0f,0f,size.width,size.height),CornerRadius(rounded)))
                    if (size.width > rimWidth * 2f && size.height > rimWidth * 2f)
                        addRoundRect(RoundRect(Rect(rimWidth,rimWidth,size.width-rimWidth,size.height-rimWidth),
                            CornerRadius((rounded-rimWidth).coerceAtLeast(0f))))
                }
                val lensX = dashboardLensZoom(size.width, 2.6.dp.toPx())
                val lensY = dashboardLensZoom(size.height, 2.6.dp.toPx())

                onDrawBehind {
                    // Read placement signals here (draw invalidation, not recomposition).
                    // Draw-time coordinates also include graphicsLayer translations/scales.
                    if (!tilePlacement.x.isFinite() || !backdrop.placement.x.isFinite() ||
                        !motion.x.isFinite() || !motionScale.isFinite()) return@onDrawBehind
                    val parent = backdrop.coordinates
                    val tile = tileCoordinates
                    if (parent == null || tile == null || !parent.isAttached || !tile.isAttached ||
                        backdrop.sourceLayer.isReleased || backdrop.sourceLayer.size == IntSize.Zero) return@onDrawBehind

                    val probe = 32f
                    val transform = runCatching {
                        dashboardTileSample(
                            parent.localPositionOf(tile, Offset.Zero),
                            parent.localPositionOf(tile, Offset(probe, 0f)),
                            parent.localPositionOf(tile, Offset(0f, probe)),
                            probe, pad.toFloat()
                        )
                    }.getOrNull() ?: return@onDrawBehind

                    sampleLayer.record(size = layerSize) {
                        clipRect(0f, 0f, layerSize.width.toFloat(), layerSize.height.toFloat()) {
                            translate(transform.translateX, transform.translateY) {
                                scale(transform.scaleX, transform.scaleY, pivot = Offset.Zero) {
                                    drawLayer(backdrop.sourceLayer)
                                }
                            }
                        }
                    }
                    // RenderEffect touches the local padded crop only. The rounded parent
                    // clips away the padding, so the sharp title is never part of the blur.
                    translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(sampleLayer) }
                    clipPath(rim) {
                        scale(lensX, lensY, pivot = center) {
                            translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(sampleLayer) }
                        }
                    }
                }
            }
    )
}


internal val DashboardChromeInset = 16.dp
internal val DashboardChromeGap = DashboardChromeInset

/** A restrained light edge follows the actual glyph, never the text bounding box. */
@Composable
internal fun dashboardGlyphStyle(style: TextStyle, light: Boolean): TextStyle {
    if (!light) return style
    val density = LocalDensity.current
    return style.copy(shadow = with(density) {
        Shadow(Color.White.copy(alpha = 0.63f), Offset(0f, 0.35.dp.toPx()), 1.15.dp.toPx())
    })
}

/** Separate light-only dashboard chrome, using the same real sampled wallpaper as the tiles. */
@Composable
internal fun DashboardChromePanel(
    backdrop: DashboardBackdrop?,
    solidFallback: Boolean,
    modifier: Modifier = Modifier,
    motion: Offset = Offset.Zero,
    lightTint: Float = LIGHT_CHROME_GLASS_ALPHA,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val palette = LocalAppPalette.current
    val matte = lerp(LightGlassMatte, palette.primary, 0.035f)
    val opacity = if (solidFallback) 0.95f else if (backdrop == null) LIGHT_GLASS_FALLBACK_ALPHA else lightTint
    val edge = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.80f),
        lerp(matte, palette.primary, 0.12f).copy(alpha = 0.48f), Color.Black.copy(alpha = 0.18f)))
    Box(modifier.clip(shape).border(BorderStroke(1.dp, edge), shape)) {
        if (backdrop != null) DashboardBlurUnderlay(backdrop, motion, 1f, Modifier.matchParentSize(), corner = 18.dp)
        Box(Modifier.matchParentSize().background(matte.copy(alpha = opacity)))
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.14f), 1f to Color.Black.copy(alpha = 0.035f))))
        Box(Modifier.matchParentSize().dashboardOpticalBevel(18.dp, true, palette.secondary))
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DashboardHeaderBar(
    light: Boolean,
    backdrop: DashboardBackdrop?,
    solidFallback: Boolean,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    if (!light) {
        // The approved dark dashboard remains exactly the original transparent bar.
        TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            title = title, actions = actions)
    } else {
        Box(Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = DashboardChromeInset, end = DashboardChromeInset,
                top = DashboardChromeInset, bottom = DashboardChromeGap)) {
            DashboardChromePanel(backdrop, solidFallback,
                modifier = Modifier.fillMaxWidth().testTag("dashboard-light-header")) {
                // The enclosing frame has already handled system insets; the bar itself
                // stays transparent and is clipped by the rounded glass panel.
                TopAppBar(colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent), windowInsets = WindowInsets(0, 0, 0, 0),
                    title = title, actions = actions)
            }
        }
    }
}

@Composable
internal fun DashboardClockPanel(
    light: Boolean,
    backdrop: DashboardBackdrop?,
    solidFallback: Boolean,
    motion: Offset,
    content: @Composable ColumnScope.() -> Unit
) {
    if (!light) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 16.dp)
            .graphicsLayer { translationX = motion.x; translationY = motion.y },
            horizontalAlignment = Alignment.CenterHorizontally, content = content)
    } else {
        DashboardChromePanel(backdrop, solidFallback,
            modifier = Modifier.fillMaxWidth().padding(horizontal = DashboardChromeInset)
                .graphicsLayer { translationX = motion.x; translationY = motion.y }
                .testTag("dashboard-light-clock"), motion = motion) {
            Column(Modifier.align(Alignment.Center).padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, content = content)
        }
        // The gap is outside the scrollable grid; it can't disappear when a row scrolls up.
        Spacer(Modifier.height(DashboardChromeGap))
    }
}
@Composable
internal fun DashboardLessonPanel(light: Boolean, backdrop: DashboardBackdrop?, solidFallback: Boolean,
                                  motion: Offset, onOpen: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        .graphicsLayer { translationX = motion.x; translationY = motion.y }
        .clickable(onClick = onOpen)
    if (light) DashboardChromePanel(backdrop, solidFallback, modifier, motion,
        lightTint = LIGHT_SECONDARY_GLASS_ALPHA, content = content)
    else GlassCard(modifier = modifier, shape = RoundedCornerShape(18.dp), solidFallback = solidFallback, content = content)
}

/** Square at normal font scale; grow all tiles equally for enlarged accessibility text. */
internal fun dashboardTileHeightPx(width: Int, fontScale: Float, density: Float): Int =
    if (fontScale <= 1.2f) width else maxOf(width, (160f * fontScale * density).roundToInt())

internal fun Modifier.dashboardTileSize(): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    } else {
        val width = constraints.maxWidth
        val height = constraints.constrainHeight(dashboardTileHeightPx(width, fontScale, density))
        val placeable = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { placeable.placeRelative(0, 0) }
    }
}

/**
 * Matte, gently beveled dashboard glass. No direct change to the existing GlassCard
 * component used for login, current lesson, etc. All content is drawn after the blur.
 */
@Composable
internal fun FrostedDashboardTile(
    tile: TileType,
    backdrop: DashboardBackdrop?,
    solidFallback: Boolean,
    editMode: Boolean,
    openEnabled: Boolean,
    motion: Offset,
    motionScale: Float,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val colors = MaterialTheme.colorScheme
    val lightSurface = colors.surface.luminance() > 0.45f
    val shape = RoundedCornerShape(22.dp)
    val base = if (lightSurface) LightGlassMatte else Color(0xFF182730)
    val matte = lerp(base, palette.primary, if (lightSurface) 0.035f else 0.075f)
    val opacity = when {
        solidFallback -> 0.96f
        backdrop != null -> if (lightSurface) LIGHT_DASHBOARD_GLASS_ALPHA else 0.58f
        else -> if (lightSurface) LIGHT_GLASS_FALLBACK_ALPHA else 0.86f
    }
    val border = Brush.linearGradient(listOf(
        Color.White.copy(alpha = if (lightSurface) 0.82f else 0.25f),
        lerp(matte, palette.primary, 0.15f).copy(alpha = 0.45f),
        Color.Black.copy(alpha = if (lightSurface) 0.19f else 0.44f)
    ))

    Box(
        modifier = modifier
            .cardEdgeErosion()
            .clip(shape)
            .clickable(enabled = openEnabled && !editMode, onClickLabel = "Открыть ${tile.title}", onClick = onOpen)
            .border(BorderStroke(1.dp, border), shape)
    ) {
        if (backdrop != null) {
            DashboardBlurUnderlay(backdrop, motion, motionScale, Modifier.matchParentSize())
        }
        // Neutral, satin-translucent frost. The subdued top edge and lower shading
        // suggest finely sandblasted glass rather than glossy colored plastic.
        Box(Modifier.matchParentSize().background(matte.copy(alpha = opacity)))
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (lightSurface) 0.20f else 0.085f),
                    0.45f to Color.Transparent,
                    1f to Color.Black.copy(alpha = if (lightSurface) 0.04f else 0.14f)
                )
            )
        )

        Box(Modifier.matchParentSize().dashboardOpticalBevel(22.dp, lightSurface, palette.secondary))
        Column(
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp).padding(bottom = if (editMode) 24.dp else 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DashboardEngravedLabel(
                text = tile.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (lightSurface) FontWeight.SemiBold else FontWeight.Bold),
                foreground = if (lightSurface) LightDashboardTitleInk else Color(0xFFD9E5EB),
                lightSurface = lightSurface
            )
            // Keep the existing helpful subtitle. The title still has identical typography
            // on every tile; wrapping is allowed and there is no auto-shrinking.
            if (!editMode) DashboardEngravedLabel(
                text = tile.subtitle, style = if (lightSurface) MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal) else MaterialTheme.typography.labelSmall,
                foreground = if (lightSurface) LightGlassSubtitleInk else Color(0xFFC4D0D7),
                lightSurface = lightSurface, maxLines = 2
            )
        }
        if (editMode) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).size(40.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Удалить плитку ${tile.title}",
                    tint = if (lightSurface) LightGlassInk else Color(0xFFDAE4E9))
            }
        }
    }
}

/** Opposite bevel edges form recessed lettering; only the crisp front copy is semantic. */
@Composable
internal fun DashboardEngravedLabel(
    text: String,
    style: TextStyle,
    foreground: Color,
    lightSurface: Boolean,
    maxLines: Int = Int.MAX_VALUE
) {
    val overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis
    if (lightSurface) {
        // A single, crisp foreground glyph run avoids the doubled weight of two
        // offset text copies on pale glass. The only glow comes from the glyph shadow.
        Text(text, modifier = Modifier.fillMaxWidth(), style = dashboardGlyphStyle(style, true),
            color = foreground, textAlign = TextAlign.Center, maxLines = maxLines,
            overflow = overflow, softWrap = true)
        return
    }
    Box(Modifier.fillMaxWidth()) {
        Text(
            text, modifier = Modifier.fillMaxWidth().offset(0.65.dp, 0.75.dp).clearAndSetSemantics { },
            style = style, color = Color.White.copy(alpha = if (lightSurface) 0.79f else 0.32f),
            textAlign = TextAlign.Center, maxLines = maxLines, overflow = overflow, softWrap = true
        )
        Text(
            text, modifier = Modifier.fillMaxWidth().offset((-0.65).dp, (-0.75).dp).clearAndSetSemantics { },
            style = style, color = Color.Black.copy(alpha = if (lightSurface) 0.40f else 0.82f),
            textAlign = TextAlign.Center, maxLines = maxLines, overflow = overflow, softWrap = true
        )
        Text(
            text, modifier = Modifier.fillMaxWidth(), style = style, color = foreground,
            textAlign = TextAlign.Center, maxLines = maxLines, overflow = overflow, softWrap = true
        )
    }
}

internal data class ClockGlyphOutline(val inner: Color, val outer: Color)

internal fun clockGlyphOutline(fill: Color): ClockGlyphOutline {
    val luminance = fill.luminance()
    val contrastBlack = (luminance + 0.05f) / 0.05f
    val contrastWhite = 1.05f / (luminance + 0.05f)
    return if (contrastBlack >= contrastWhite)
        ClockGlyphOutline(Color.Black, Color.White.copy(alpha = 0.74f))
    else ClockGlyphOutline(Color.White, Color.Black.copy(alpha = 0.74f))
}

// Stroke is centered on the glyph path; the unchanged fill covers its interior half.
internal val ClockInnerStroke = 2.8.dp
internal val ClockOuterStroke = 4.2.dp

/** Draw the outline from the actual Text layout, not a second accessible label. The
 * numeric text keeps its original typography, measuring and foreground color. */
@Composable
internal fun DashboardOutlinedClock(time: String, color: Color, light: Boolean, modifier: Modifier = Modifier) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val outline = remember(color) { clockGlyphOutline(color) }
    Text(
        text = time,
        fontSize = 44.sp,
        fontWeight = FontWeight.Bold,
        style = dashboardGlyphStyle(LocalTextStyle.current, light),
        color = color,
        onTextLayout = { layout = it },
        modifier = modifier.drawWithContent {
            layout?.takeIf { it.layoutInput.text.text == time }?.let { result ->
                // Contrasting outer hairline protects the edge on both extremes
                // of a moving wallpaper without a backdrop plate or a blurry halo.
                drawText(result, color = outline.outer, shadow = Shadow.None,
                    drawStyle = Stroke(width = ClockOuterStroke.toPx(), join = StrokeJoin.Round))
                drawText(result, color = outline.inner, shadow = Shadow.None,
                    drawStyle = Stroke(width = ClockInnerStroke.toPx(), join = StrokeJoin.Round))
            }
            drawContent()
        }
    )
}
/** Mild optical magnification maps at most displacement pixels at each edge. */
internal fun dashboardLensZoom(length: Float, displacement: Float): Float =
    if (!length.isFinite() || length <= 0f || !displacement.isFinite()) 1f
    else (1f + 2f * displacement.coerceAtLeast(0f) / length).coerceIn(1f, 1.12f)

/** Fine inset reflection and opposing shadow of a polished bevel. Restricts the
 * treatment to the rim; the matte central glass and its alpha remain unchanged. */
private fun Modifier.dashboardOpticalBevel(radius: Dp, light: Boolean, accent: Color): Modifier = drawWithCache {
    val inset = 2.5.dp.toPx().coerceAtMost(size.minDimension * 0.20f)
    val corner = (radius.toPx() - inset).coerceAtLeast(0f)
    val innerSize = Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f))
    val reflection = Brush.linearGradient(
        0f to Color.White.copy(alpha = if (light) 0.50f else 0.24f),
        0.32f to Color.White.copy(alpha = if (light) 0.12f else 0.04f),
        0.64f to Color.Black.copy(alpha = if (light) 0.08f else 0.24f),
        1f to accent.copy(alpha = if (light) 0.21f else 0.27f),
        start = Offset.Zero, end = Offset(size.width, size.height)
    )
    onDrawBehind {
        if (innerSize.width > 0f && innerSize.height > 0f) {
            drawRoundRect(reflection, topLeft = Offset(inset,inset), size = innerSize,
                cornerRadius = CornerRadius(corner), style = Stroke(width = 0.8.dp.toPx()))
        }
    }
}