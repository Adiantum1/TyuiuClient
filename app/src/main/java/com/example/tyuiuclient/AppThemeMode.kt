package com.example.tyuiuclient

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Stable persisted/portable IDs. The historic app appearance is the default. */
enum class AppThemeMode(val id: String, val label: String) {
    LIGHT("light", "Светлая"), DARK("dark", "Тёмная"), SYSTEM("system", "Системная");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> systemDark
    }

    companion object {
        fun parse(id: String?): AppThemeMode? = entries.firstOrNull { it.id == id }
        fun fromStored(id: String?): AppThemeMode = parse(id) ?: DARK
    }
}

internal data class AccentHsv(val hue: Float, val saturation: Float, val value: Float)

internal fun accentHsv(color: Color): AccentHsv {
    val r = color.red; val g = color.green; val b = color.blue
    val high = maxOf(r, g, b); val low = minOf(r, g, b)
    val delta = high - low
    val hue = when {
        delta < 0.00001f -> 0f
        high == r -> ((g - b) / delta) * 60f
        high == g -> (2f + (b - r) / delta) * 60f
        else -> (4f + (r - g) / delta) * 60f
    }.let { (it + 360f) % 360f }
    return AccentHsv(hue, if (high == 0f) 0f else delta / high, high)
}

/** Lower luminance by changing HSV VALUE, never mix the hue into gray/blue-black.
 * Small glass ink and large clock/solid-control accents use different contrast budgets. */
internal fun saturatedThemeInk(color: Color, maxLuminance: Float, minSaturation: Float = 0.78f): Color {
    val hsv = accentHsv(color)
    // Deliberately neutral user colors stay neutral; chromatic colors remain lively.
    val saturation = if (hsv.saturation < 0.12f) hsv.saturation else maxOf(hsv.saturation, minSaturation)
    var low = 0f
    var high = 1f
    repeat(20) {
        val middle = (low + high) / 2f
        if (Color.hsv(hsv.hue, saturation, middle).luminance() <= maxLuminance) low = middle else high = middle
    }
    return Color.hsv(hsv.hue, saturation, low)
}

internal fun themeAccentForSurface(color: Color, dark: Boolean): Color =
    if (dark) color else saturatedThemeInk(color, 0.012f)

/** Saturated accent for a solid or pale control (white text / pale background). */
internal fun lightControlAccent(color: Color): Color = saturatedThemeInk(color, 0.075f, 0.82f)

/** 44sp clock text can use a richer shade while keeping large-text contrast. */
internal fun lightClockAccent(color: Color): Color = saturatedThemeInk(color, 0.038f, 0.88f)

/** Pale colored glass tint derived from the original accent's hue, not dark UI ink. */
internal fun lightAccentTint(color: Color, strength: Float): Color {
    val hsv = accentHsv(color)
    val saturation = if (hsv.saturation < 0.12f) hsv.saturation else maxOf(hsv.saturation, 0.74f)
    val vivid = Color.hsv(hsv.hue, saturation, 0.96f)
    return lerp(Color(0xFFF5F8FA), vivid, strength)
}

internal fun lightScheduleFilterFill(accent: Color, selected: Boolean): Color =
    if (selected) lightAccentTint(accent, 0.28f).copy(alpha = 0.90f) else Color(0xFFF0F4F7).copy(alpha = 0.78f)

internal val LightLogoutFill = Color(0xFFFFE6EA).copy(alpha = 0.88f)
internal val LightLogoutInk = Color(0xFF88142D)
internal val LightLogoutBorder = Color(0xFFC52F51)

/** Only a subtle theme treatment on wallpaper; never bleach the source before frosted capture. */
internal fun themeWallpaperVeilAlpha(dark: Boolean, bgMode: Int): Float = if (!dark && bgMode != 0) 0.12f else 0f

// Light glass lets much more of the real blurred scene show through the panel.
internal const val LIGHT_DASHBOARD_GLASS_ALPHA = 0.48f
internal const val LIGHT_CHROME_GLASS_ALPHA = 0.52f
internal const val LIGHT_SECONDARY_GLASS_ALPHA = 0.56f
internal val LightDashboardTitleInk = Color(0xFF03080D)
internal val LightGlassSubtitleInk = Color(0xFF060A0E)
internal const val LIGHT_GLASS_FALLBACK_ALPHA = 0.60f
internal val LightGlassMatte = Color(0xFFF0F4F7)
internal val LightGlassLabelWash = Color(0xFFF6F8FA)
internal val LightGlassInk = Color(0xFF071018)

@androidx.compose.runtime.Composable
internal fun glassSecondaryInk(darkAlpha: Float): Color {
    val colors = androidx.compose.material3.MaterialTheme.colorScheme
    return colors.onSurface.copy(alpha = if (colors.surface.luminance() > 0.45f) 0.90f else darkAlpha)
}