package com.versionhunterx.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun VersionHunterApp(preferences: android.content.SharedPreferences) {
    var page by remember { mutableStateOf("Поиск") }
    val context = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                listOf("Поиск", "Избранное", "Загрузки", "Настройки").forEach { label ->
                    NavigationBarItem(
                        selected = page == label,
                        onClick = { page = label },
                        icon = {
                            Icon(when (label) {
                                "Поиск" -> Icons.Default.Search
                                "Избранное" -> Icons.Default.Favorite
                                "Загрузки" -> Icons.Default.Download
                                else -> Icons.Default.Settings
                            }, contentDescription = label)
                        },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        when (page) {
            "Поиск" -> SearchPage(preferences, Modifier.padding(padding))
            "Избранное" -> FavoritesPage(preferences, Modifier.padding(padding)) { page = "Поиск" }
            "Загрузки" -> DownloadsPage(context, Modifier.padding(padding))
            else -> SettingsScreen(preferences)
        }
    }
}

@Composable
private fun SearchPage(preferences: android.content.SharedPreferences, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<ApkRelease>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(18.dp))
        Text("VersionHunterX", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Находи приложения. Скачивай APK из релизов.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Название приложения или owner/repo") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Очистить") } }
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                if (query.isBlank()) { error = "Введите поисковый запрос."; return@Button }
                loading = true; error = ""
                preferences.edit().putString("last_query", query).apply()
                scope.launch {
                    try {
                        results = ApkSearchRepository.search(query)
                        if (results.isEmpty()) error = "APK в публичных релизах GitHub не найдены."
                    } catch (e: Exception) { error = e.message ?: "Не удалось выполнить поиск." }
                    loading = false
                }
            },
            modifier = Modifier.fillMaxWidth(), enabled = !loading
        ) { if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Найти APK") }
        if (error.isNotBlank()) Text(error, Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.error)
        if (!loading && results.isNotEmpty()) Text("Найдено APK: ${results.size}", Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.titleSmall)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(results, key = { it.downloadUrl }) { apk -> ApkCard(apk, preferences) }
        }
    }
}

@Composable
private fun ApkCard(apk: ApkRelease, preferences: android.content.SharedPreferences) {
    val context = LocalContext.current
    val key = "favorite_${apk.downloadUrl.hashCode()}"
    var favorite by remember(apk.downloadUrl) { mutableStateOf(preferences.getBoolean(key, false)) }
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(apk.repository, fontWeight = FontWeight.Bold)
                    Text("${apk.version} · ${apk.publishedAt}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    favorite = !favorite
                    preferences.edit().putBoolean(key, favorite).putString(
                        "favorite_data_${apk.downloadUrl.hashCode()}",
                        org.json.JSONObject()
                            .put("repository", apk.repository)
                            .put("description", apk.description)
                            .put("stars", apk.stars)
                            .put("version", apk.version)
                            .put("publishedAt", apk.publishedAt)
                            .put("fileName", apk.fileName)
                            .put("downloadUrl", apk.downloadUrl)
                            .put("sizeBytes", apk.sizeBytes)
                            .put("releaseNotes", apk.releaseNotes)
                            .toString()
                    ).apply()
                }) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Избранное", tint = MaterialTheme.colorScheme.primary) }
            }
            Text(apk.fileName, style = MaterialTheme.typography.bodyMedium)
            Text("${formatSize(apk.sizeBytes)} · ★ ${apk.stars}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (apk.description.isNotBlank()) Text(apk.description, Modifier.padding(top = 6.dp), maxLines = 2, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { enqueueApk(context, apk) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Download, null); Spacer(Modifier.width(6.dp)); Text("Скачать")
                }
                OutlinedButton(onClick = {
                    val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://www.virustotal.com/gui/search/${apk.downloadUrl}"))
                    context.startActivity(intent)
                }) { Text("VirusTotal") }
            }
        }
    }
}

@Composable
private fun FavoritesPage(preferences: android.content.SharedPreferences, modifier: Modifier = Modifier, onSearch: () -> Unit) {
    val favorites = remember(preferences.all) { preferences.all.filter { (key, _) -> key.startsWith("favorite_data_") && preferences.getBoolean("favorite_" + key.removePrefix("favorite_data_"), false) }.values.mapNotNull { raw ->
        try {
            val data = org.json.JSONObject(raw as String)
            ApkRelease(
                data.optString("repository"),
                data.optString("description"),
                data.optInt("stars"),
                data.optString("version"),
                data.optString("publishedAt"),
                data.optString("fileName"),
                data.optString("downloadUrl"),
                data.optLong("sizeBytes"),
                data.optString("releaseNotes")
            )
        } catch (_: Exception) { null }
    } }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Избранное", style = MaterialTheme.typography.headlineMedium)
        if (favorites.isEmpty()) {
            Text("Здесь будут сохранённые APK.", Modifier.padding(top = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onSearch, Modifier.padding(top = 12.dp)) { Text("Перейти к поиску") }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) { items(favorites) { ApkCard(it, preferences) } }
    }
}

@Composable
private fun DownloadsPage(context: Context, modifier: Modifier = Modifier) {
    val preferences = remember { context.getSharedPreferences("versionhunterx_settings", Context.MODE_PRIVATE) }
    val clipboard = LocalClipboardManager.current
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("download_sha256_") == true) revision++
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val hashes = remember(revision) {
        preferences.all.entries
            .filter { it.key.startsWith("download_sha256_") && it.value is String }
            .sortedByDescending { it.key.removePrefix("download_sha256_").toLongOrNull() ?: 0L }
    }

    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Загрузки", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Файлы скачиваются системным DownloadManager Android. После успешной загрузки приложение рассчитывает SHA-256.",
            Modifier.padding(top = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = {
            val intent = android.content.Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
            try {
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "Откройте приложение «Загрузки» устройства.", Toast.LENGTH_SHORT).show()
            }
        }, Modifier.padding(top = 14.dp)) {
            Icon(Icons.Default.FolderOpen, null)
            Spacer(Modifier.width(8.dp))
            Text("Открыть загрузки Android")
        }
        Spacer(Modifier.height(18.dp))
        Text("SHA-256 загруженных APK", style = MaterialTheme.typography.titleMedium)
        if (hashes.isEmpty()) {
            Text(
                "Пока нет рассчитанных контрольных сумм. Они появятся здесь после завершения загрузки.",
                Modifier.padding(top = 10.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                items(hashes, key = { it.key }) { entry ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(
                                "Загрузка #${entry.key.removePrefix("download_sha256_")}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                entry.value as String,
                                modifier = Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(entry.value as String))
                                Toast.makeText(context, "SHA-256 скопирован", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.ContentCopy, null)
                                Spacer(Modifier.width(6.dp))
                                Text("Копировать SHA-256")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun enqueueApk(context: Context, apk: ApkRelease) {
    try {
        val request = DownloadManager.Request(Uri.parse(apk.downloadUrl))
            .setTitle(apk.fileName)
            .setDescription("VersionHunterX · ${apk.repository}")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, apk.fileName)
            .setAllowedOverMetered(true).setAllowedOverRoaming(false)
        val id = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        Toast.makeText(context, "Загрузка добавлена · #${id}", Toast.LENGTH_LONG).show()
    } catch (e: Exception) { Toast.makeText(context, e.message ?: "Ошибка загрузки", Toast.LENGTH_LONG).show() }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
    else -> "${bytes / 1024} KB"
}
