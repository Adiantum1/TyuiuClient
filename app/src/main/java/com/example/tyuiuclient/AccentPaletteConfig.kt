package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import java.util.Locale

enum class AccentHarmony { MANUAL, MONO, CONTRAST, TRIAD, TETRAD }

data class AccentPaletteConfig(
    val colors: List<Int>,
    val mode: AccentHarmony = AccentHarmony.MANUAL,
    val angle: Float = 60f
) {
    init {
        require(colors.size in 2..6 && colors.all { (it ushr 24) == 255 })
        require(angle.isFinite() && angle in 15f..90f)
        require(when (mode) {
            AccentHarmony.CONTRAST -> colors.size == 2
            AccentHarmony.TRIAD -> colors.size == 3
            AccentHarmony.TETRAD -> colors.size == 4
            else -> true
        })
    }

    fun toPalette(): AppAccentPalette = AppAccentPalette(
        Color(colors[0]), Color(colors[1]), colors.drop(2).map { Color(it) }, manual = true
    )
}

fun parseAccentHex(text: String): Int? {
    val value = text.trim()
    if (!Regex("#?[0-9A-Fa-f]{6}").matches(value)) return null
    return (value.removePrefix("#").toLong(16) or 0xFF000000L).toInt()
}

fun formatAccentHex(color: Int): String =
    String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)

fun generateAccentHarmony(base: Int, mode: AccentHarmony, count: Int, angle: Float): List<Int> {
    require(base ushr 24 == 255 && count in 2..6 && angle.isFinite() && angle in 15f..90f)
    val hsv = accentHsv(Color(base))
    fun at(delta: Float, saturation: Float = hsv.saturation, value: Float = hsv.value): Int =
        Color.hsv((hsv.hue + delta + 360f) % 360f, saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f)).toArgb()
    return when (mode) {
        AccentHarmony.MANUAL -> listOf(base) + List(count - 1) { at(360f * (it + 1) / count) }
        AccentHarmony.MONO -> listOf(base) + List(count - 1) {
            val t = (it + 1f) / (count - 1f)
            if (hsv.value < 0.55f) at(0f, hsv.saturation, hsv.value + (1f - hsv.value) * t * 0.85f)
            else at(0f, hsv.saturation * (1f - 0.35f * t), hsv.value * (1f - 0.72f * t))
        }
        AccentHarmony.CONTRAST -> listOf(base, at(180f))
        AccentHarmony.TRIAD -> listOf(base, at(120f), at(240f))
        AccentHarmony.TETRAD -> listOf(base, at(angle), at(180f), at(180f + angle))
    }
}
/** Ink on dark surfaces stays readable even when a user enters black or a very dark color.
 * The supplied raw swatch remains unchanged for wallpaper and export. */
internal fun darkManualPaletteInk(raw: Color): Color {
    if (raw.luminance() >= 0.23f) return raw
    val hsv = accentHsv(raw)
    var low = hsv.value
    var high = 1f
    // Pure blue may need a little white to reach the contrast threshold at full value.
    val maxColor = Color.hsv(hsv.hue, hsv.saturation, 1f)
    if (maxColor.luminance() < 0.23f) {
        low = 0f
        var maxSat = hsv.saturation
        repeat(20) {
            val m = (low + maxSat) / 2f
            if (Color.hsv(hsv.hue, m, 1f).luminance() >= 0.23f) low = m else maxSat = m
        }
        return Color.hsv(hsv.hue, low, 1f)
    }
    repeat(20) {
        val m = (low + high) / 2f
        if (Color.hsv(hsv.hue, hsv.saturation, m).luminance() < 0.23f) low = m else high = m
    }
    return Color.hsv(hsv.hue, hsv.saturation, high)
}