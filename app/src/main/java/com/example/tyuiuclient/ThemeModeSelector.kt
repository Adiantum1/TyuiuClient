package com.example.tyuiuclient

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ThemeModeSelector(selected: AppThemeMode, onChange: (AppThemeMode) -> Unit) {
    val modes = AppThemeMode.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = mode == selected,
                onClick = { onChange(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                icon = {},
                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) }
            )
        }
    }
}