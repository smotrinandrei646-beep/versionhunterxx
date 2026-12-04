package com.versionhunterx.app

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.net.URLEncoder

data class QuickModShortcut(val title: String, val query: String, val provider: String)

private val defaultModShortcuts = listOf(
    QuickModShortcut("Minecraft моды", "Minecraft", "Modrinth"),
    QuickModShortcut("Моды для офлайн-игр", "Android offline game mods", "Google"),
    QuickModShortcut("5play: Minecraft", "Minecraft", "5play"),
    QuickModShortcut("Темы и оформление", "Android themes customization", "GitHub")
)

private val modProviders = listOf("5play", "GitHub", "Modrinth", "CurseForge", "Google")

fun loadQuickModShortcuts(preferences: android.content.SharedPreferences): List<QuickModShortcut> {
    val saved = preferences.getStringSet("quick_mod_shortcuts", null)
    if (saved == null) return defaultModShortcuts
    return saved.mapNotNull { raw ->
        val parts = raw.split("::", limit = 3)
        if (parts.size == 3 && parts.all { it.isNotBlank() }) QuickModShortcut(parts[0], parts[1], parts[2]) else null
    }.sortedBy { it.title.lowercase() }
}

fun saveQuickModShortcuts(preferences: android.content.SharedPreferences, shortcuts: List<QuickModShortcut>) {
    preferences.edit().putStringSet(
        "quick_mod_shortcuts",
        shortcuts.map { "${it.title}::${it.query}::${it.provider}" }.toSet()
    ).apply()
}

fun openModSearch(context: android.content.Context, query: String, provider: String = "5play") {
    if (query.isBlank()) {
        Toast.makeText(context, "Сначала введи название приложения или игры", Toast.LENGTH_SHORT).show()
        return
    }
    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
    val url = when (provider) {
        "5play" -> "https://www.google.com/search?q=site%3A5play.ai+$encoded"
        "GitHub" -> "https://github.com/search?q=$encoded+mod&type=repositories"
        "Modrinth" -> "https://modrinth.com/mods?q=$encoded"
        "CurseForge" -> "https://www.curseforge.com/search?class=mods&page=1&pageSize=20&search=$encoded"
        else -> "https://www.google.com/search?q=$encoded+android+mods"
    }
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(context, "Не удалось открыть поиск", Toast.LENGTH_SHORT).show() }
}

@Composable
fun QuickModSearchPanel(preferences: android.content.SharedPreferences) {
    val context = LocalContext.current
    var query by remember { mutableStateOf(preferences.getString("mod_search_query", "").orEmpty()) }
    var provider by remember { mutableStateOf(preferences.getString("mod_search_provider", "5play") ?: "5play") }
    val shortcuts = remember { loadQuickModShortcuts(preferences) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text("Быстрая панель модов", style = MaterialTheme.typography.titleMedium)
            Text("Поиск откроется в браузере на выбранном сайте.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    preferences.edit().putString("mod_search_query", it).apply()
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Название игры или приложения") }
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                modProviders.forEach { item ->
                    FilterChip(
                        selected = provider == item,
                        onClick = {
                            provider = item
                            preferences.edit().putString("mod_search_provider", item).apply()
                        },
                        label = { Text(item) }
                    )
                }
            }
            Button(onClick = { openModSearch(context, query, provider) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Search, null)
                Spacer(Modifier.width(6.dp))
                Text("Искать модификации")
            }
            if (shortcuts.isNotEmpty()) {
                Text("Быстрые запросы", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    shortcuts.forEach { shortcut ->
                        AssistChip(
                            onClick = {
                                query = shortcut.query
                                provider = shortcut.provider
                                preferences.edit()
                                    .putString("mod_search_query", shortcut.query)
                                    .putString("mod_search_provider", shortcut.provider)
                                    .apply()
                                openModSearch(context, shortcut.query, shortcut.provider)
                            },
                            label = { Text(shortcut.title) }
                        )
                    }
                }
            }
            Text(
                "Сторонние модифицированные APK могут содержать вредоносный код или запрашивать лишние разрешения. Проверяй источник и разрешения; поиск не является проверкой безопасности.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
