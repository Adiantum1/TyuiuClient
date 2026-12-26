package com.example.tyuiuclient

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class SessionScheduleResource(
    val title: String,
    val url: String,
    val category: String
)

data class TeacherScheduledLesson(
    val source: String,
    val group: String,
    val dayName: String,
    val time: String,
    val week: String,
    val subgroup: String,
    val teacher: String,
    val room: String?,
    val subject: String,
    val raw: String
)

data class TeacherScheduleResult(
    val rows: List<TeacherScheduledLesson>,
    val sources: List<String>,
    val warnings: List<String>
)

internal fun isSessionScheduleTitle(title: String, section: String = ""): Boolean {
    val lower = title.lowercase().replace('ё', 'е')
    val category = section.lowercase().replace('ё', 'е')
    fun scheduleWord(s: String) = "расписан" in s || "график" in s
    fun examWord(s: String) = "сесси" in s || "экзамен" in s || "зачет" in s || ("промежуточн" in s && "аттестаци" in s)
    // A teaching calendar or an academic calendar is not an exam timetable.
    if ("учебного процесс" in lower || "учебный план" in lower || "академический календар" in lower) return false
    return (scheduleWord(lower) && examWord(lower)) ||
        (scheduleWord(category) && examWord(category) && lower.isNotBlank())
}

private val dateRange = Regex(
    """(?i)(\d{1,2})\.(\d{1,2})(?:\.(\d{2,4}))?\s*(?:[-–—]|по)\s*(\d{1,2})\.(\d{1,2})(?:\.(\d{2,4}))?"""
)

private fun teacherSourceDateRange(title: String, date: LocalDate): Pair<LocalDate, LocalDate>? {
    val match = dateRange.find(title) ?: return null
    val (sd, sm, sy, ed, em, ey) = match.destructured
    fun fullYear(raw: String): Int? =
        raw.toIntOrNull()?.let { if (raw.length == 2) it + 2000 else it }
    val startYears = fullYear(sy)?.let { listOf(it) } ?: (date.year - 1..date.year + 1).toList()
    val candidates = startYears.mapNotNull { year ->
        runCatching {
            val start = LocalDate.of(year, sm.toInt(), sd.toInt())
            val endMonth = em.toInt()
            val endDay = ed.toInt()
            val crossesYear = endMonth < start.monthValue || (endMonth == start.monthValue && endDay < start.dayOfMonth)
            val endYear = fullYear(ey) ?: (year + if (crossesYear) 1 else 0)
            val end = LocalDate.of(endYear, endMonth, endDay)
            if (end.isBefore(start)) null else start to end
        }.getOrNull()
    }
    return candidates.firstOrNull { (start, end) -> !date.isBefore(start) && !date.isAfter(end) }
        ?: candidates.minByOrNull { (start, _) -> kotlin.math.abs(ChronoUnit.DAYS.between(start, date)) }
}

internal fun teacherSourceIncludesDate(title: String, date: LocalDate): Boolean =
    teacherSourceDateRange(title, date)?.let { (start, end) ->
        !date.isBefore(start) && !date.isAfter(end)
    } == true

internal fun teacherNameFromRaw(raw: String): String? {
    val surnameThenInitials = Regex("""(?<![А-Яа-яЁё])[А-ЯЁ][а-яё]+(?:-[А-ЯЁ][а-яё]+)?\s+[А-ЯЁ]\.\s*[А-ЯЁ]\.""")
    val initialsThenSurname = Regex("""(?<![А-Яа-яЁё])[А-ЯЁ]\.\s*[А-ЯЁ]\.\s*[А-ЯЁ][а-яё]+(?:-[А-ЯЁ][а-яё]+)?\b""")
    return surnameThenInitials.find(raw)?.value ?: initialsThenSurname.find(raw)?.value
}

internal fun teacherMatches(teacher: String, query: String): Boolean {
    fun parts(text: String) = text.lowercase().replace('ё', 'е')
        .split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotBlank() }
    val queryParts = parts(query)
    if (queryParts.isEmpty()) return false
    val words = parts(teacher)
    return queryParts.all { part -> words.any { it.startsWith(part) } }
}

