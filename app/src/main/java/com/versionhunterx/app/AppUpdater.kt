package com.versionhunterx.app

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private data class AppUpdate(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val sizeBytes: Long
)

private fun versionParts(value: String): List<Int>? {
    val match = Regex("\\d+(?:\\.\\d+){1,3}").find(value) ?: return null
    return match.value.split(".").mapNotNull { it.toIntOrNull() }
}

private fun compareVersions(first: String, second: String): Int {
    val a = versionParts(first) ?: return -1
    val b = versionParts(second) ?: return 1
    for (index in 0 until maxOf(a.size, b.size)) {
        val difference = a.getOrElse(index) { 0 }.compareTo(b.getOrElse(index) { 0 })
        if (difference != 0) return difference
    }
    return 0
}

private fun fetchLatestAppUpdate(): AppUpdate? {
    val connection = URL("https://api.github.com/repos/smotrinandrei646-beep/versionhunterxx/releases?per_page=50").openConnection() as HttpURLConnection
    connection.requestMethod = "GET"
    connection.connectTimeout = 15000
    connection.readTimeout = 15000
    connection.setRequestProperty("Accept", "application/vnd.github+json")
    connection.setRequestProperty("User-Agent", "VersionHunterX-Updater")
    try {
        val response = connection.inputStream.bufferedReader().use { it.readText() }
        val releases = JSONArray(response)
        val candidates = mutableListOf<AppUpdate>()
        for (index in 0 until releases.length()) {
            val release = releases.optJSONObject(index) ?: continue
            if (release.optBoolean("draft", false) || release.optBoolean("prerelease", false)) continue
            val tag = release.optString("tag_name")
            val title = release.optString("name")
            val version = if (versionParts(tag) != null) tag else title
            if (versionParts(version) == null || compareVersions(version, BuildConfig.VERSION_NAME) <= 0) continue
            val assets = release.optJSONArray("assets") ?: continue
            for (assetIndex in 0 until assets.length()) {
                val asset = assets.optJSONObject(assetIndex) ?: continue
                val fileName = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (fileName.endsWith(".apk", true) && url.startsWith("https://")) {
                    candidates += AppUpdate(
                        version = version.removePrefix("v").removePrefix("V"),
                        notes = release.optString("body").take(5000),
                        apkUrl = url,
                        apkName = fileName,
                        sizeBytes = asset.optLong("size", 0L)
                    )
                }
            }
        }
        return candidates.maxWithOrNull { first, second -> compareVersions(first.version, second.version) }
    } finally {
        connection.disconnect()
    }
}

@Composable
fun AppUpdaterSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Проверка GitHub Releases при открытии настроек.") }
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    fun checkForUpdates() {
        if (checking) return
        scope.launch {
            checking = true
            status = "Проверяем новые релизы GitHub…"
            try {
                val found = withContext(Dispatchers.IO) { fetchLatestAppUpdate() }
                update = found
                if (found != null) {
                    status = "Доступна новая версия " + found.version
                    showUpdateDialog = true
                } else {
                    status = "Установлена последняя версия · " + BuildConfig.VERSION_NAME
                }
            } catch (error: Exception) {
                status = "Не удалось проверить обновления. Проверьте подключение к интернету."
            } finally {
                checking = false
            }
        }
    }

    LaunchedEffect(Unit) { checkForUpdates() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Обновление приложения", style = MaterialTheme.typography.titleMedium)
                    Text("Текущая версия: " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(status, modifier = Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (checking) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp))
            OutlinedButton(
                onClick = { checkForUpdates() },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            ) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Проверить обновления")
            }
        }
    }

    if (showUpdateDialog && update != null) {
        val available = update!!
        AlertDialog(
            onDismissRequest = { showUpdateDialog = false },
            title = { Text("Доступна VersionHunterX " + available.version) },
            text = {
                Column {
                    Text(if (available.notes.isBlank()) "Новая версия опубликована в GitHub Releases." else available.notes)
                    Spacer(Modifier.height(10.dp))
                    Text("APK: " + available.apkName, style = MaterialTheme.typography.bodySmall)
                    if (available.sizeBytes > 0) {
                        Text("Размер: " + android.text.format.Formatter.formatShortFileSize(context, available.sizeBytes), style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Файл загрузится через системный загрузчик Android. Установка начнётся только после вашего подтверждения.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        val request = DownloadManager.Request(Uri.parse(available.apkUrl))
                            .setTitle("VersionHunterX " + available.version)
                            .setDescription("Обновление приложения")
                            .setMimeType("application/vnd.android.package-archive")
                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "VersionHunterX-" + available.version + ".apk")
                            .setAllowedOverMetered(true)
                            .setAllowedOverRoaming(false)
                        val id = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                        context.getSharedPreferences("versionhunterx_settings", Context.MODE_PRIVATE)
                            .edit().putLong("app_update_download_id", id).apply()
                        android.widget.Toast.makeText(context, "Обновление загружается. Откройте уведомление после завершения.", android.widget.Toast.LENGTH_LONG).show()
                        showUpdateDialog = false
                    } catch (error: Exception) {
                        android.widget.Toast.makeText(context, error.message ?: "Не удалось начать загрузку", android.widget.Toast.LENGTH_LONG).show()
                    }
                }) { Text("Скачать обновление") }
            },
            dismissButton = { TextButton(onClick = { showUpdateDialog = false }) { Text("Позже") } }
        )
    }
}
