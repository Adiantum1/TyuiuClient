package com.example.tyuiuclient

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GradesOverviewScreen(
    grades: List<CourseGradeOverview>,
    hiddenIds: Set<String>,
    onToggleHide: (String) -> Unit,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCourseGrades: (CourseGradeOverview) -> Unit
) {
    var editMode by remember { mutableStateOf(false) }
    val visibleGrades = remember(grades, hiddenIds) { grades.filter { it.courseId !in hiddenIds } }
    val hiddenGrades = remember(grades, hiddenIds) { grades.filter { it.courseId in hiddenIds } }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Оценки и БРС",
                contentInset = SecondaryWideInset,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { editMode = !editMode }) {
                        Icon(
                            imageVector = if (editMode) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = "Скрыть карточки"
                        )
                    }
                    IconButton(enabled = !isLoading, onClick = onRefresh) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && grades.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                }
                errorText != null && grades.isEmpty() -> {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).lightForegroundPlate().padding(24.dp)
                    )
                }
                grades.isEmpty() -> {
                    Text("Оценок пока нет", modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                }
                else -> {
                    EdgeFadedLazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = secondaryListPadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(visibleGrades, key = { it.courseId }) { item ->
                            val hasScore = item.grade != "-" && item.grade.isNotBlank()
                            SecondaryGlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !editMode) { onOpenCourseGrades(item) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.courseTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f).padding(end = 12.dp)
                                    )
                                    if (editMode) {
                                        IconButton(onClick = { onToggleHide(item.courseId) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Скрыть")
                                        }
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = item.grade,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (hasScore) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Icon(Icons.Default.ChevronRight, contentDescription = null,
                                                modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }

                        if (editMode && hiddenGrades.isNotEmpty()) {
                            item {
                                SecondarySectionHeading(
                                    title = "Скрытые (${hiddenGrades.size})",
                                    accent = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            items(hiddenGrades, key = { "hidden_${it.courseId}" }) { item ->
                                SecondaryGlassCard(
                                    frosted = false,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.courseTitle,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                                        )
                                        IconButton(onClick = { onToggleHide(item.courseId) }) {
                                            Icon(Icons.Default.Add, contentDescription = "Показать")
                                        }
                                    }
                                }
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
fun CourseGradesScreen(
    courseTitle: String,
    items: List<GradeItem>,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = courseTitle,
                contentInset = SecondaryWideInset,
                onBack = onBack,
                actions = {
                    IconButton(enabled = !isLoading, onClick = onRefresh) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isLoading,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading && items.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                }
                errorText != null && items.isEmpty() -> {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).lightForegroundPlate().padding(24.dp)
                    )
                }
                items.isEmpty() -> {
                    Text("В этом курсе оценки не выставлены", modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                }
                else -> {
                    EdgeFadedLazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = secondaryListPadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(items) { g ->
                            val hasScore = g.grade != "-" && g.grade.isNotBlank()
                            SecondaryGlassCard(
                                accent = if (g.isTotal) MaterialTheme.colorScheme.primary else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (g.isTotal) {
                                            Text("ИТОГ", style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text(
                                            text = g.name,
                                            style = if (g.isTotal) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (g.isTotal) FontWeight.Bold else FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (g.range.isNotBlank()) {
                                            Text(
                                                text = "Диапазон: ${g.range}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = g.grade,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (hasScore) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        if (g.percentage.isNotBlank() && g.percentage != "-") {
                                            SecondaryStatusChip(
                                                text = g.percentage,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}