private val dayNames = listOf("ПОНЕДЕЛЬНИК", "ВТОРНИК", "СРЕДА", "ЧЕТВЕРГ", "ПЯТНИЦА", "СУББОТА", "ВОСКРЕСЕНЬЕ")
private val localTimeRange = Regex("""(\d{1,2})[.:](\d{2})\s*[-–—]\s*(\d{1,2})[.:](\d{2})""")

private fun weekParity(date: LocalDate): String {
    val first = LocalDate.of(if (date.monthValue >= 9) date.year else date.year - 1, 9, 1)
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return if (ChronoUnit.WEEKS.between(first, monday) % 2L == 0L) "odd" else "even"
}

private fun matchesToday(row: TeacherScheduledLesson, today: LocalDate): Boolean {
    if (row.dayName.uppercase() != dayNames[today.dayOfWeek.value - 1]) return false
    if (row.week != "both" && row.week != weekParity(today)) return false
    val knownRange = teacherSourceDateRange(row.source, today)
    return knownRange == null || teacherSourceIncludesDate(row.source, today)
}

private fun isCurrentLesson(row: TeacherScheduledLesson, today: LocalDate, now: LocalTime): Boolean {
    if (!matchesToday(row, today) || !teacherSourceIncludesDate(row.source, today)) return false
    val groups = localTimeRange.find(row.time)?.groupValues ?: return false
    val start = runCatching { LocalTime.of(groups[1].toInt(), groups[2].toInt()) }.getOrNull() ?: return false
    val end = runCatching { LocalTime.of(groups[3].toInt(), groups[4].toInt()) }.getOrNull() ?: return false
    return !now.isBefore(start) && now.isBefore(end)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherSearchScreen(
    client: TyuiuClient,
    login: String,
    password: String,
    onBack: () -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    var todayOnly by rememberSaveable { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<TeacherScheduleResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    var today by remember { mutableStateOf(LocalDate.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            today = LocalDate.now()
            kotlinx.coroutines.delay(60_000)
        }
    }

    LaunchedEffect(client, login, password, reload) {
        isLoading = true
        result = null
        error = null
        try {
            result = withContext(Dispatchers.IO) { client.fetchGlobalTeacherSchedule(login, password) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "Не удалось получить расписания. Проверьте подключение и повторите."
        } finally {
            isLoading = false
        }
    }

    val matches = remember(result, query, todayOnly, today, now) {
        result?.rows.orEmpty()
            .filter { teacherMatches(it.teacher, query) && (!todayOnly || matchesToday(it, today)) }
            .sortedWith(compareByDescending<TeacherScheduledLesson> { isCurrentLesson(it, today, now) }
                .thenBy { dayNames.indexOf(it.dayName.uppercase()) }
                .thenBy { it.time }.thenBy { it.group })
    }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Поиск преподавателя",
                contentInset = SecondaryMediumInset,
                onBack = onBack,
                actions = {
                    IconButton(enabled = !isLoading, onClick = { reload++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить расписание")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Фамилия или ФИО") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = SecondaryFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = todayOnly, onClick = { todayOnly = true }, label = { Text("Сегодня") })
                        FilterChip(selected = !todayOnly, onClick = { todayOnly = false }, label = { Text("Все дни") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Показываются запланированные занятия по файлам расписания, а не фактическое местоположение.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.lightForegroundPlate(10.dp))
                }
                error != null -> SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.error) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { reload++ }) { Text("Повторить") }
                    }
                }
                else -> EdgeFadedLazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    result?.let { data ->
                        item {
                            SecondarySectionHeading(
                                title = "Результаты поиска",
                                subtitle = "Загружено файлов: ${data.sources.size}. Групп с распознанными преподавателями: ${data.rows.map { it.group }.distinct().size}."
                            )
                        }
                        if (data.warnings.isNotEmpty()) item {
                            SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.tertiary) {
                                Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SecondaryStatusChip("Ограничения источников", color = MaterialTheme.colorScheme.tertiary, icon = Icons.Default.Info)
                                    Text(data.warnings.joinToString("\n"), color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    if (query.isBlank()) item {
                        SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Найти преподавателя", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("Введите фамилию преподавателя, чтобы показать аудитории и время пар.",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else if (matches.isEmpty()) item {
                        SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Совпадений нет", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(if (todayOnly) "На сегодня совпадений нет. Попробуйте «Все дни»." else "Совпадений в доступном расписании нет.",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    items(matches) { row ->
                        val current = isCurrentLesson(row, today, now)
                        val hasDate = teacherSourceDateRange(row.source, today) != null
                        SecondaryGlassCard(
                            accent = if (current) MaterialTheme.colorScheme.primary else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (current) SecondaryStatusChip("Сейчас по расписанию", color = MaterialTheme.colorScheme.primary, icon = Icons.Default.Schedule)
                                Text(row.teacher, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Place, contentDescription = null,
                                        tint = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(21.dp))
                                    Text(row.room?.let { "Ауд. $it" } ?: "Аудитория в файле не распознана",
                                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                }
                                Text(row.subject, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface)
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${row.dayName.lowercase().replaceFirstChar { it.uppercase() }}, ${row.time}",
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                if (row.room == null && row.raw != row.subject) Text(row.raw, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val subgroup = when (row.subgroup) {
                                    "1" -> "1-я подгруппа"
                                    "2" -> "2-я подгруппа"
                                    else -> "Все подгруппы"
                                }
                                val week = when (row.week) {
                                    "odd" -> "Нечётная неделя"
                                    "even" -> "Чётная неделя"
                                    else -> "Обе недели"
                                }
                                Text("${row.group} · $subgroup · $week", style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                                Text(
                                    row.source + when {
                                        !hasDate -> " · дата файла не указана"
                                        !teacherSourceIncludesDate(row.source, today) -> " · файл на другую дату"
                                        else -> ""
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScheduleScreen(
    client: TyuiuClient,
    login: String,
    password: String,
    onBack: () -> Unit,
    onOpenResource: (String) -> Unit
) {
    var reload by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var resources by remember { mutableStateOf<List<SessionScheduleResource>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(client, login, password, reload) {
        isLoading = true
        error = null
        resources = emptyList()
        try {
            resources = withContext(Dispatchers.IO) { client.fetchSessionScheduleResources(login, password) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "Не удалось получить расписание сессии из Educon. Попробуйте обновить."
        } finally {
            isLoading = false
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Расписание сессии",
                contentInset = SecondaryWideInset,
                onBack = onBack,
                actions = {
                    IconButton(enabled = !isLoading, onClick = { reload++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                }
            )
        }
    ) { padding ->
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.lightForegroundPlate(10.dp))
            }
            error != null -> Box(Modifier.fillMaxSize().padding(padding).padding(start = SecondaryWideInset, end = SecondaryWideInset, bottom = SecondaryWideInset)) {
                SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), accent = MaterialTheme.colorScheme.error) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { reload++ }) { Text("Повторить") }
                    }
                }
            }
            resources.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(start = SecondaryWideInset, end = SecondaryWideInset, bottom = SecondaryWideInset), contentAlignment = Alignment.Center) {
                SecondaryGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary)
                        Text("Документы ещё не опубликованы", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text("В курсе расписания пока не найден отдельный файл сессии или экзаменов. Если документы будут опубликованы, они появятся здесь после обновления.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            else -> EdgeFadedLazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = secondaryListPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    SecondarySectionHeading("Опубликованные документы",
                        subtitle = "Файлы Educon. Нажмите на документ для просмотра.")
                }
                items(resources, key = { it.url }) { resource ->
                    SecondaryGlassCard(
                        modifier = Modifier.fillMaxWidth().clickable { onOpenResource(resource.url) }
                    ) {
                        Row(Modifier.fillMaxWidth().padding(15.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp), modifier = Modifier.size(44.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Description, contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(resource.title, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                if (resource.category.isNotBlank()) Text(resource.category, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Открыть файл", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                            }
                            Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
