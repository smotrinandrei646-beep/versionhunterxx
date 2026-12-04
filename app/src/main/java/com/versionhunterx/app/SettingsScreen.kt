package com.versionhunterx.app

import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(preferences: SharedPreferences) {
    var revision by remember { mutableIntStateOf(0) }
    val options = listOf(
        Triple("include_prereleases", "Показывать предварительные релизы", false),
        Triple("wifi_only", "Загружать только по Wi-Fi", true),
        Triple("save_history", "Сохранять историю поиска", true),
        Triple("notify_downloads", "Уведомления о завершении загрузки", true),
        Triple("show_architecture", "Показывать архитектуру APK", true),
        Triple("confirm_download", "Подтверждать загрузку APK", false),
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
        Text("Фильтры поиска", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        Text("Архитектура и сортировка сохраняются автоматически на экране поиска.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("История поиска", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        TextButton(onClick = { preferences.edit().remove("search_history").apply(); revision++ }) { Text("Очистить историю") }
        Text("Избранное и контрольные суммы загрузок не удаляются при сбросе этих параметров.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
