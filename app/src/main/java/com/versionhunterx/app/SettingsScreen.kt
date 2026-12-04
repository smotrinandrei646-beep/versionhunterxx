package com.versionhunterx.app

import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    var showShortcuts by remember { mutableStateOf(false) }
    var backupText by remember { mutableStateOf("") }
    var shortcutTitle by remember { mutableStateOf("") }
    var shortcutQuery by remember { mutableStateOf("") }
    var shortcutProvider by remember { mutableStateOf("5play") }
    var providerExpanded by remember { mutableStateOf(false) }
    var shortcuts by remember { mutableStateOf(loadQuickModShortcuts(preferences)) }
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
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("Настройки", style = MaterialTheme.typography.headlineMedium)
        Text("Параметры, которые действительно влияют на приложение.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
        AppUpdaterSection()
        Spacer(Modifier.height(18.dp))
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
        Spacer(Modifier.height(18.dp))
        AppearanceCustomizationPanel(preferences)
        Spacer(Modifier.height(18.dp))
        Text("Модифицированные версии", style = MaterialTheme.typography.titleLarge)
        Text("Отдельная быстрая панель для поиска игровых модов и изменённых версий на внешних сайтах.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Включить режим модификаций")
                Text("Показывать панель на экране поиска", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
                checked = preferences.getBoolean("modded_search_enabled", false),
                onCheckedChange = { preferences.edit().putBoolean("modded_search_enabled", it).apply(); revision++ }
            )
        }
        OutlinedButton(onClick = { shortcuts = loadQuickModShortcuts(preferences); showShortcuts = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Настроить быструю панель · ${shortcuts.size}")
        }
        Text("Поиск открывает выбранный сайт в браузере. VersionHunterX не скачивает модифицированные файлы напрямую и не подтверждает их безопасность.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(18.dp))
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
        Spacer(Modifier.height(8.dp))
        BackupFileActions(preferences)
        Text("Восстановление объединяет данные с текущими. Существующее избранное не удаляется.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
    if (showShortcuts) {
        AlertDialog(
            onDismissRequest = { showShortcuts = false },
            title = { Text("Быстрая панель") },
            text = {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                    Text("Сохранённые запросы")
                    shortcuts.forEach { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.bodyMedium)
                                Text("${item.query} · ${item.provider}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                shortcuts = shortcuts - item
                                saveQuickModShortcuts(preferences, shortcuts)
                            }) { Text("Удалить") }
                        }
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("Добавить запрос", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(shortcutTitle, { shortcutTitle = it }, label = { Text("Название кнопки") }, singleLine = true)
                    OutlinedTextField(shortcutQuery, { shortcutQuery = it }, label = { Text("Что искать") }, singleLine = true)
                    Box {
                        OutlinedButton(onClick = { providerExpanded = true }) { Text("Источник: $shortcutProvider") }
                        DropdownMenu(expanded = providerExpanded, onDismissRequest = { providerExpanded = false }) {
                            listOf("5play", "GitHub", "Modrinth", "CurseForge", "Google").forEach { provider ->
                                DropdownMenuItem(text = { Text(provider) }, onClick = { shortcutProvider = provider; providerExpanded = false })
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val title = shortcutTitle.trim()
                            val query = shortcutQuery.trim()
                            if (title.isNotEmpty() && query.isNotEmpty()) {
                                shortcuts = (shortcuts + QuickModShortcut(title, query, shortcutProvider)).distinctBy { it.title.lowercase() }
                                saveQuickModShortcuts(preferences, shortcuts)
                                shortcutTitle = ""
                                shortcutQuery = ""
                            }
                        },
                        enabled = shortcutTitle.isNotBlank() && shortcutQuery.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Добавить кнопку") }
                }
            },
            confirmButton = { TextButton(onClick = { showShortcuts = false }) { Text("Готово") } },
            dismissButton = { TextButton(onClick = {
                shortcuts = loadQuickModShortcuts(preferences)
                saveQuickModShortcuts(preferences, shortcuts)
                showShortcuts = false
            }) { Text("Закрыть") } }
        )
    }
    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("Восстановление копии") },
            text = {
                Column {
                    Text("Вставьте JSON резервной копии VersionHunterX.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = backupText, onValueChange = { backupText = it }, modifier = Modifier.fillMaxWidth(), minLines = 5, maxLines = 10, placeholder = { Text("{ ... }") })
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
                        .onFailure { Toast.makeText(context, it.message ?: "Не удалось восстановить копию", Toast.LENGTH_LONG).show() }
                }, enabled = backupText.isNotBlank()) { Text("Восстановить") }
            },
            dismissButton = { TextButton(onClick = { showImport = false }) { Text("Отмена") } }
        )
    }
}
