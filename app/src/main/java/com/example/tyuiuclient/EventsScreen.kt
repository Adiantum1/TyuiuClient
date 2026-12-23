package com.example.tyuiuclient

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

private fun eventKey(ev: UpcomingEvent): String = "${ev.title}|${ev.date}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventsScreen(
    events: List<UpcomingEvent>,
    hiddenKeys: Set<String>,
    onToggleHide: (String) -> Unit,
    isLoading: Boolean,
    errorText: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenEvent: (UpcomingEvent) -> Unit
) {
    var editMode by remember { mutableStateOf(false) }
    val visibleEvents = remember(events, hiddenKeys) { events.filter { eventKey(it) !in hiddenKeys } }
    val hiddenEvents = remember(events, hiddenKeys) { events.filter { eventKey(it) in hiddenKeys } }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text("События") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Назад") } },
                actions = {
                    IconButton(onClick = { editMode = !editMode }) {
                        Icon(
                            imageVector = if (editMode) Icons.Default.Check else Icons.Default.Edit,
                            contentDescription = "Скрыть события"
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
                isLoading && events.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                errorText != null && events.isEmpty() -> {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp)
                    )
                }
                events.isEmpty() -> {
                    Text("Ближайших событий нет", modifier = Modifier.align(Alignment.Center))
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(visibleEvents, key = { eventKey(it) }) { ev ->
                            Card(
                                border = techCardBorder(),
                                colors = CardDefaults.cardColors(containerColor = TechColors.Surface),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !editMode) { onOpenEvent(ev) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = ev.type,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (ev.date.isNotBlank()) {
                                                Text(
                                                    text = ev.date,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = ev.title,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    if (editMode) {
                                        IconButton(onClick = { onToggleHide(eventKey(ev)) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Скрыть")
                                        }
                                    }
                                }
                            }
                        }

                        if (editMode && hiddenEvents.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Скрытые (${hiddenEvents.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                                )
                            }
                            items(hiddenEvents, key = { "hidden_${eventKey(it)}" }) { ev ->
                                Card(
                                    border = techCardBorder(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = TechColors.Surface.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = ev.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (ev.date.isNotBlank()) {
                                                Text(
                                                    text = ev.date,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onToggleHide(eventKey(ev)) }) {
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