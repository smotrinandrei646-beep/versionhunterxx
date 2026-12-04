package com.versionhunterx.app

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(preferences: SharedPreferences) {
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(SettingsCatalog.categories.first().title) }
    var revision by remember { mutableIntStateOf(0) }

    val filtered = remember(query) {
        SettingsCatalog.categories.mapNotNull { category ->
            val matches = category.items.filter { item ->
                item.title.contains(query, ignoreCase = true) ||
                    category.title.contains(query, ignoreCase = true)
            }
            if (matches.isEmpty()) null else category.copy(items = matches)
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(22.dp))
        Text("VersionHunterX", fontSize = 27.sp, color = MaterialTheme.colorScheme.primary)
        Text("Настройки приложения · 13.50", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = "Поиск настроек")
                Spacer(Modifier.padding(4.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    decorationBox = { inner ->
                        if (query.isEmpty()) Text("Найти среди 270 настроек…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Все разделы", modifier = Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = {
                preferences.edit().apply {
                    SettingsCatalog.all.forEach { remove(it.id) }
                    apply()
                }
                revision++
            }) { Text("Сбросить всё") }
        }
        Text("Включено: ${SettingsCatalog.all.count { preferences.getBoolean(it.id, false) }} / 270",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filtered, key = { it.title }) { category ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(category.title, style = MaterialTheme.typography.titleMedium)
                                Text("${category.items.size} параметров", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                expanded = if (expanded == category.title) "" else category.title
                            }) { Text(if (expanded == category.title || query.isNotBlank()) "Свернуть" else "Открыть") }
                        }
                        if (expanded == category.title || query.isNotBlank()) {
                            Divider()
                            category.items.forEach { item ->
                                key(item.id, revision) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(item.title, style = MaterialTheme.typography.bodyMedium)
                                            Text(item.description, style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Checkbox(
                                            checked = preferences.getBoolean(item.id, false),
                                            onCheckedChange = { enabled ->
                                                preferences.edit().putBoolean(item.id, enabled).apply()
                                                revision++
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
