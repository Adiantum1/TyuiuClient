package com.example.tyuiuclient

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class AppAccentPalette(
    val primary: Color = TechColors.AccentCyan,
    val secondary: Color = TechColors.AccentPurple,
    val extraColors: List<Color> = emptyList(),
    val manual: Boolean = false
) {
    val colors: List<Color> get() = listOf(primary, secondary) + extraColors
}

val LocalAppPalette = compositionLocalOf { AppAccentPalette() }

object DynamicPaletteEngine {

    val PRESET_SWATCHES: List<Pair<String, Color>> = listOf(
        "Неон-циан" to Color(0xFF38BDF8),
        "Фиолет" to Color(0xFFA855F7),
        "Изумруд" to Color(0xFF10B981),
        "Коралл" to Color(0xFFFB7185),
        "Янтарь" to Color(0xFFF59E0B),
        "Индиго" to Color(0xFF6366F1),
        "Мята" to Color(0xFF2DD4BF),
        "Малина" to Color(0xFFEC4899),
        "Лайм" to Color(0xFF84CC16),
        "Ледяной" to Color(0xFF93C5FD)
    )

    fun defaultForBgMode(bgMode: Int): AppAccentPalette = when (bgMode) {
        0 -> AppAccentPalette(Color(0xFF38BDF8), Color(0xFF818CF8))
        1 -> AppAccentPalette(Color(0xFF38BDF8), Color(0xFFA855F7))
        2 -> AppAccentPalette(Color(0xFF2DD4BF), Color(0xFF60A5FA))
        3 -> AppAccentPalette(Color(0xFF34D399), Color(0xFFFDE047))
        5 -> AppAccentPalette(Color(0xFF2DD4BF), Color(0xFFA855F7))
        6 -> AppAccentPalette(Color(0xFF60A5FA), Color(0xFFC084FC))
        7 -> AppAccentPalette(Color(0xFF10B981), Color(0xFF38BDF8))
        LAVA_LAMP_BG_MODE -> AppAccentPalette(Color(0xFFFB7185), Color(0xFFF59E0B))
        MOLTEN_LAVA_BG_MODE -> AppAccentPalette(Color(0xFFFF6519), Color(0xFF376DD0))
        else -> AppAccentPalette(Color(0xFF38BDF8), Color(0xFFA855F7))
    }

    /**
     * Extracts a pair of readable accent colors from a photo, GIF, or video URI via AndroidX Palette API.
     */
    suspend fun extractFromMedia(
        context: Context,
        uriString: String,
        type: CustomBgType
    ): AppAccentPalette? = withContext(Dispatchers.IO) {
        if (uriString.isBlank() || type == CustomBgType.NONE) return@withContext null
        val bitmap = when (type) {
            CustomBgType.VIDEO -> decodeVideoFrame(context, uriString)
            CustomBgType.PHOTO, CustomBgType.GIF -> decodeSampledBitmap(context, uriString)
            CustomBgType.NONE -> null
        } ?: return@withContext null

        try {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val primaryRaw = palette.vibrantSwatch?.rgb
                ?: palette.lightVibrantSwatch?.rgb
                ?: palette.dominantSwatch?.rgb
                ?: TechColors.AccentCyan.toArgb()

            val secondaryRaw = listOfNotNull(
                palette.lightMutedSwatch?.rgb,
                palette.mutedSwatch?.rgb,
                palette.darkVibrantSwatch?.rgb,
                palette.lightVibrantSwatch?.rgb
            ).firstOrNull { candidate ->
                colorDistance(candidate, primaryRaw) > 60f
            } ?: shiftHue(primaryRaw, 55f)

            AppAccentPalette(
                primary = ensureReadableAccent(Color(primaryRaw)),
                secondary = ensureReadableAccent(Color(secondaryRaw))
            )
        } catch (_: Throwable) {
            null
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun decodeSampledBitmap(context: Context, uriString: String): Bitmap? {
        return runCatching {
            val uri = Uri.parse(uriString)
            fun openStream() = if (uri.scheme == "file") {
                File(uri.path.orEmpty()).inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) }

            var sampleSize = 1
            val maxDim = 256
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            openStream()?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        }.getOrNull()
    }

    private fun decodeVideoFrame(context: Context, uriString: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "file") {
                retriever.setDataSource(uri.path.orEmpty())
            } else {
                retriever.setDataSource(context, uri)
            }
            val raw = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val scaled = Bitmap.createScaledBitmap(raw, 192, 192, true)
            if (scaled !== raw && !raw.isRecycled) raw.recycle()
            scaled
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Boosts luminance and saturation so accents remain crisp and legible on dark glass surfaces.
     */
    fun ensureReadableAccent(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = hsl[1].coerceIn(0.45f, 0.92f)
        hsl[2] = hsl[2].coerceIn(0.56f, 0.78f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private fun shiftHue(argb: Int, deltaDeg: Float): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        hsl[0] = (hsl[0] + deltaDeg) % 360f
        return ColorUtils.HSLToColor(hsl)
    }

    private fun colorDistance(c1: Int, c2: Int): Float {
        val dr = android.graphics.Color.red(c1) - android.graphics.Color.red(c2)
        val dg = android.graphics.Color.green(c1) - android.graphics.Color.green(c2)
        val db = android.graphics.Color.blue(c1) - android.graphics.Color.blue(c2)
        return kotlin.math.sqrt((dr * dr + dg * dg + db * db).toFloat())
    }
}
