package com.example.tyuiuclient

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Delete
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

data class PortfolioCategory(
    val id: String,
    val name: String
)

data class PortfolioItem(
    val id: String,
    val category: String,
    val activity: String,
    val documentType: String,
    val level: String,
    val title: String,
    val date: String,
    val statusText: String,
    val statusCode: String, // "success", "check" и т.д.
    val viewUrl: String,
    val canDelete: Boolean
)

data class PortfolioData(
    val categories: List<PortfolioCategory>,
    val items: List<PortfolioItem>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioScreen(
    data: PortfolioData?,
    isLoading: Boolean,
    errorText: String?,
    bgMode: Int,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenUrl: (title: String, url: String) -> Unit,
    onDeleteItem: (PortfolioItem) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<PortfolioItem?>(null) }

    val frostedCards = bgMode != 0

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            SecondaryFloatingTopBar(
                title = "Портфолио",
                contentInset = SecondaryWideInset,
                onBack = onBack,
                actions = {
                    if (data != null && data.categories.isNotEmpty()) {
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Добавить")
                        }
                    }
                    IconButton(onClick = onRefresh, enabled = !isLoading) {
                        if (isLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                },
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
                isLoading && data == null -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center).lightForegroundPlate(10.dp))
                }
                errorText != null && data == null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .lightForegroundPlate()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(errorText, color = MaterialTheme.colorScheme.error)
                        Button(onClick = onRefresh) { Text("Повторить") }
                    }
                }
                data != null && data.items.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .lightForegroundPlate()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Достижений пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (data.categories.isNotEmpty()) {
                            Button(onClick = { showAddDialog = true }) { Text("Добавить достижение") }
                        }
                    }
                }
                data != null -> {
                    val grouped = remember(data.items) { data.items.groupBy { it.category } }
                    EdgeFadedLazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = secondaryListPadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (errorText != null) {
                            item {
                                Text(errorText, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        grouped.forEach { (category, list) ->
                            item(key = "cat_$category") {
                                SecondarySectionHeading(
                                    title = "$category (${list.size})"
                                )
                            }
                            items(list, key = { it.id }) { item ->
                                PortfolioItemCard(
                                    item = item,
                                    frosted = frostedCards,
                                    onClick = { onOpenUrl(item.title, item.viewUrl) },
                                    onDelete = { itemToDelete = item }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog && data != null) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Выберите категорию") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    data.categories.forEach { cat ->
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                showAddDialog = false
                                onOpenUrl(
                                    "Новое достижение",
                                    "https://educon2.tyuiu.ru/local/portfolio/create.php?category=${cat.id}"
                                )
                            }
                        ) {
                            Text(cat.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Отмена") }
            }
        )
    }

    val pendingDelete = itemToDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Удалить достижение?") },
            text = {
                Text("«${pendingDelete.title}» (ID: ${pendingDelete.id}) и все прикреплённые файлы будут удалены.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        itemToDelete = null
                        onDeleteItem(pendingDelete)
                    }
                ) { Text("Удалить") }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text("Отмена") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortfolioItemCard(
    item: PortfolioItem,
    frosted: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val accepted = item.statusCode.contains("success", ignoreCase = true) ||
        item.statusText.contains("Принято", ignoreCase = true)
    val reviewing = item.statusCode.contains("check", ignoreCase = true) ||
        item.statusText.contains("проверк", ignoreCase = true)
    val statusColor = when {
        accepted -> Color(0xFF66C77A)
        reviewing -> Color(0xFFFFB74D)
        else -> MaterialTheme.colorScheme.error
    }
    val statusIcon = when {
        accepted -> Icons.Default.CheckCircle
        reviewing -> Icons.Default.Schedule
        else -> Icons.Default.ErrorOutline
    }

    SecondaryGlassCard(
        frosted = frosted,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (item.activity.isNotBlank()) {
                        Text(
                            text = item.activity,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (item.canDelete) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }

            val meta = listOf(item.documentType, item.level)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SecondaryStatusChip(
                    text = item.statusText.ifBlank { "Без статуса" },
                    color = statusColor,
                    icon = statusIcon
                )
                if (item.date.isNotBlank()) {
                    SecondaryStatusChip(
                        text = item.date,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        icon = Icons.Default.CalendarToday
                    )
                }
            }
        }
    }
}
