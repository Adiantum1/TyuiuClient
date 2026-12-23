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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    val solidCards = bgMode == 0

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
        4 to "Свой фон"
    )

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 0. Аватарка профиля (круглая обрезка 512x512)
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AccountAvatar(
                        accountId = activeAccountId,
                        initials = profileInitials,
                        avatarVersion = avatarVersion,
                        size = 56.dp,
                        isActive = true
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EngravedText(
                            text = "Аватарка профиля",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    avatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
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
                                    Text("Удалить")
                                }
                            }
                        }
                    }
                }
            }

            // 1. Имя для приветствия + пасхалка «Мой господин / Моя госпожа»
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EngravedText(
                        text = "Имя для приветствия",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        singleLine = true,
                        label = { Text("По умолчанию: $defaultFirstName") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    HonorificQuipBanner(input = draftName)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onSaveCustomName(draftName) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Сохранить")
                        }
                        if (customName.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    draftName = ""
                                    onSaveCustomName("")
                                }
                            ) {
                                Text("Сбросить")
                            }
                        }
                    }
                }
            }

            // 2. Быстрая смена аккаунтов
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenAccounts() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        EngravedText(
                            text = "Аккаунты",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Сохранено профилей: $savedAccountsCount • мгновенное переключение",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = "Сменить аккаунт",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 3. Учебная группа
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditGroup() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        EngravedText(
                            text = "Учебная группа",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = group.ifBlank { "Не указана" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("Изменить", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
            }

            // 4. Фон и визуальные эффекты (частицы, параллакс, фото/GIF/видео)
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EngravedText(
                        text = "Фон и эффекты",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        bgOptions.forEach { (mode, label) ->
                            FilterChip(
                                selected = bgMode == mode,
                                onClick = {
                                    if (mode == 4 && !hasCustomBg) {
                                        mediaPickerLauncher.launch(arrayOf("image/*", "video/*"))
                                    } else {
                                        onSelectBgMode(mode)
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { mediaPickerLauncher.launch(arrayOf("image/*", "video/*")) },
                            modifier = Modifier.weight(1f)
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

                    if (bgMode == 4 && hasCustomBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Плавающие точки поверх фона", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = particlesOverlayOnCustomBg,
                                onCheckedChange = onToggleParticlesOverlay
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Параллакс (гироскоп)", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Лёгкий сдвиг фона и плиток при наклоне телефона",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = parallaxEnabled,
                            onCheckedChange = onToggleParallax
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Сплеши на главном экране", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Жёлтые фразы под часами",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = splashesEnabled,
                            onCheckedChange = onToggleSplashes
                        )
                    }
                }
            }

            // 5. Динамическая палитра (Palette API + ручная настройка)
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EngravedText(
                            text = "Динамическая палитра",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(activePalette.primary)
                                    .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                            )
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(activePalette.secondary)
                                    .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Авто из фона", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Извлекать пару акцентов через Palette API",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = useAutoPalette,
                            onCheckedChange = onToggleAutoPalette
                        )
                    }

                    if (!useAutoPalette) {
                        Text(
                            text = "Основной акцент",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ColorSwatchRow(
                            selectedColor = activePalette.primary,
                            onSelect = onSelectManualPrimary
                        )

                        Text(
                            text = "Дополнительный акцент",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ColorSwatchRow(
                            selectedColor = activePalette.secondary,
                            onSelect = onSelectManualSecondary
                        )
                    }
                }
            }

            // 5.5. Иконка приложения (как в AyuGram)
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EngravedText(
                        text = "Иконка приложения",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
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
                        Row(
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
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Ярлык на рабочий стол")
                            }
                            TextButton(
                                onClick = {
                                    AppIconManager.deleteCustomIcon(context)
                                    onCustomAppIconUpdated()
                                }
                            ) {
                                Text("Удалить")
                            }
                        }
                    }
                    Text(
                        text = "5 пресетов меняют системную иконку везде без закрытия приложения. Android не даёт подменить иконку в меню приложений на произвольное фото без пересборки APK — поэтому «Своя» создаёт ярлык с вашим фото на рабочем столе и обновляет эмблему при запуске.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 6. Раскладка плиток
            GlassCard(
                shape = RoundedCornerShape(18.dp),
                solidFallback = solidCards,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EngravedText(
                        text = "Интерфейс",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = onOpenLayout,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Раскладка плиток (импорт / экспорт)")
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // 7. Выход
            Button(
                onClick = onLogout,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Выйти из аккаунта")
            }
        }
    }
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
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DynamicPaletteEngine.PRESET_SWATCHES.forEach { (_, swatch) ->
            val isSelected = swatch.toArgb() == selectedColor.toArgb()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.dp,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                        shape = CircleShape
                    )
                    .clickable { onSelect(swatch) }
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color(0xFF0A0F18),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
