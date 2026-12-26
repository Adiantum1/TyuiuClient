package com.example.tyuiuclient

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class CombinedSubjectRow(
    val name: String,
    val teacher: String,
    val score: Double,
    val maxScore: Double,
    val breakdown: List<Pair<String, String>> // "1 атт." -> "15/30"
)

private data class RankedStudent(
    val rank: Int,
    val fullName: String,
    val totalScore: Double,
    val totalMax: Double,
    val percent: Double,
    val isCurrentUser: Boolean
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AttestationScreen(
    currentUserFullName: String,
    bgMode: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val frostedCards = bgMode != 0

    var records by remember { mutableStateOf<List<AttestationRecord>>(emptyList()) }
    var selectedRecordId by remember { mutableStateOf<String?>(null) } // null = Сводка (все атт.)
    var viewTab by remember { mutableStateOf(0) } // 0 = Мои предметы, 1 = Рейтинг группы
    var manualStudentName by remember { mutableStateOf<String?>(null) }
    var showStudentPicker by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        records = withContext(Dispatchers.IO) { AttestationStorage.loadAll(context) }
        if (records.size == 1) selectedRecordId = records.first().id
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        errorText = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val fileName = queryFileName(context, uri) ?: "attestation.xls"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Не удалось прочитать файл")
                    val parsed = AttestationParser.parse(bytes, fileName)
                    val updated = (records.filterNot { it.id == parsed.id } + parsed)
                        .sortedWith(compareBy<AttestationRecord> { if (it.attNumber == 0) 99 else it.attNumber }.thenBy { it.importedAt })
                    AttestationStorage.saveAll(context, updated)
                    parsed to updated
                }
            }.onSuccess { (parsed, updated) ->
                records = updated
                selectedRecordId = if (updated.size > 1) null else parsed.id
            }.onFailure { e ->
                errorText = e.message ?: "Ошибка чтения файла"
            }
        }
    }

    val activeRecords = remember(records, selectedRecordId) {
        if (selectedRecordId == null) records
        else records.filter { it.id == selectedRecordId }
    }

    // Все студенты из активных ведомостей
    val allStudentNames = remember(activeRecords) {
        activeRecords.flatMap { it.students.map { s -> s.fullName } }.distinct().sorted()
    }

    // Автоматический поиск текущего студента по ФИО из профиля
    val matchedStudentName = remember(allStudentNames, currentUserFullName, manualStudentName) {
        manualStudentName?.takeIf { it in allStudentNames }
            ?: findMatchingStudent(allStudentNames, currentUserFullName)
            ?: allStudentNames.firstOrNull()
    }

    // Рейтинг группы
    val rankedStudents = remember(activeRecords, matchedStudentName) {
        if (activeRecords.isEmpty()) emptyList()
        else {
            val totalMaxAll = activeRecords.sumOf { rec -> rec.subjects.sumOf { it.maxScore } }
            val byName = mutableMapOf<String, Double>()
            for (rec in activeRecords) {
                for (st in rec.students) {
                    byName[st.fullName] = (byName[st.fullName] ?: 0.0) + st.totalScore
                }
            }
            byName.entries
                .sortedByDescending { it.value }
                .mapIndexed { idx, (name, total) ->
                    val pct = if (totalMaxAll > 0) (total / totalMaxAll) * 100.0 else 0.0
                    RankedStudent(
                        rank = idx + 1,
                        fullName = name,
                        totalScore = total,
                        totalMax = totalMaxAll,
                        percent = pct,
                        isCurrentUser = name == matchedStudentName
                    )
                }
        }
    }

    // Сводка по предметам для выбранного студента
    val mySubjects = remember(activeRecords, matchedStudentName) {
        if (activeRecords.isEmpty() || matchedStudentName == null) emptyList()
        else {
            val map = linkedMapOf<String, MutableList<Triple<String, AttSubject, Double>>>()
            for (rec in activeRecords) {
                val student = rec.students.firstOrNull { it.fullName == matchedStudentName } ?: continue
                rec.subjects.forEachIndexed { idx, subj ->
                    val key = normalizeSubjectKey(subj.name)
                    val score = student.scores.getOrElse(idx) { 0.0 }
                    val shortTag = if (rec.attNumber > 0) "${rec.attNumber} атт." else rec.title.take(10)
                    map.getOrPut(key) { mutableListOf() }.add(Triple(shortTag, subj, score))
                }
            }
            map.values.map { list ->
                val lastSubj = list.last().second
                CombinedSubjectRow(
                    name = lastSubj.name,
                    teacher = list.map { it.second.teacher }.lastOrNull { it.isNotBlank() }.orEmpty(),
                    score = list.sumOf { it.third },
                    maxScore = list.sumOf { it.second.maxScore },
                    breakdown = list.map { (tag, s, sc) -> tag to "${fmtNum(sc)}/${fmtNum(s.maxScore)}" }
                )
            }
        }
    }

    val myRank = rankedStudents.firstOrNull { it.isCurrentUser }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Аттестация",
                contentInset = SecondaryWideInset,
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        filePicker.launch(
                            arrayOf(
                                "application/vnd.ms-excel",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "*/*"
                            )
                        )
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Загрузить Excel")
                    }
                },
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (errorText != null) {
                SecondaryGlassCard(
                    modifier = Modifier.fillMaxWidth().padding(start = SecondaryWideInset, end = SecondaryWideInset, bottom = 4.dp),
                    accent = MaterialTheme.colorScheme.error
                ) {
                    Text(
                        text = errorText!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (records.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    SecondaryGlassCard(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        shape = RoundedCornerShape(22.dp),
                        accent = MaterialTheme.colorScheme.primary,
                        frosted = frostedCards
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth().padding(20.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                            Text("Баллы аттестации", style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Загрузи Excel-ведомость (.xls или .xlsx), чтобы увидеть оценки и рейтинг группы.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(onClick = {
                                filePicker.launch(
                                    arrayOf(
                                        "application/vnd.ms-excel",
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "*/*"
                                    )
                                )
                            }, modifier = Modifier.fillMaxWidth()) {
                                Text("Выбрать файл")
                            }
                        }
                    }
                }
                return@Scaffold
            }

            // Полоса выбора аттестаций (Сводка + загруженные файлы)
            LazyRow(
                contentPadding = PaddingValues(start = SecondaryWideInset, end = SecondaryWideInset, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (records.size > 1) {
                    item {
                        FilterChip(
                            colors = attestationChipColors(),
                            selected = selectedRecordId == null,
                            border = attestationChipBorder(selectedRecordId == null),
                            onClick = { selectedRecordId = null },
                            label = { Text("Сводка (${records.size})") }
                        )
                    }
                }
                items(records, key = { it.id }) { rec ->
                    FilterChip(
                        colors = attestationChipColors(),
                        selected = selectedRecordId == rec.id,
                            border = attestationChipBorder(selectedRecordId == rec.id),
                        onClick = { selectedRecordId = rec.id },
                        label = { Text(rec.title) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Удалить",
                                tint = if (MaterialTheme.colorScheme.surface.luminance() > 0.45f) Color(0xFF65121D) else LocalContentColor.current,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        val updated = records.filterNot { it.id == rec.id }
                                        records = updated
                                        if (selectedRecordId == rec.id) {
                                            selectedRecordId = updated.firstOrNull()?.id
                                        }
                                        scope.launch(Dispatchers.IO) {
                                            AttestationStorage.saveAll(context, updated)
                                        }
                                    }
                            )
                        }
                    )
                }
            }

            // Карточка сводки студента (место, баллы, оценка)
            if (myRank != null) {
                val overallGrade = AttestationGrading.evaluate(myRank.totalScore, myRank.totalMax)
                val passingCount = mySubjects.count { AttestationGrading.evaluate(it.score, it.maxScore).grade >= 3 }
                val failingCount = mySubjects.size - passingCount

                val overallColor = gradeColor(overallGrade.grade)
                SecondaryGlassCard(
                    shape = RoundedCornerShape(20.dp),
                    accent = MaterialTheme.colorScheme.primary,
                    frosted = frostedCards,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable(onClickLabel = "Выбрать студента") { showStudentPicker = true }
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Сводка студента", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(myRank.fullName, style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            }
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Сменить студента",
                                tint = MaterialTheme.colorScheme.primary)
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            SecondaryStatusChip("${myRank.rank} место из ${rankedStudents.size}", MaterialTheme.colorScheme.primary)
                            SecondaryStatusChip("${overallGrade.grade} · ${overallGrade.label}", overallColor)
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${fmtNum(myRank.totalScore)} / ${fmtNum(myRank.totalMax)} б.",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", myRank.percent)}%",
                                style = MaterialTheme.typography.bodyMedium,
                                color = overallColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (myRank.percent / 100.0).toFloat().coerceIn(0f, 1f) },
                            color = overallColor,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                            modifier = Modifier.fillMaxWidth().height(5.dp)
                        )
                        Text(
                            text = "Проходит (≥61%): $passingCount   •   Не хватает: $failingCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Переключатель: Мои предметы / Рейтинг группы
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                FilterChip(
                    colors = attestationChipColors(),
                    selected = viewTab == 0,
                            border = attestationChipBorder(viewTab == 0),
                    onClick = { viewTab = 0 },
                    label = { Text("Предметы (${mySubjects.size})") }
                )
                FilterChip(
                    colors = attestationChipColors(),
                    selected = viewTab == 1,
                            border = attestationChipBorder(viewTab == 1),
                    onClick = { viewTab = 1 },
                    label = { Text("Рейтинг группы (${rankedStudents.size})") }
                )
            }

            if (viewTab == 0) {
                EdgeFadedLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(mySubjects, key = { it.name }) { subj ->
                        SubjectScoreCard(subj = subj, frosted = frostedCards)
                    }
                }
            } else {
                EdgeFadedLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(rankedStudents, key = { _, st -> st.fullName }) { _, st ->
                        val g = AttestationGrading.evaluate(st.totalScore, st.totalMax)
                        SecondaryGlassCard(
                            shape = RoundedCornerShape(16.dp),
                            accent = if (st.isCurrentUser) MaterialTheme.colorScheme.primary else null,
                            frosted = frostedCards && st.isCurrentUser,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    manualStudentName = st.fullName
                                    viewTab = 0
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "#${st.rank}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (st.isCurrentUser || st.rank <= 5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.widthIn(min = 40.dp).padding(end = 4.dp)
                                )
                                Text(
                                    text = st.fullName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (st.isCurrentUser) FontWeight.Bold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${fmtNum(st.totalScore)} б.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${String.format(Locale.US, "%.1f", st.percent)}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = gradeColor(g.grade)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStudentPicker) {
        AlertDialog(
            onDismissRequest = { showStudentPicker = false },
            title = { Text("Выбрать студента") },
            text = {
                EdgeFadedLazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(allStudentNames) { name ->
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                manualStudentName = name
                                showStudentPicker = false
                            }
                        ) {
                            Text(name, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStudentPicker = false }) { Text("Закрыть") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubjectScoreCard(subj: CombinedSubjectRow, frosted: Boolean) {
    val grade = AttestationGrading.evaluate(subj.score, subj.maxScore)
    val color = gradeColor(grade.grade)

    val nextHint = when (grade.grade) {
        2 -> "До «3» (61%): +${fmtNum(AttestationGrading.pointsNeededFor(61.0, subj.score, subj.maxScore))} б."
        3 -> "До «4» (76%): +${fmtNum(AttestationGrading.pointsNeededFor(76.0, subj.score, subj.maxScore))} б."
        4 -> "До «5» (91%): +${fmtNum(AttestationGrading.pointsNeededFor(91.0, subj.score, subj.maxScore))} б."
        else -> "Максимум по шкале (5)"
    }

    val semHint = buildString {
        val to61 = (61.0 - subj.score).coerceAtLeast(0.0)
        val to76 = (76.0 - subj.score).coerceAtLeast(0.0)
        val to91 = (91.0 - subj.score).coerceAtLeast(0.0)
        append("На семестр (из 100): ")
        append(
            when {
                subj.score >= 91 -> "уже «5»"
                subj.score >= 76 -> "уже «4», до «5» +${fmtNum(to91)}"
                subj.score >= 61 -> "уже «3», до «4» +${fmtNum(to76)}"
                else -> "до «3» +${fmtNum(to61)}"
            }
        )
    }

    SecondaryGlassCard(
        shape = RoundedCornerShape(18.dp),
        accent = color,
        frosted = frosted,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                text = subj.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )
            if (subj.teacher.isNotBlank()) {
                Text(subj.teacher, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${fmtNum(subj.score)} / ${fmtNum(subj.maxScore)} б. (${String.format(Locale.US, "%.1f", grade.percent)}%)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                SecondaryStatusChip("${grade.grade} · ${grade.label}", color)
            }

            LinearProgressIndicator(
                progress = { (if (subj.maxScore > 0) (subj.score / subj.maxScore).toFloat() else 0f).coerceIn(0f, 1f) },
                color = color,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                modifier = Modifier.fillMaxWidth().height(5.dp)
            )

            Text(nextHint, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface)
            if (subj.breakdown.size > 1) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    subj.breakdown.forEach { (tag, result) ->
                        SecondaryStatusChip("$tag: $result", MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            Text(semHint, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Selected standalone control: the raw accent is mixed into light matte glass, not dark UI ink. */
internal fun attestationLightSelectedContainer(accent: Color): Color =
    lerp(Color(0xFFF0F4F7), accent.copy(alpha = 1f), 0.18f).copy(alpha = 0.88f)

@Composable
private fun attestationChipColors(): SelectableChipColors {
    val colors = MaterialTheme.colorScheme
    val light = colors.surface.luminance() > 0.45f
    return FilterChipDefaults.filterChipColors(
        containerColor = colors.surface.copy(alpha = 0.76f),
        labelColor = colors.onSurface,
        selectedContainerColor = if (light) attestationLightSelectedContainer(LocalAppPalette.current.primary)
            else colors.primary.copy(alpha = 0.22f),
        selectedLabelColor = colors.onSurface
    )
}

@Composable
private fun attestationChipBorder(selected: Boolean): BorderStroke? {
    val colors = MaterialTheme.colorScheme
    return if (selected && colors.surface.luminance() > 0.45f)
        BorderStroke(1.dp, colors.primary.copy(alpha = 0.72f))
    else FilterChipDefaults.filterChipBorder(enabled = true, selected = selected)
}

@Composable
private fun gradeColor(grade: Int): Color {
    val lightSurface = MaterialTheme.colorScheme.surface.luminance() > 0.45f
    return when (grade) {
        5 -> if (lightSurface) Color(0xFF1B5E20) else Color(0xFF81C784)
        4 -> if (lightSurface) Color(0xFF0D47A1) else Color(0xFF90CAF9)
        3 -> if (lightSurface) Color(0xFF854D00) else Color(0xFFFFCC80)
        else -> MaterialTheme.colorScheme.error
    }
}

private fun normalizeSubjectKey(name: String): String =
    name.lowercase().replace(Regex("""[^а-яёa-z0-9]+"""), " ").trim()

private fun findMatchingStudent(names: List<String>, fullName: String): String? {
    val parts = fullName.trim().lowercase().split(Regex("""\s+""")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return null
    val surname = parts[0]
    val firstName = parts.getOrNull(1)
    return names.firstOrNull { candidate ->
        val c = candidate.lowercase()
        c.contains(surname) && (firstName == null || c.contains(firstName))
    } ?: names.firstOrNull { it.lowercase().contains(surname) }
}

private fun fmtNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) return c.getString(0)
    }
    return uri.lastPathSegment
}