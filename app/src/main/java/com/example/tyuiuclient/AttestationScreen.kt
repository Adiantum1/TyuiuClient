package com.example.tyuiuclient

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttestationScreen(
    currentUserFullName: String,
    bgMode: Int,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardColor = if (bgMode == 0) TechColors.SurfaceSolid else TechColors.Surface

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
            TopAppBar(
                title = { Text("Аттестация") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } },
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (errorText != null) {
                Text(
                    text = errorText!!,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (records.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            "Загрузи Excel-ведомость (.xls или .xlsx) с баллами аттестации",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = {
                            filePicker.launch(
                                arrayOf(
                                    "application/vnd.ms-excel",
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    "*/*"
                                )
                            )
                        }) {
                            Text("Выбрать файл")
                        }
                    }
                }
                return@Scaffold
            }

            // Полоса выбора аттестаций (Сводка + загруженные файлы)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (records.size > 1) {
                    item {
                        FilterChip(
                            selected = selectedRecordId == null,
                            onClick = { selectedRecordId = null },
                            label = { Text("Сводка (${records.size})") }
                        )
                    }
                }
                items(records, key = { it.id }) { rec ->
                    FilterChip(
                        selected = selectedRecordId == rec.id,
                        onClick = { selectedRecordId = rec.id },
                        label = { Text(rec.title) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Удалить",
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

                Card(
                    shape = RoundedCornerShape(16.dp),
                    border = techCardBorder(),
                    colors = CardDefaults.cardColors(containerColor = cardColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { showStudentPicker = true }
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = myRank.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${myRank.rank} место из ${rankedStudents.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Баллы: ${fmtNum(myRank.totalScore)} / ${fmtNum(myRank.totalMax)} (${String.format(Locale.US, "%.1f", myRank.percent)}%)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "${overallGrade.grade} (${overallGrade.label})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = gradeColor(overallGrade.grade)
                            )
                        }
                        Text(
                            text = "Проходит (≥61%): $passingCount • Не хватает: $failingCount • Нажми, чтобы сменить студента",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Переключатель: Мои предметы / Рейтинг группы
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = viewTab == 0,
                    onClick = { viewTab = 0 },
                    label = { Text("Предметы (${mySubjects.size})") }
                )
                FilterChip(
                    selected = viewTab == 1,
                    onClick = { viewTab = 1 },
                    label = { Text("Рейтинг группы (${rankedStudents.size})") }
                )
            }

            if (viewTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(mySubjects, key = { it.name }) { subj ->
                        SubjectScoreCard(subj = subj, cardColor = cardColor)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(rankedStudents, key = { _, st -> st.fullName }) { _, st ->
                        val g = AttestationGrading.evaluate(st.totalScore, st.totalMax)
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            border = techCardBorder(),
                            colors = CardDefaults.cardColors(
                                containerColor = if (st.isCurrentUser) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else cardColor
                            ),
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
                                    color = if (st.rank <= 5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(34.dp)
                                )
                                Text(
                                    text = st.fullName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (st.isCurrentUser) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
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
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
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

@Composable
private fun SubjectScoreCard(subj: CombinedSubjectRow, cardColor: Color) {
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

    Card(
        shape = RoundedCornerShape(16.dp),
        border = techCardBorder(),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = subj.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${grade.grade} (${grade.label})",
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${fmtNum(subj.score)} / ${fmtNum(subj.maxScore)} (${String.format(Locale.US, "%.1f", grade.percent)}%)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = nextHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = color
                )
            }

            LinearProgressIndicator(
                progress = { (if (subj.maxScore > 0) (subj.score / subj.maxScore).toFloat() else 0f).coerceIn(0f, 1f) },
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
            )

            if (subj.breakdown.size > 1) {
                Text(
                    text = subj.breakdown.joinToString("  •  ") { "${it.first}: ${it.second}" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = if (subj.teacher.isNotBlank()) "$semHint • ${subj.teacher}" else semHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun gradeColor(grade: Int): Color = when (grade) {
    5 -> Color(0xFF4CAF50)
    4 -> Color(0xFF42A5F5)
    3 -> Color(0xFFFFB74D)
    else -> MaterialTheme.colorScheme.error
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