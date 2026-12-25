package com.example.tyuiuclient

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Frosted glassmorphism card/tile with semi-transparent multi-stop specular sheen,
 * dynamic-palette edge glow, API 31+ frosted underlay blur, and graceful fallback on API 26-30.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    solidFallback: Boolean = false,
    tintAlpha: Float = 0.62f,
    blurRadius: Dp = 14.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.45f
    val baseSurface = if (light) {
        if (solidFallback) Color(0xFFE5EDF2) else Color(0xFFF0F5F8).copy(alpha = tintAlpha.coerceAtLeast(0.86f))
    } else if (solidFallback) TechColors.SurfaceSolid else Color(0xFF101622).copy(alpha = tintAlpha)

    val glassGradient = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (solidFallback) 0.06f else 0.14f),
            palette.primary.copy(alpha = if (solidFallback) 0.04f else 0.08f),
            (if (light) Color(0xFF8398A7) else Color(0xFF0A0F17)).copy(alpha = if (light) 0.06f else if (solidFallback) 0.10f else 0.28f)
        ),
        start = Offset(0f, 0f),
        end = Offset(600f, 600f)
    )

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            palette.primary.copy(alpha = 0.50f),
            Color.White.copy(alpha = 0.20f),
            palette.secondary.copy(alpha = 0.32f)
        )
    )

    Box(
        modifier = modifier
            .clip(shape)
            .border(BorderStroke(1.dp, borderBrush), shape)
    ) {
        // Frosted glass backdrop layer (blurred independently so foreground text stays razor-sharp)
        val frostedModifier = if (!solidFallback && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier
                .matchParentSize()
                .background(baseSurface)
                .blur(radius = blurRadius, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                .background(glassGradient)
        } else {
            Modifier
                .matchParentSize()
                .background(baseSurface)
                .background(glassGradient)
        }
        Box(modifier = frostedModifier)

        // Subtle inner top specular highlight line
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (solidFallback) 0.04f else 0.10f),
                        0.16f to Color.Transparent,
                        1f to Color.Black.copy(alpha = if (light) 0.035f else 0.16f)
                    )
                )
        )

        content()
    }
}

/**
 * High-legibility engraved / debossed ("гравировка / вдавленность") text:
 * - Upper-left recessed dark shadow simulates depth carved into frosted glass.
 * - Lower-right light bevel highlight simulates ambient rim light.
 * - Crisp high-contrast ink foreground ensures readability over any background.
 */
@Composable
fun EngravedText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val resolvedStyle = if (fontWeight != null) style.copy(fontWeight = fontWeight) else style
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.45f

    Box(modifier = modifier) {
        // 1. Lower-right specular bevel highlight
        Text(
            text = text,
            style = resolvedStyle,
            color = Color.White.copy(alpha = if (light) 0.48f else 0.18f),
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = Modifier.offset(x = 0.55.dp, y = 0.65.dp)
        )
        // 2. Upper-left dark recessed shadow
        Text(
            text = text,
            style = resolvedStyle,
            color = Color.Black.copy(alpha = if (light) 0.19f else 0.72f),
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            modifier = Modifier.offset(x = (-0.55).dp, y = (-0.65).dp)
        )
        // 3. Crisp engraved foreground layer
        Text(
            text = text,
            style = resolvedStyle,
            color = color.copy(alpha = 0.98f),
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow
        )
    }
}
