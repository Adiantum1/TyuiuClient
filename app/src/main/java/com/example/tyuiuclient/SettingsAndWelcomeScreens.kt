package com.example.tyuiuclient

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.ExitToApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

fun resolveGreetingName(customName: String, fullName: String): String {
    if (customName.isNotBlank()) return customName.trim()
    val parts = fullName.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> parts[1] // "Киргинцев Александр Максимович" -> "Александр"
        parts.size == 1 -> parts[0]
        else -> "студент"
    }
}

private data class GreetingFontStyle(
    val fontFamily: FontFamily,
    val fontWeight: FontWeight,
    val fontStyle: FontStyle = FontStyle.Normal,
    val letterSpacingSp: Float = 0.5f
)

private val GREETING_FONTS = listOf(
    GreetingFontStyle(FontFamily.Serif, FontWeight.Bold, FontStyle.Italic, 1.2f),
    GreetingFontStyle(FontFamily.SansSerif, FontWeight.ExtraBold, FontStyle.Normal, 2.0f),
    GreetingFontStyle(FontFamily.Monospace, FontWeight.Bold, FontStyle.Normal, 1.5f),
    GreetingFontStyle(FontFamily.Cursive, FontWeight.Bold, FontStyle.Normal, 1.0f),
    GreetingFontStyle(FontFamily.Serif, FontWeight.Light, FontStyle.Normal, 3.0f),
    GreetingFontStyle(FontFamily.SansSerif, FontWeight.Thin, FontStyle.Italic, 2.5f),
    GreetingFontStyle(FontFamily.Monospace, FontWeight.Medium, FontStyle.Italic, 0.8f)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(
    displayName: String,
    group: String,
    onContinue: () -> Unit
) {
    val palette = LocalAppPalette.current
    val greetingFont = remember { GREETING_FONTS.random() }

    // Keep the greeting stable while background account data is refreshed.
    val nameWords = remember {
        displayName.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }.ifEmpty { listOf("студент") }
    }

    val headerAlpha = remember { Animatable(0f) }
    val groupAlpha = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }
    val wordProgressList = remember { nameWords.map { Animatable(0f) } }

    val randomEdge = remember { Random.nextInt(4) } // 0=слева, 1=справа, 2=сверху, 3=снизу
    var isExiting by remember { mutableStateOf(false) }
    var tapOffset by remember { mutableStateOf<Offset?>(null) }

    // Decelerate curve: fast launch from bottom, smooth graceful stop
    val wordEaseOut = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }

    LaunchedEffect(Unit) {
        headerAlpha.animateTo(1f, animationSpec = tween(durationMillis = 480))
        // Launch word-by-word rising animation staggered from bottom
        wordProgressList.forEachIndexed { idx, anim ->
            launch {
                delay(idx * 150L)
                anim.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 720, easing = wordEaseOut)
                )
            }
        }
        delay(nameWords.size * 150L + 380L)
        groupAlpha.animateTo(1f, animationSpec = tween(durationMillis = 420))
        delay(2300L)
        if (!isExiting) {
            isExiting = true
        }
    }

    LaunchedEffect(isExiting) {
        if (isExiting) {
            exitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = if (tapOffset != null) 650 else 850,
                    easing = FastOutSlowInEasing
                )
            )
            onContinue()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val p = exitProgress.value
                if (p > 0f) {
                    val tap = tapOffset
                    if (tap != null) {
                        val maxR = hypot(
                            max(tap.x, size.width - tap.x),
                            max(tap.y, size.height - tap.y)
                        )
                        val feather = maxR * 0.35f
                        val outerR = p * (maxR + feather)
                        val innerR = (outerR - feather).coerceAtLeast(0f)
                        if (outerR > 1f) {
                            val innerStop = (innerR / outerR).coerceIn(0f, 0.999f)
                            drawRect(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        innerStop to Color.Black,
                                        1f to Color.Transparent
                                    ),
                                    center = tap,
                                    radius = outerR
                                ),
                                blendMode = BlendMode.DstOut
                            )
                        }
                    } else {
                        val featherX = size.width * 0.4f
                        val featherY = size.height * 0.4f
                        val leadX = p * (size.width + featherX)
                        val trailX = leadX - featherX
                        val leadY = p * (size.height + featherY)
                        val trailY = leadY - featherY

                        val (start, end) = when (randomEdge) {
                            0 -> Offset(trailX, 0f) to Offset(leadX, 0f)
                            1 -> Offset(size.width - trailX, 0f) to Offset(size.width - leadX, 0f)
                            2 -> Offset(0f, trailY) to Offset(0f, leadY)
                            else -> Offset(0f, size.height - trailY) to Offset(0f, size.height - leadY)
                        }

                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                start = start,
                                end = end
                            ),
                            blendMode = BlendMode.DstOut
                        )
                    }
                }
            }
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0E16),
                        Color(0xFF0F1726),
                        Color(0xFF080B10)
                    )
                )
            )
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (!isExiting) {
                        tapOffset = offset
                        isExiting = true
                    }
                }
            }
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Здравствуй,",
                fontFamily = greetingFont.fontFamily,
                fontWeight = greetingFont.fontWeight,
                fontStyle = greetingFont.fontStyle,
                letterSpacing = greetingFont.letterSpacingSp.sp,
                fontSize = 36.sp,
                color = Color.White.copy(alpha = 0.94f),
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(headerAlpha.value)
            )

            // Word-by-word rising name with smooth deceleration
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                nameWords.forEachIndexed { idx, word ->
                    val progress = wordProgressList[idx].value
                    Text(
                        text = word,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = palette.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.graphicsLayer {
                            alpha = progress.coerceIn(0f, 1f)
                            translationY = (1f - progress) * 140f
                            scaleX = 0.92f + 0.08f * progress
                            scaleY = 0.92f + 0.08f * progress
                        }
                    )
                }
            }

            if (group.isNotBlank()) {
                Text(
                    text = group,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.secondary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.alpha(groupAlpha.value)
                )
            }

            Spacer(Modifier.height(20.dp))
            Text(
                text = "Нажмите, чтобы продолжить",
                style = MaterialTheme.typography.labelMedium,
                color = TechColors.TextSecondary,
                modifier = Modifier.alpha(groupAlpha.value * 0.85f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    activeAccountId: String,
    fullName: String,
    customName: String,
    group: String,
    avatarVersion: Long,
    appIconVariant: AppIconVariant,
    customAppIconVersion: Long,
    bgMode: Int,
    customBgType: CustomBgType,
    hasCustomBg: Boolean,
    particlesOverlayOnCustomBg: Boolean,
    parallaxEnabled: Boolean,
    splashesEnabled: Boolean,
    useAutoPalette: Boolean,
    activePalette: AppAccentPalette,
    savedAccountsCount: Int,
    onBack: () -> Unit,
    onSaveCustomName: (String) -> Unit,
    onAvatarUpdated: () -> Unit,
    onSelectAppIcon: (AppIconVariant) -> Unit,
    onCustomAppIconUpdated: () -> Unit,
    onEditGroup: () -> Unit,
    onSelectBgMode: (Int) -> Unit,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onExportTreeGenome: () -> ByteArray,
    onResetTreeSimulation: () -> Boolean,
    onPickCustomBgUri: (Uri) -> Unit,
    onClearCustomBg: () -> Unit,
    onToggleParticlesOverlay: (Boolean) -> Unit,
    onToggleParallax: (Boolean) -> Unit,
    onToggleSplashes: (Boolean) -> Unit,
    onToggleAutoPalette: (Boolean) -> Unit,
    onSelectManualPrimary: (Color) -> Unit,
    onSelectManualSecondary: (Color) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenLayout: () -> Unit,
    onLogout: () -> Unit
) {
    var draftName by remember(customName) { mutableStateOf(customName) }
    val defaultFirstName = remember(fullName) { resolveGreetingName("", fullName) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onPickCustomBgUri(uri)
        }
    }

    val context = LocalContext.current
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    val hasAvatar = remember(activeAccountId, avatarVersion) {
        AvatarManager.hasAvatar(context, activeAccountId)
    }
    val profileInitials = remember(customName, fullName) {
        val label = customName.ifBlank { fullName.ifBlank { "Студент" } }
        val parts = label.trim().split(Regex("""\s+""")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "Т"
        }
    }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCropUri = uri
        }
    }

    if (pendingCropUri != null) {
        AvatarCropDialog(
            imageUri = pendingCropUri!!,
            accountId = activeAccountId,
            onDismiss = { pendingCropUri = null },
            onSaved = {
                pendingCropUri = null
                onAvatarUpdated()
            }
        )
    }

    var pendingCustomIconUri by remember { mutableStateOf<Uri?>(null) }
    val hasCustomAppIcon = remember(customAppIconVersion) {
        AppIconManager.hasCustomIcon(context)
    }
    val customIconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingCustomIconUri = uri
        }
    }

    if (pendingCustomIconUri != null) {
        AvatarCropDialog(
            imageUri = pendingCustomIconUri!!,
            accountId = activeAccountId,
            title = "Своя иконка приложения",
            targetFile = AppIconManager.customIconFile(context),
            usePng = true,
            onDismiss = { pendingCustomIconUri = null },
            onSaved = {
                pendingCustomIconUri = null
                onCustomAppIconUpdated()
                val pinned = AppIconManager.pinCustomIconShortcut(context)
                val msg = if (pinned) {
                    "Иконка сохранена — подтвердите добавление ярлыка на рабочий стол"
                } else {
                    "Иконка сохранена для экрана запуска (лаунчер не поддерживает авто-ярлыки)"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        )
    }

    val bgOptions = listOf(
        0 to "Сплошной",
        1 to "Точки",
        2 to "Фракталы",
        3 to "Деревья",
        5 to "Аврора",
        6 to "Созвездия",
        7 to "Матрица",
        LAVA_LAMP_BG_MODE to "Лавалампа",
        4 to "Свой фон"
    )
    val activeBackgroundLabel = bgOptions.firstOrNull { it.first == bgMode }?.second ?: "Фон"
    val lightSettings = MaterialTheme.colorScheme.surface.luminance() > 0.45f

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Настройки",
                contentInset = SecondaryWideInset,
                onBack = onBack,
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(start = SecondaryWideInset, end = SecondaryWideInset, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondarySectionHeading("Профиль", subtitle = "Личные данные и аккаунты")

            // Profile hero: one wide frosted surface, no nested blur for controls.
            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AccountAvatar(
                        accountId = activeAccountId,
                        initials = profileInitials,
                        avatarVersion = avatarVersion,
                        size = 58.dp,
                        isActive = true
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = fullName.ifBlank { customName.ifBlank { "Студент" } },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Аватарка профиля",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    avatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (hasAvatar) "Заменить" else "Загрузить")
                            }
                            if (hasAvatar) {
                                TextButton(
                                    onClick = {
                                        AvatarManager.deleteAvatar(context, activeAccountId)
                                        onAvatarUpdated()
                                    }
                                ) {
                                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsCardTitle("Имя для приветствия")
                    SettingsGreetingField(draftName, { draftName = it }, defaultFirstName)
                    HonorificQuipBanner(input = draftName)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSaveCustomName(draftName) },
                            colors = if (lightSettings) ButtonDefaults.buttonColors(containerColor = lightControlAccent(LocalAppPalette.current.primary), contentColor = Color.White)
                                else ButtonDefaults.buttonColors(),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Сохранить")
                        }
                        if (customName.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    draftName = ""
                                    onSaveCustomName("")
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Сбросить")
                            }
                        }
                    }
                }
            }

            // Compact rows share a single matte panel instead of floating as identical tiles.
            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                SettingsActionRow(
                    title = "Аккаунты",
                    description = "Сохранено профилей: $savedAccountsCount",
                    icon = Icons.Default.SwapHoriz,
                    onClick = onOpenAccounts
                )
                SettingsDivider()
                SettingsActionRow(
                    title = "Учебная группа",
                    description = group.ifBlank { "Не указана" },
                    icon = Icons.Outlined.School,
                    onClick = onEditGroup
                )
            }

            Spacer(Modifier.height(2.dp))
            SecondarySectionHeading("Внешний вид", subtitle = "Фон, цвета и оформление")

            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsCardTitle("Тема")
                    Text("Оформление приложения", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ThemeModeSelector(themeMode, onThemeModeChange)
                }
            }
            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            SettingsCardTitle("Фон и эффекты")
                            Text(
                                "Встроенные и свои фоны",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        SecondaryStatusChip(text = activeBackgroundLabel)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        bgOptions.forEach { (mode, label) ->
                            val isSelected = bgMode == mode
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (mode == 4 && !hasCustomBg) {
                                        mediaPickerLauncher.launch(arrayOf("image/*", "video/*"))
                                    } else {
                                        onSelectBgMode(mode)
                                    }
                                },
                                label = { Text(label) },
                                leadingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color.Transparent,
                                    labelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }

                    if (bgMode == 3) {
                        TreeGenomeControls(onExportTreeGenome, onResetTreeSimulation)
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { mediaPickerLauncher.launch(arrayOf("image/*", "video/*")) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (hasCustomBg) "Сменить фон (${customBgType.name})" else "Фото / GIF / Видео"
                            )
                        }
                        if (hasCustomBg) {
                            TextButton(onClick = onClearCustomBg) {
                                Text("Убрать")
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))

                    if (bgMode == 4 && hasCustomBg) {
                        SettingsToggleRow(
                            title = "Плавающие точки поверх фона",
                            checked = particlesOverlayOnCustomBg,
                            onCheckedChange = onToggleParticlesOverlay
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                    }

                    SettingsToggleRow(
                        title = "Параллакс (гироскоп)",
                        description = "Лёгкий сдвиг фона и плиток при наклоне телефона",
                        checked = parallaxEnabled,
                        onCheckedChange = onToggleParallax
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                    SettingsToggleRow(
                        title = "Сплеши на главном экране",
                        description = "Жёлтые фразы под часами",
                        checked = splashesEnabled,
                        onCheckedChange = onToggleSplashes
                    )
                }
            }

            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            SettingsCardTitle("Динамическая палитра")
                            Text(
                                "Акцентные цвета интерфейса",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PaletteSample(activePalette.primary)
                            PaletteSample(activePalette.secondary)
                        }
                    }

                    SettingsToggleRow(
                        title = "Авто из фона",
                        description = "Извлекать пару акцентов через Palette API",
                        checked = useAutoPalette,
                        onCheckedChange = onToggleAutoPalette
                    )

                    if (!useAutoPalette) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                        Text(
                            text = "Основной акцент",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ColorSwatchRow(
                            selectedColor = activePalette.primary,
                            onSelect = onSelectManualPrimary
                        )

                        Text(
                            text = "Дополнительный акцент",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ColorSwatchRow(
                            selectedColor = activePalette.secondary,
                            onSelect = onSelectManualSecondary
                        )
                    }
                }
            }

            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsCardTitle("Иконка приложения")
                    AppIconSelectorRow(
                        selectedVariant = appIconVariant,
                        customIconVersion = customAppIconVersion,
                        onSelectPreset = onSelectAppIcon,
                        onPickCustomIcon = {
                            customIconPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    if (hasCustomAppIcon) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val pinned = AppIconManager.pinCustomIconShortcut(context)
                                    val msg = if (pinned) {
                                        "Подтвердите добавление ярлыка на рабочий стол"
                                    } else {
                                        "Текущий лаунчер не поддерживает создание ярлыков"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Ярлык на рабочий стол")
                            }
                            TextButton(
                                onClick = {
                                    AppIconManager.deleteCustomIcon(context)
                                    onCustomAppIconUpdated()
                                }
                            ) {
                                Text("Удалить", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    Text(
                        text = "5 пресетов меняют системную иконку без закрытия приложения. Своя иконка создаёт ярлык с вашим фото на рабочем столе и меняет эмблему при запуске. В меню приложений остаётся системный вариант.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
            SecondarySectionHeading("Интерфейс и данные")

            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLayout)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsRowIcon(Icons.Outlined.Save)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SettingsCardTitle("Резервная копия интерфейса")
                        Text(
                            text = "Сохранить или восстановить настройки",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SecondaryStatusChip(text = ".json")
                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(2.dp))

            OutlinedButton(
                onClick = onLogout,
                colors = if (lightSettings) ButtonDefaults.outlinedButtonColors(containerColor = LightLogoutFill, contentColor = LightLogoutInk)
                    else ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, if (lightSettings) LightLogoutBorder else MaterialTheme.colorScheme.error.copy(alpha = 0.62f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Выйти из аккаунта")
            }
        }
    }
}

@Composable
internal fun SettingsGreetingField(value: String, onChange: (String) -> Unit, defaultFirstName: String) {
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.45f
    if (light) {
        // A separate caption avoids the OutlinedTextField floating-label cutout exposing
        // the gray translucent card behind an almost white input surface.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("По умолчанию: $defaultFirstName", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
            OutlinedTextField(value = value, onValueChange = onChange, singleLine = true,
                placeholder = { Text("Имя для приветствия") }, colors = SecondaryFieldColors(),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().semantics {
                    contentDescription = "Имя для приветствия. По умолчанию: $defaultFirstName"
                })
        }
    } else {
        OutlinedTextField(value = value, onValueChange = onChange, singleLine = true,
            label = { Text("По умолчанию: $defaultFirstName") }, colors = SecondaryFieldColors(),
            shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SettingsCardTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    )
}

@Composable
private fun SettingsRowIcon(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsRowIcon(icon)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsCardTitle(title)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.Default.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    description: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

@Composable
private fun PaletteSample(color: Color) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.36f), CircleShape)
    )
}

@Composable
private fun ColorSwatchRow(
    selectedColor: Color,
    onSelect: (Color) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        DynamicPaletteEngine.PRESET_SWATCHES.forEach { (name, swatch) ->
            val isSelected = swatch.toArgb() == selectedColor.toArgb()
            val ink = if (swatch.luminance() > 0.45f) Color(0xFF101820) else Color.White
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Выбрать цвет $name") { onSelect(swatch) }
                    .semantics {
                        contentDescription = name
                        selected = isSelected
                        role = Role.RadioButton
                    }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f),
                            shape = CircleShape
                        )
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
