package com.example.tyuiuclient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/**
 * Secondary-screen frost: one original display list and one half-resolution, softly
 * blurred derivative shared by every visible surface. Only clipped portions of the
 * derivative are drawn; the actual background remains sharp outside cards.
 *
 * The dashboard has its own existing renderer and never receives this context.
 */
@Stable
internal class SecondaryBackdrop(
    val sharp: GraphicsLayer,
    val frosted: GraphicsLayer,
    private val radius: Float
) {
    var coordinates by mutableStateOf<LayoutCoordinates?>(null)
        private set
    var placement by mutableStateOf(Offset.Unspecified)
        private set

    fun capture(): Modifier = Modifier
        .onGloballyPositioned { coordinates = it; placement = it.positionInRoot() }
        .drawWithContent {
            sharp.record { this@drawWithContent.drawContent() }
            val width = size.width.coerceAtLeast(1f)
            val height = size.height.coerceAtLeast(1f)
            val lowSize = secondaryRasterSize(sharp.size)
            val sx = lowSize.width / width
            val sy = lowSize.height / height
            frosted.clip = true
            frosted.record(size = lowSize) {
                scale(sx, sy, pivot = Offset.Zero) { drawLayer(sharp) }
            }
            drawLayer(sharp)
        }

    fun configure() {
        // This is a single low-resolution GPU effect, independent of list row count.
        frosted.renderEffect = BlurEffect(null, radius * 0.5f, radius * 0.5f, TileMode.Clamp)
    }
}

@Composable
internal fun rememberSecondaryBackdrop(): SecondaryBackdrop {
    val sharp = rememberGraphicsLayer()
    val frosted = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { 13.dp.toPx() }
    return remember(sharp, frosted, radius) {
        SecondaryBackdrop(sharp, frosted, radius).also { it.configure() }
    }
}

internal val LocalSecondaryBackdrop = staticCompositionLocalOf<SecondaryBackdrop?> { null }
private val LocalSecondaryGlassDepth = staticCompositionLocalOf { 0 }

/** Sample the shared frosted image in screen coordinates, then clip to the parent shape. */
@Composable
private fun SecondaryFrostSample(backdrop: SecondaryBackdrop, shape: Shape, modifier: Modifier = Modifier) {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var placement by remember { mutableStateOf(Offset.Unspecified) }
    Box(modifier
        .onGloballyPositioned { coordinates = it; placement = it.positionInRoot() }
        .drawWithCache {
            // Only a narrow optical edge is sampled twice; the main translucent pane
            // keeps the original shared, half-resolution blur. No per-card blur pass.
            val inset = 4.5.dp.toPx().coerceAtMost(size.minDimension / 5f)
            val interior = if (size.width > inset * 2f && size.height > inset * 2f) {
                val innerSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                Path().apply {
                    val outline = Path().apply {
                        addOutline(shape.createOutline(innerSize, layoutDirection, this@drawWithCache))
                    }
                    addPath(outline, Offset(inset, inset))
                }
            } else null
            onDrawWithContent {
            if (placement.x.isFinite() && backdrop.placement.x.isFinite()) {
                val bg = backdrop.coordinates
                val panel = coordinates
                val src = backdrop.sharp.size
                val low = backdrop.frosted.size
                if (bg != null && panel != null && bg.isAttached && panel.isAttached &&
                    !backdrop.frosted.isReleased && src.width > 0 && src.height > 0 && low.width > 0 && low.height > 0
                ) {
                    val probe = 32f
                    val transform = runCatching {
                        dashboardTileSample(
                            bg.localPositionOf(panel, Offset.Zero),
                            bg.localPositionOf(panel, Offset(probe, 0f)),
                            bg.localPositionOf(panel, Offset(0f, probe)), probe, 0f
                        )
                    }.getOrNull()
                    if (transform != null) {
                        val drawSample: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                            translate(transform.translateX, transform.translateY) {
                                scale(transform.scaleX * src.width / low.width,
                                    transform.scaleY * src.height / low.height, pivot = Offset.Zero) {
                                    drawLayer(backdrop.frosted)
                                }
                            }
                        }
                        drawSample()
                        // The bevel behaves like a mild convex lens: only the perimeter
                        // refracts the already-frosted image toward the middle of the pane.
                        // A second draw of the same captured texture is cheaper than an
                        // independent RuntimeShader/blur for every list row.
                        if (interior != null) clipPath(interior, ClipOp.Difference) {
                            scale(1.032f, 1.032f, pivot = center) { drawSample() }
                        }
                    }
                }
            }
            drawContent()
            }
        })
}

