package com.example.tyuiuclient

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * In-memory snapshot of an account's loaded data so switching between saved profiles
 * happens instantaneously (0 ms, no loading screen, no state reset).
 */
data class AccountStateSnapshot(
    val schedule: List<DaySchedule> = emptyList(),
    val scheduleTitle: String = "Расписание",
    val scheduleDiff: ScheduleDiffData? = null,
    val courses: List<CourseItem> = emptyList(),
    val gradesOverview: List<CourseGradeOverview> = emptyList(),
    val upcomingEvents: List<UpcomingEvent> = emptyList(),
    val portfolio: PortfolioData? = null
)

class AccountStateCache {
    private val map = mutableMapOf<String, AccountStateSnapshot>()

    fun put(accountId: String, snapshot: AccountStateSnapshot) {
        if (accountId.isNotBlank()) {
            map[accountId] = snapshot
        }
    }

    fun get(accountId: String): AccountStateSnapshot? = map[accountId]

    fun remove(accountId: String) {
        map.remove(accountId)
    }

    fun clear() {
        map.clear()
    }
}

fun scheduleCacheFileForAccount(context: Context, accountId: String): File {
    val safeHash = accountId.ifBlank { "default" }.hashCode().toUInt().toString(16)
    return File(context.filesDir, "schedule_cache_$safeHash.xlsx")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSwitcherSheet(
    accounts: List<SavedAccount>,
    activeAccountId: String,
    avatarVersion: Long,
    onDismiss: () -> Unit,
    onSwitchAccount: (SavedAccount) -> Unit,
    onAddAccountClick: () -> Unit,
    onRemoveAccount: (SavedAccount) -> Unit
) {
    val palette = LocalAppPalette.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = if (MaterialTheme.colorScheme.surface.luminance() > 0.45f) MaterialTheme.colorScheme.surface else Color(0xFF111722),
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Быстрая смена аккаунта",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Переключение мгновенное — расписание, курсы и оценки кэшируются для каждого профиля.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(4.dp))

            accounts.forEach { acc ->
                val isActive = acc.id == activeAccountId
                GlassCard(
                    shape = RoundedCornerShape(16.dp),
                    tintAlpha = if (isActive) 0.65f else 0.40f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSwitchAccount(acc)
                            onDismiss()
                        }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccountAvatar(
                            accountId = acc.id,
                            initials = acc.initials,
                            avatarVersion = avatarVersion,
                            size = 40.dp,
                            isActive = isActive
                        )

                        Spacer(Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = acc.displayTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = listOfNotNull(
                                    acc.group.takeIf { it.isNotBlank() },
                                    acc.login
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isActive) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Активный",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        } else if (accounts.size > 1) {
                            IconButton(onClick = { onRemoveAccount(acc) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Удалить профиль",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onAddAccountClick()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Добавить аккаунт")
            }
        }
    }
}

@Composable
fun AddAccountDialog(
    isLoading: Boolean,
    errorText: String?,
    onDismiss: () -> Unit,
    onSubmit: (login: String, password: String) -> Unit
) {
    var draftLogin by remember { mutableStateOf("") }
    var draftPassword by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = { Text("Добавить аккаунт ТИУ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = draftLogin,
                    onValueChange = { draftLogin = it },
                    label = { Text("Корпоративный email") },
                    placeholder = { Text("ivanov@std.tyuiu.ru") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draftPassword,
                    onValueChange = { draftPassword = it },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(
                        text = errorText,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && draftLogin.isNotBlank() && draftPassword.isNotBlank(),
                onClick = { onSubmit(draftLogin.trim(), draftPassword) }
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Войти и добавить")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isLoading, onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
