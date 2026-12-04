package com.versionhunterx.app

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(preferences: SharedPreferences) {
    var revision by remember { mutableIntStateOf(0) }
    var showImport by remember { mutableStateOf(false) }
    var backupText by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val options = listOf(
        Triple("include_prereleases", "Показывать предварительные релизы", false),
        Triple("wifi_only", "Загружать только по Wi-Fi", true),
        Triple("save_history", "Сохранять историю поиска", true),
        Triple("notify_downloads", "Уведомления о завершении загрузки", true),
        Triple("show_architecture", "Показывать архитектуру из имени файла", true),
        Triple("show_release_notes", "Показывать заметки релиза", true)
    )
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Text("Настройки", style = MaterialTheme.typography.headlineMedium)
        Text("Параметры, которые действительно влияют на приложение.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
        key(revision) {
            options.forEach { (key, title, defaultValue) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f))
                    Switch(checked = preferences.getBoolean(key, defaultValue), onCheckedChange = {
                        preferences.edit().putBoolean(key, it).apply()
                        revision++
                    })
                }
                HorizontalDivider()
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("История поиска", style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { preferences.edit().remove("search_history").apply(); revision++ }) { Text("Очистить историю") }
        Text("Резервная копия", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Text("Копия содержит настройки, избранное, историю и сохранённые SHA-256. Данные остаются на устройстве, пока вы сами не скопируете JSON.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(
            onClick = {
                val json = VersionHunterBackup.export(preferences)
                clipboard.setText(AnnotatedString(json))
                Toast.makeText(context, "Резервная копия скопирована", Toast.LENGTH_LONG).show()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("Создать копию и скопировать JSON") }
        Button(onClick = { backupText = ""; showImport = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Восстановить из JSON")
        }
        Text("Восстановление объединяет данные с текущими. Существующее избранное не удаляется.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("Восстановление копии") },
            text = {
                Column {
                    Text("Вставьте JSON резервной копии VersionHunterX.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = backupText,
                        onValueChange = { backupText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5,
                        maxLines = 10,
                        placeholder = { Text("{ ... }") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { VersionHunterBackup.restore(preferences, backupText) }
                        .onSuccess { count ->
                            revision++
                            showImport = false
                            Toast.makeText(context, "Восстановлено параметров: $count", Toast.LENGTH_LONG).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "Не удалось восстановить копию", Toast.LENGTH_LONG).show()
                        }
                }, enabled = backupText.isNotBlank()) { Text("Восстановить") }
            },
            dismissButton = { TextButton(onClick = { showImport = false }) { Text("Отмена") } }
        )
    }
}
