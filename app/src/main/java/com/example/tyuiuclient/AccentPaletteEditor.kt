package com.example.tyuiuclient

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val harmonyModes = listOf(
    AccentHarmony.MANUAL to "Ручной",
    AccentHarmony.MONO to "Моно",
    AccentHarmony.CONTRAST to "Контраст",
    AccentHarmony.TRIAD to "Триада",
    AccentHarmony.TETRAD to "Тетрада"
)

private fun AccentHarmony.fixedCount(): Int? = when (this) {
    AccentHarmony.CONTRAST -> 2
    AccentHarmony.TRIAD -> 3
    AccentHarmony.TETRAD -> 4
    else -> null
}

private fun hsvOf(color: Int): FloatArray = FloatArray(3).also { AndroidColor.colorToHSV(color, it) }

private fun paletteInk(color: Color): Color =
    if (color.luminance() > 0.18f) Color(0xFF16212B) else Color.White

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccentPaletteEditor(config: AccentPaletteConfig, onChange: (AccentPaletteConfig) -> Unit) {
    val colors = config.colors
    if (colors.isEmpty()) return
    var active by remember { mutableIntStateOf(0) }
    var pendingMode by remember { mutableStateOf<AccentHarmony?>(null) }
    val index = active.coerceIn(0, colors.lastIndex)
    val color = colors[index]
    val hsv = remember(color) { hsvOf(color) }
    var retainedHue by remember(index) { mutableFloatStateOf(hsv[0]) }
    LaunchedEffect(color) {
        if (hsv[1] > 0.001f && hsv[2] > 0.001f) retainedHue = hsv[0]
    }
    val shownHue = if (hsv[1] > 0.001f && hsv[2] > 0.001f) hsv[0] else retainedHue
    val isManual = config.mode == AccentHarmony.MANUAL
    val isLocked = !isManual && index != 0
    var hex by remember(index, color) { mutableStateOf(formatAccentHex(color)) }
    val hexColor = parseAccentHex(hex)
    val latestConfig by rememberUpdatedState(config)
    val latestChange by rememberUpdatedState(onChange)
    val latestIndex by rememberUpdatedState(index)
    val latestLocked by rememberUpdatedState(isLocked)

    fun replaceColor(value: Int) {
        val current = latestConfig
        val idx = latestIndex
        if (latestLocked || idx !in current.colors.indices) return
        val updated = if (current.mode == AccentHarmony.MANUAL) {
            current.colors.toMutableList().apply { set(idx, value) }
        } else {
            generateAccentHarmony(value, current.mode, current.colors.size, current.angle)
        }
        latestChange(current.copy(colors = updated))
    }

    fun replaceHsv(channel: Int, value: Float) {
        val current = latestConfig.colors.getOrNull(latestIndex) ?: return
        val updated = hsvOf(current).apply {
            if (this[1] <= 0.001f || this[2] <= 0.001f) this[0] = retainedHue
            if (channel == 0) retainedHue = value
            this[channel] = value
        }
        replaceColor(AndroidColor.HSVToColor(updated))
    }

    pendingMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { pendingMode = null },
            title = { Text("Изменить гармонию?") },
            text = { Text("Первый цвет сохранится, остальные будут пересчитаны по выбранной схеме.") },
            confirmButton = {
                Button(onClick = {
                    val count = mode.fixedCount() ?: colors.size
                    active = 0
                    onChange(config.copy(mode = mode, colors = generateAccentHarmony(colors[0], mode, count, config.angle)))
                    pendingMode = null
                }) { Text("Продолжить") }
            },
            dismissButton = { TextButton(onClick = { pendingMode = null }) { Text("Отмена") } }
        )
    }

    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.surface.luminance() > 0.45f
    val rawAccent = Color(colors[0])
    val modeColors = if (isLight) FilterChipDefaults.filterChipColors(
        containerColor = lightScheduleFilterFill(rawAccent, false),
        selectedContainerColor = lightScheduleFilterFill(rawAccent, true),
        labelColor = LightGlassInk,
        selectedLabelColor = LightGlassInk
    ) else FilterChipDefaults.filterChipColors(
        containerColor = scheme.onSurface.copy(alpha = 0.05f),
        selectedContainerColor = scheme.primary.copy(alpha = 0.20f),
        labelColor = scheme.onSurface,
        selectedLabelColor = scheme.onSurface
    )
    val sliderColors = if (isLight) SliderDefaults.colors(
        thumbColor = lightControlAccent(rawAccent),
        activeTrackColor = lightControlAccent(rawAccent),
        inactiveTrackColor = lightScheduleFilterFill(rawAccent, false)
    ) else SliderDefaults.colors()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Цветовая гармония", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            harmonyModes.forEach { (mode, label) ->
                FilterChip(
                    selected = config.mode == mode,
                    onClick = {
                        if (mode != config.mode) {
                            if (mode == AccentHarmony.MANUAL) {
                                onChange(config.copy(mode = mode))
                            } else pendingMode = mode
                        }
                    },
                    label = { Text(label) },
                    shape = RoundedCornerShape(10.dp),
                    colors = modeColors
                )
            }
        }

        Text(
            text = when (config.mode) {
                AccentHarmony.MANUAL -> "Каждый цвет настраивается отдельно."
                AccentHarmony.MONO -> "Оттенки одного цвета. Первый цвет задаёт остальные."
                AccentHarmony.CONTRAST -> "Два противоположных оттенка."
                AccentHarmony.TRIAD -> "Три оттенка по цветовому кругу."
                AccentHarmony.TETRAD -> "Четыре оттенка, образующих две пары."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp)),
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            colors.forEach { value -> Box(Modifier.weight(1f).fillMaxHeight().background(Color(value))) }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            colors.forEachIndexed { idx, value ->
                val swatch = Color(value)
                Box(
                    modifier = Modifier.size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(swatch)
                        .border(
                            if (idx == index) 3.dp else 1.dp,
                            if (idx == index) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { active = idx }
                        .semantics {
                            contentDescription = "Цвет ${idx + 1}, ${formatAccentHex(value)}"
                            selected = idx == index
                            role = Role.RadioButton
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (idx == index) Icon(Icons.Default.Check, null, tint = paletteInk(swatch))
                    else Text("${idx + 1}", color = paletteInk(swatch), fontWeight = FontWeight.Medium)
                }
            }
        }

        if (config.mode.fixedCount() == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${colors.size} / 6 цветов", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    enabled = colors.size > 2,
                    onClick = {
                        val removeIndex = if (isManual) index else colors.lastIndex
                        val next = if (isManual) colors.filterIndexed { idx, _ -> idx != removeIndex }
                        else generateAccentHarmony(colors[0], config.mode, colors.size - 1, config.angle)
                        active = index.coerceAtMost(next.lastIndex)
                        onChange(config.copy(colors = next))
                    }
                ) { Icon(Icons.Default.Remove, contentDescription = "Удалить цвет") }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(
                    enabled = colors.size < 6,
                    onClick = {
                        val next = if (isManual) {
                            val seed = hsvOf(colors.last())
                            colors + AndroidColor.HSVToColor(floatArrayOf((seed[0] + 47f) % 360f, seed[1].coerceAtLeast(.4f), seed[2].coerceAtLeast(.55f)))
                        } else generateAccentHarmony(colors[0], config.mode, colors.size + 1, config.angle)
                        active = if (isManual) next.lastIndex else 0
                        onChange(config.copy(colors = next))
                    }
                ) { Icon(Icons.Default.Add, contentDescription = "Добавить цвет") }
            }
        }

        if (config.mode == AccentHarmony.TETRAD) {
            Text("Угол гармонии: ${config.angle.roundToInt()}°", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = config.angle.coerceIn(15f, 90f),
                onValueChange = { angle ->
                    onChange(config.copy(angle = angle, colors = generateAccentHarmony(colors[0], config.mode, colors.size, angle)))
                },
                valueRange = 15f..90f,
                colors = sliderColors
            )
        }

        if (isLocked) {
            Text("Этот цвет рассчитывается из первого. Для независимого редактирования переключитесь в ручной режим.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(
                onClick = { onChange(config.copy(mode = AccentHarmony.MANUAL)) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Редактировать вручную") }
        }
        Text("Цвет ${index + 1}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
        if (!isLocked) ColorSwatchRow(selectedColor = Color(color), onSelect = { replaceColor(it.toArgb()) })
        AccentHueWheel(
            colors = colors,
            active = index,
            activeHue = shownHue,
            enabled = !isLocked,
            onHue = { replaceHsv(0, it) },
            modifier = Modifier.fillMaxWidth().height(220.dp)
        )

        Text("Тон: ${shownHue.roundToInt()}°", style = MaterialTheme.typography.labelLarge)
        Slider(value = shownHue.coerceIn(0f, 359.999f), onValueChange = { replaceHsv(0, it) }, valueRange = 0f..359.999f, enabled = !isLocked, colors = sliderColors)
        Text("Насыщенность: ${(hsv[1] * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        Slider(value = hsv[1], onValueChange = { replaceHsv(1, it) }, enabled = !isLocked, colors = sliderColors)
        Text("Яркость: ${(hsv[2] * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        Slider(value = hsv[2], onValueChange = { replaceHsv(2, it) }, enabled = !isLocked, colors = sliderColors)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = hex,
                onValueChange = { if (it.length <= 9) hex = it },
                label = { Text("HEX (RRGGBB)") },
                singleLine = true,
                enabled = !isLocked,
                isError = hexColor == null,
                colors = SecondaryFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { hexColor?.let(::replaceColor) },
                enabled = hexColor != null && !isLocked
            ) { Text("Применить") }
        }
        if (hexColor == null) Text("Введите 6 шестнадцатеричных цифр; знак # необязателен.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)

        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .background(Color(color).copy(alpha = 0.18f))
                .border(1.dp, Color(color).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color(color)))
            Column(Modifier.weight(1f)) {
                Text(formatAccentHex(color), fontWeight = FontWeight.SemiBold)
                Text("Предпросмотр акцента", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AccentHueWheel(
    colors: List<Int>,
    active: Int,
    activeHue: Float,
    enabled: Boolean,
    onHue: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestHue by rememberUpdatedState(onHue)
    val ringColors = listOf(
        Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
    )
    fun hueFor(pos: Offset, center: Offset): Float {
        val degrees = atan2((pos.y - center.y).toDouble(), (pos.x - center.x).toDouble()) * 180.0 / PI
        return ((degrees + 360.0) % 360.0).toFloat()
    }
    val touch = if (enabled) Modifier
        .pointerInput(Unit) {
            detectTapGestures { latestHue(hueFor(it, Offset(size.width / 2f, size.height / 2f))) }
        }
        .pointerInput(Unit) {
            detectDragGestures { change, _ ->
                change.consume()
                latestHue(hueFor(change.position, Offset(size.width / 2f, size.height / 2f)))
            }
        } else Modifier
    Canvas(modifier.then(touch).semantics { contentDescription = "Цветовой круг. Тон также регулируется ползунком." }) {
        val center = this.center
        val edge = size.minDimension / 2f
        val radius = edge * .75f
        val stroke = edge * .36f
        drawCircle(Brush.sweepGradient(ringColors, center), radius = radius, center = center, style = Stroke(stroke))
        val activeColor = Color(colors[active.coerceIn(colors.indices)])
        drawCircle(color = activeColor, radius = edge * .42f, center = center)
        fun marker(idx: Int) {
            val value = colors[idx]
            val hue = if (idx == active) activeHue else hsvOf(value)[0]
            val radians = hue * PI / 180.0
            val point = center + Offset((cos(radians) * radius).toFloat(), (sin(radians) * radius).toFloat())
            val selected = idx == active
            val markerRadius = if (selected) 12.dp.toPx() else 8.dp.toPx()
            drawCircle(Color(0xFF101820), markerRadius + 2.dp.toPx(), point)
            drawCircle(Color.White, markerRadius + 1.dp.toPx(), point)
            drawCircle(Color(value), markerRadius - 1.dp.toPx(), point)
        }
        colors.indices.filter { it != active }.forEach(::marker)
        if (active in colors.indices) marker(active)
    }
}

/** Entry remains available when automatic colors are enabled; opening it never changes the palette. */
@Composable
internal fun AccentPaletteSettingsRow(config: AccentPaletteConfig, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen, role = Role.Button)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Редактор цветов", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("Ручная палитра • ${config.colors.size} ${if (config.colors.size < 5) "цвета" else "цветов"}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                config.colors.forEach { Box(Modifier.weight(1f).fillMaxHeight().background(Color(it))) }
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun AccentPaletteScreen(
    config: AccentPaletteConfig,
    useAutoPalette: Boolean,
    onToggleAuto: (Boolean) -> Unit,
    onChange: (AccentPaletteConfig) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = { SecondaryFloatingTopBar(title = "Редактор цветов", contentInset = SecondaryWideInset, onBack = onBack) }
    ) { padding ->
        EdgeFadedColumn(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            contentModifier = Modifier.padding(start = SecondaryWideInset, end = SecondaryWideInset, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SecondaryGlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Авто из фона", fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleSmall)
                            Text(if (useAutoPalette) "При изменении ручного цвета авто выключится."
                                else "Применяется ручная палитра.", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = useAutoPalette, onCheckedChange = onToggleAuto)
                    }
                }
            }
            SecondaryGlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) { AccentPaletteEditor(config, onChange) }
            }
        }
    }
}