/** Thin, directional optical contour, independent of text/layout and the sampled image. */
@Composable
private fun SecondaryBevel(shape: Shape, light: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.drawWithCache {
        val rim = 1.8.dp.toPx().coerceAtMost(size.minDimension / 6f)
        val innerSize = Size((size.width - rim * 2f).coerceAtLeast(0.1f),
            (size.height - rim * 2f).coerceAtLeast(0.1f))
        val contour = Path().apply {
            val p = Path().apply { addOutline(shape.createOutline(innerSize, layoutDirection, this@drawWithCache)) }
            addPath(p, Offset(rim, rim))
        }
        val sheen = Brush.linearGradient(
            0f to Color.White.copy(alpha = if (light) 0.74f else 0.29f),
            0.26f to Color.White.copy(alpha = if (light) 0.34f else 0.16f),
            0.56f to Color.Transparent,
            1f to Color.Black.copy(alpha = if (light) 0.17f else 0.34f),
            start = Offset(0f, 0f),
            end = Offset(size.width * 0.60f, size.height)
        )
        onDrawBehind {
            drawPath(contour, brush = sheen, style = Stroke(width = 0.85.dp.toPx()))
        }
    })
}

/**
 * Wide satin glass surface, intentionally subtler and more legible than the dashboard
 * squares. Nested surfaces never sample the backdrop again. Without Android 12+
 * RenderEffect / with SurfaceView video it falls back to a denser matte tint.
 */
@Composable
internal fun SecondaryGlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    accent: Color? = null,
    frosted: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.45f
    val depth = LocalSecondaryGlassDepth.current
    val backdrop = LocalSecondaryBackdrop.current.takeIf { frosted && depth == 0 }
    val neutral = if (light) LightGlassMatte else Color(0xFF17242C)
    val color = lerp(neutral, accent ?: palette.primary, if (accent != null) 0.075f else 0.042f)
    val opacity = when {
        depth > 0 -> if (light) 0.28f else 0.50f
        backdrop != null -> if (light) LIGHT_SECONDARY_GLASS_ALPHA else 0.68f
        else -> if (light) LIGHT_GLASS_FALLBACK_ALPHA else 0.91f
    }
    val edge = Brush.linearGradient(
        if (accent == null && palette.extraColors.isNotEmpty())
            listOf(Color.White.copy(alpha = if (light) 0.72f else 0.21f)) +
                palette.colors.map { it.copy(alpha = if (light) 0.36f else 0.40f) } +
                Color.Black.copy(alpha = if (light) 0.17f else 0.38f)
        else listOf(
            Color.White.copy(alpha = if (light) 0.72f else 0.21f),
            (accent ?: lerp(color, palette.primary, 0.20f)).copy(alpha = if (accent != null) 0.43f else 0.28f),
            Color.Black.copy(alpha = if (light) 0.17f else 0.38f)
        )
    )

    val cardModifier = if (depth == 0) modifier.cardEdgeErosion() else modifier
    Box(cardModifier.clip(shape).border(BorderStroke(1.dp, edge), shape)) {
        if (backdrop != null) SecondaryFrostSample(backdrop, shape, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(color.copy(alpha = opacity)))
        Box(Modifier.matchParentSize().background(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (light) 0.07f else 0.045f),
                0.32f to Color.Transparent,
                1f to Color.Black.copy(alpha = if (light) 0.015f else 0.065f)
            )
        ))
        SecondaryBevel(shape, light, Modifier.matchParentSize())
        CompositionLocalProvider(
            LocalSecondaryGlassDepth provides (depth + 1),
            LocalContentColor provides if (light) LightGlassInk else Color(0xFFE9F0F4)
        ) { content() }
    }
}

@Composable
internal fun SecondaryGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    accent: Color? = null,
    frosted: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    SecondaryGlassPanel(modifier, shape, accent, frosted) {
        Column(Modifier.fillMaxWidth(), content = content)
    }
}

/** One shared half-size render target reduces the pixel area to roughly one quarter. */
internal fun secondaryRasterSize(source: IntSize): IntSize = IntSize(
    ceil(source.width.coerceAtLeast(1) * 0.5f).toInt(),
    ceil(source.height.coerceAtLeast(1) * 0.5f).toInt()
)

/** Keep the semantic hue, but move it toward readable ink for the actual surface. */
internal fun secondaryBadgeInk(tone: Color, lightSurface: Boolean): Color {
    if (lightSurface) return themeAccentForSurface(tone, false)
    var ink = tone.copy(alpha = 1f)
    val target = Color(0xFFF1F6F8)
    repeat(10) {
        if (ink.luminance() >= 0.44f) return ink
        ink = lerp(ink, target, 0.20f)
    }
    return ink
}

