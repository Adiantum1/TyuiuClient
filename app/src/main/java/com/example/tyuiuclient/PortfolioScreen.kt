package com.example.tyuiuclient

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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

    val cardColor = if (bgMode == 0) TechColors.SurfaceSolid else TechColors.Surface

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Портфолио") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } },
                actions = {
                    if (data != null && data.categories.isNotEmpty()) {
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Добавить")
                        }
                    }
                    IconButton(onClick = onRefresh, enabled = !isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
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
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                errorText != null && data == null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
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
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (errorText != null) {
                            item {
                                Text(errorText, color = MaterialTheme.colorScheme.error)
                            }
                        }
                        grouped.forEach { (category, list) ->
                            item(key = "cat_$category") {
                                Text(
                                    text = "$category (${list.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            items(list, key = { it.id }) { item ->
                                PortfolioItemCard(
                                    item = item,
                                    cardColor = cardColor,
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

@Composable
private fun PortfolioItemCard(
    item: PortfolioItem,
    cardColor: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when {
        item.statusCode.contains("success", ignoreCase = true) ||
                item.statusText.contains("Принято", ignoreCase = true) -> Color(0xFF4CAF50)
        item.statusCode.contains("check", ignoreCase = true) ||
                item.statusText.contains("проверк", ignoreCase = true) -> Color(0xFFFFB74D)
        else -> MaterialTheme.colorScheme.error
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        border = techCardBorder(),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.statusText.ifBlank { "Без статуса" },
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.date,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Удалить",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )

            if (item.activity.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.activity,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val meta = listOf(item.documentType, item.level)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}