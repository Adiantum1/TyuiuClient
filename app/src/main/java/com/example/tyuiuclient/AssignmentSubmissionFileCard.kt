package com.example.tyuiuclient

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun AssignmentSubmissionFileCard(
    link: AssignmentDescriptionLink,
    accountId: String,
    onDownload: (suspend (AssignmentDescriptionLink) -> File)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceKey = submissionFileKey(link)
    var saved by remember(accountId, sourceKey) { mutableStateOf<File?>(null) }
    var checking by remember(accountId, sourceKey) { mutableStateOf(accountId.isNotBlank()) }
    var downloading by remember(accountId, sourceKey) { mutableStateOf(false) }
    var error by remember(accountId, sourceKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(accountId, sourceKey) {
        try {
            saved = if (accountId.isBlank()) null else withContext(Dispatchers.IO) {
                SavedDocumentStore.find(context, accountId, sourceKey)
            }
        } finally { checking = false }
    }
    SecondaryGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp), frosted = false) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(26.dp),
                    tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(link.fileName ?: link.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    link.modifiedAt?.let { Text(it, style = MaterialTheme.typography.labelSmall,
                        color = glassSecondaryInk(0.72f)) }
                    if (saved != null) Text("Сохранено в документах", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Button(
                modifier = Modifier.align(Alignment.End),
                enabled = !checking && !downloading && (saved != null || onDownload != null),
                onClick = {
                    error = null
                    val existing = saved
                    if (existing != null && existing.isFile) {
                        runCatching { openSavedDocument(context, existing) }.onFailure {
                            error = "Не удалось открыть файл. Он остался в сохранённых документах."
                        }
                    } else if (onDownload != null) {
                        saved = null
                        downloading = true
                        scope.launch {
                            try { saved = onDownload(link) }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { error = e.message ?: "Не удалось скачать файл" }
                            finally { downloading = false }
                        }
                    }
                }) {
                if (downloading || checking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                }
                Text(when {
                    downloading -> "Скачивание…"
                    checking -> "Проверяем…"
                    saved != null -> "Открыть"
                    error != null -> "Повторить"
                    else -> "Скачать"
                })
            }
        }
    }
}