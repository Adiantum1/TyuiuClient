package com.example.tyuiuclient

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

enum class AppIconVariant(
    val aliasName: String,
    val title: String,
    val previewBg: List<Color>,
    val previewFg: Color,
    val previewAccent: Color,
    val fontFamily: FontFamily = FontFamily.SansSerif
) {
    DEFAULT(
        aliasName = "LauncherDefault",
        title = "Стандартная",
        previewBg = listOf(Color(0xFF1E3A5F), Color(0xFF0F172A)),
        previewFg = Color.White,
        previewAccent = Color(0xFF38BDF8)
    ),
    MINIMAL_DARK(
        aliasName = "LauncherMinimalDark",
        title = "Тёмная",
        previewBg = listOf(Color(0xFF1A1F2B), Color(0xFF0D0F14)),
        previewFg = Color(0xFFF3F4F6),
        previewAccent = Color(0xFF6B7280)
    ),
    NEON_CYBER(
        aliasName = "LauncherNeonCyber",
        title = "Киберпанк",
        previewBg = listOf(Color(0xFF090D1F), Color(0xFF1B0C36)),
        previewFg = Color(0xFF00F0FF),
        previewAccent = Color(0xFFFF2A85)
    ),
    RETRO_PIXEL(
        aliasName = "LauncherRetroPixel",
        title = "Ретро 8-bit",
        previewBg = listOf(Color(0xFF101820), Color(0xFF0B221C)),
        previewFg = Color(0xFF34D399),
        previewAccent = Color(0xFFFDE047),
        fontFamily = FontFamily.Monospace
    ),
    AURORA_GRADIENT(
        aliasName = "LauncherAurora",
        title = "Аврора",
        previewBg = listOf(Color(0xFF0D9488), Color(0xFF4F46E5), Color(0xFF7C3AED)),
        previewFg = Color.White,
        previewAccent = Color(0xFF99F6E4)
    );

    companion object {
        fun fromName(name: String?): AppIconVariant =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

object AppIconManager {

    fun customIconFile(context: Context): File = File(context.filesDir, "custom_app_icon.png")

    fun hasCustomIcon(context: Context): Boolean {
        val f = customIconFile(context)
        return f.exists() && f.length() > 0L
    }

    fun deleteCustomIcon(context: Context) {
        runCatching { customIconFile(context).delete() }
    }

    /**
     * Switches the launcher activity-alias using PackageManager.DONT_KILL_APP
     * so the app does not immediately close on the user.
     */
    fun applyAppIcon(context: Context, variant: AppIconVariant) {
        val pm = context.packageManager
        val pkg = context.packageName

        val targetComponent = ComponentName(pkg, "$pkg.${variant.aliasName}")
        pm.setComponentEnabledSetting(
            targetComponent,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )

        for (other in AppIconVariant.entries) {
            if (other == variant) continue
            val comp = ComponentName(pkg, "$pkg.${other.aliasName}")
            pm.setComponentEnabledSetting(
                comp,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    /**
     * Pins a home-screen shortcut with the user's custom cropped photo via ShortcutManagerCompat.
     * Returns true if the system accepted the pin request.
     */
    fun pinCustomIconShortcut(context: Context): Boolean {
        val file = customIconFile(context)
        if (!file.exists() || file.length() == 0L) return false
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false

        val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return false
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val appLabel = context.getString(R.string.app_name)
        val shortcut = ShortcutInfoCompat.Builder(context, "tyuiu_custom_icon_${System.currentTimeMillis()}")
            .setShortLabel(appLabel)
            .setLongLabel(appLabel)
            .setIcon(IconCompat.createWithAdaptiveBitmap(bitmap))
            .setIntent(launchIntent)
            .build()

        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}

@Composable
fun AppIconSelectorRow(
    selectedVariant: AppIconVariant,
    customIconVersion: Long,
    onSelectPreset: (AppIconVariant) -> Unit,
    onPickCustomIcon: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalAppPalette.current
    val customFile = remember(customIconVersion) { AppIconManager.customIconFile(context) }
    val hasCustom = remember(customFile, customIconVersion) {
        customFile.exists() && customFile.length() > 0L
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Custom photo icon tile ("Своя")
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .width(72.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { onPickCustomIcon() }
                .padding(vertical = 4.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                palette.primary.copy(alpha = 0.25f),
                                palette.secondary.copy(alpha = 0.25f)
                            )
                        )
                    )
                    .border(
                        width = if (hasCustom) 2.5.dp else 1.5.dp,
                        color = if (hasCustom) palette.secondary else palette.primary.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp)
                    )
            ) {
                if (hasCustom) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(customFile)
                            .memoryCacheKey("custom_app_icon_$customIconVersion")
                            .diskCacheKey("custom_app_icon_$customIconVersion")
                            .crossfade(true)
                            .build(),
                        contentDescription = "Своя иконка",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(palette.secondary)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Выбрать свою иконку",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Text(
                text = "Своя",
                style = MaterialTheme.typography.labelSmall,
                color = if (hasCustom) palette.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (hasCustom) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        // 5 built-in adaptive presets
        AppIconVariant.entries.forEach { variant ->
            val isSelected = variant == selectedVariant
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .width(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectPreset(variant) }
                    .padding(vertical = 4.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(variant.previewBg))
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) palette.primary else variant.previewAccent.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(16.dp)
                        )
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .border(
                                width = 1.5.dp,
                                color = variant.previewAccent.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(10.dp)
                            )
                    ) {
                        Text(
                            text = "T",
                            color = variant.previewFg,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = variant.fontFamily
                        )
                    }

                    if (isSelected) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(palette.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color(0xFF0A0F18),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                Text(
                    text = variant.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) palette.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