/** Compact semantic label, not a clickable control or full-size decorative tile. */
@Composable
internal fun SecondaryStatusChip(
    text: String,
    color: Color = MaterialTheme.colorScheme.secondary,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.45f
    val scheme = MaterialTheme.colorScheme
    val palette = LocalAppPalette.current
    val tint = when (color) {
        scheme.primary -> palette.primary
        scheme.secondary -> palette.secondary
        else -> color
    }
    val ink = if (light) secondaryBadgeInk(tint, true) else secondaryBadgeInk(color, false)
    Surface(
        modifier = modifier,
        color = if (light) lightAccentTint(tint, 0.24f).copy(alpha = 0.60f) else ink.copy(alpha = 0.15f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(0.7.dp, ink.copy(alpha = 0.26f)),
        contentColor = ink
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(text, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = ink)
        }
    }
}

/** Local light-mode readability without hiding any other part of the selected wallpaper. */
@Composable
internal fun Modifier.lightForegroundPlate(contentPadding: Dp = 0.dp, shape: Shape = RoundedCornerShape(14.dp)): Modifier {
    val colors = MaterialTheme.colorScheme
    return if (colors.surface.luminance() > 0.45f && LocalSecondaryGlassDepth.current == 0) {
        this.background(colors.surface.copy(alpha = 0.92f), shape).padding(contentPadding)
    } else this
}

/** Crisp readable headings with a restrained colored notch and a recessed shadow edge. */
@Composable
internal fun SecondarySectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    subtitle: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.45f
    Row(modifier.fillMaxWidth().lightForegroundPlate(7.dp).padding(top = 8.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(if (subtitle == null) 18.dp else 30.dp)
            .clip(RoundedCornerShape(2.dp)).background(accent.copy(alpha = 0.82f)))
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                shadow = Shadow(if (isLight) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.75f),
                    Offset(0f, 1.2f), 1.3f)
            ), color = if (isLight) Color(0xFF26323A) else Color(0xFFE8F0F5))
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall,
                color = glassSecondaryInk(0.72f))
        }
        Spacer(Modifier.width(8.dp))
        HorizontalDivider(Modifier.width(28.dp), color = accent.copy(alpha = 0.27f))
    }
}

@Composable
internal fun SecondaryFieldColors(): TextFieldColors {
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.45f
    val tint = scheme.surface.copy(alpha = if (light) 0.94f else 0.65f)
    val activeInk = if (light) lightControlAccent(LocalAppPalette.current.primary) else scheme.primary
    return OutlinedTextFieldDefaults.colors(
        focusedTextColor = scheme.onSurface,
        unfocusedTextColor = scheme.onSurface,
        focusedContainerColor = tint,
        unfocusedContainerColor = tint,
        focusedBorderColor = activeInk.copy(alpha = 0.8f),
        unfocusedBorderColor = scheme.onSurface.copy(alpha = 0.23f),
        cursorColor = activeInk,
        focusedLabelColor = activeInk,
        unfocusedLabelColor = scheme.onSurface.copy(alpha = 0.72f),
        focusedPlaceholderColor = scheme.onSurface.copy(alpha = 0.62f),
        unfocusedPlaceholderColor = scheme.onSurface.copy(alpha = 0.62f),
        focusedLeadingIconColor = activeInk,
        unfocusedLeadingIconColor = scheme.onSurface.copy(alpha = 0.72f),
        focusedTrailingIconColor = activeInk,
        unfocusedTrailingIconColor = scheme.onSurface.copy(alpha = 0.72f)
    )
}

/** Keep the same generous side inset and matching gap between major glass surfaces. */
internal val SecondaryWideInset = 16.dp
internal val SecondaryMediumInset = 14.dp
internal val SecondaryCompactInset = 12.dp
internal val SecondaryMajorGap = SecondaryWideInset

/** The toolbar owns the first vertical gap; scroll content starts at zero extra top padding. */
internal fun secondaryListPadding(inset: Dp = SecondaryWideInset): PaddingValues =
    PaddingValues(start = inset, end = inset, top = 0.dp, bottom = inset)

/**
 * The secondary app bar floats on the same matte glass as the content cards.
 * Its outer padding handles safe system areas once and guarantees the same vertical
 * gap as the current screen's horizontal inset. Dashboard and WebView use their own bars.
 */
@Composable
internal fun SecondaryFloatingTopBar(
    title: String,
    onBack: () -> Unit,
    contentInset: Dp = SecondaryWideInset,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val light = scheme.surface.luminance() > 0.45f
    Box(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = contentInset, end = contentInset, top = contentInset, bottom = contentInset)
    ) {
        SecondaryGlassPanel(
            modifier = Modifier.fillMaxWidth().testTag("secondary-floating-toolbar"),
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Compact arrow, but the touch target is still the full standard 48 dp.
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Surface(
                        color = scheme.onSurface.copy(alpha = 0.075f),
                        shape = CircleShape,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад",
                                modifier = Modifier.size(21.dp), tint = scheme.onSurface)
                        }
                    }
                }
                Text(
                    text = title,
                    modifier = Modifier.weight(1f).padding(start = 4.dp, end = 6.dp),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        shadow = Shadow(if (light) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.55f),
                            Offset(0f, 1f), 1.2f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = scheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}