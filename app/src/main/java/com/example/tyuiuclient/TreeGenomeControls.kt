package com.example.tyuiuclient

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
internal fun TreeGenomeControls(onExport: () -> ByteArray, onReset: () -> Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            exporting = true
            scope.launch {
                val result = runCatching {
                    val snapshot = onExport()
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("Не удалось открыть файл")
                        output.use { it.write(snapshot) }
                    }
                }
                exporting = false
                Toast.makeText(context, if (result.isSuccess) "Геном сохранён в JSON" else "Не удалось сохранить геном", Toast.LENGTH_LONG).show()
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Эволюция деревьев сохраняется автоматически", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !exporting,
            onClick = { launcher.launch("Tyuiu-tree-genome-${LocalDate.now()}.json") }) {
            Text(if (exporting) "Сохраняем…" else "Скачать геном")
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { confirmReset = true }) {
            Text("Перезапустить симуляцию", color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirmReset) {
        AlertDialog(onDismissRequest = { confirmReset = false }, title = { Text("Перезапустить симуляцию?") },
            text = { Text("Живые деревья, семена и накопленные поколения будут заменены новой начальной популяцией. Скачанные JSON-файлы останутся.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    val ok = onReset()
                    Toast.makeText(context, if (ok) "Симуляция перезапущена" else "Не удалось сохранить новую симуляцию", Toast.LENGTH_LONG).show()
                }) { Text("Перезапустить", color = MaterialTheme.colorScheme.error) }
            }, dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Отмена") } })
    }
}