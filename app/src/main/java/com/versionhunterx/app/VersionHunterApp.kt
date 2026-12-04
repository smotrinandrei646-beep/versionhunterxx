package com.versionhunterx.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

private val sourceNames = listOf("GitHub", "Codeberg", "GitLab", "F-Droid")
private const val PREFS_NAME = "versionhunterx_settings"

@Composable
fun VersionHunterApp(preferences: android.content.SharedPreferences) {
    var page by remember { mutableStateOf("Поиск") }
    val context = LocalContext.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                listOf("Обзор", "Поиск", "Избранное", "Загрузки", "Настройки").forEach { label ->
                    NavigationBarItem(
                        selected = page == label,
                        onClick = { page = label },
                        icon = { Icon(when (label) {
                            "Обзор" -> Icons.Default.Home
                            "Поиск" -> Icons.Default.Search
                            "Избранное" -> Icons.Default.Favorite
                            "Загрузки" -> Icons.Default.Download
                            else -> Icons.Default.Settings
                        }, contentDescription = label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        when (page) {
            "Обзор" -> DashboardScreen(preferences, onSearch = { page = "Поиск" }, onFavorites = { page = "Избранное" }, onDownloads = { page = "Загрузки" }, onSettings = { page = "Настройки" })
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
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(preferences.getString("last_query", "").orEmpty()) }
    var results by remember { mutableStateOf(emptyList<ApkRelease>()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var selectedSources by remember { mutableStateOf(preferences.getStringSet("selected_sources", sourceNames.toSet())?.toSet() ?: sourceNames.toSet()) }
    var days by remember { mutableIntStateOf(preferences.getInt("release_days", 0)) }
    var sort by remember { mutableStateOf(preferences.getString("sort_mode", "Дата") ?: "Дата") }
    var includePrereleases by remember { mutableStateOf(preferences.getBoolean("include_prereleases", false)) }
    var resultFilter by remember { mutableStateOf("") }
    var showSort by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(loadSearchHistory(preferences)) }

    fun runSearch(value: String) {
        if (value.isBlank()) { error = "Введите название приложения или owner/repo."; return }
        if (selectedSources.isEmpty()) { error = "Выберите хотя бы один источник."; return }
        query = value
        loading = true
        error = ""
        preferences.edit().putString("last_query", value)
            .putStringSet("selected_sources", selectedSources)
            .putBoolean("include_prereleases", includePrereleases)
            .putInt("release_days", days)
            .putString("sort_mode", sort).apply()
        scope.launch {
            try {
                results = ApkSearchRepository.search(value.trim(), selectedSources, includePrereleases)
                val old = preferences.getString("search_history", "").orEmpty().split("\n").filter { it.isNotBlank() }
                if (preferences.getBoolean("save_history", true)) {
                    history = (listOf(value.trim()) + old.filterNot { it.equals(value.trim(), true) }).take(30)
                    preferences.edit().putString("search_history", history.joinToString("\n")).apply()
                }
                if (results.isEmpty()) error = "APK в выбранных публичных релизах не найдены."
            } catch (e: Exception) {
                error = e.message ?: "Не удалось выполнить поиск."
            } finally { loading = false }
        }
    }

    val abiFilter = remember { mutableStateOf(preferences.getString("abi_filter", "Все") ?: "Все") }
    var compatibleOnly by remember { mutableStateOf(false) }
    val visible = remember(results, resultFilter, days, sort, abiFilter.value) {
        val cutoff = if (days > 0) System.currentTimeMillis() - days.toLong() * 86400000L else 0L
        val filtered = results.filter { apk ->
            val architecture = apkArchitecture(apk.fileName)
            (resultFilter.isBlank() || apk.fileName.contains(resultFilter, true) || apk.repository.contains(resultFilter, true) || apk.source.contains(resultFilter, true)) &&
                (cutoff == 0L || (apk.publishedAt.take(10).toLongDate() >= cutoff)) &&
                (abiFilter.value == "Все" || architecture == abiFilter.value || architecture == "Универсальный") &&
                (!compatibleOnly || isCompatibleWithDevice(apk.fileName))
        }
        when (sort) {
            "Размер ↓" -> filtered.sortedByDescending { it.sizeBytes }
            "Размер ↑" -> filtered.sortedBy { it.sizeBytes }
            "Название" -> filtered.sortedBy { it.fileName.lowercase(Locale.ROOT) }
            "Источник" -> filtered.sortedBy { it.source }
            "Звёзды ↓" -> filtered.sortedByDescending { it.stars }
            else -> filtered.sortedByDescending { it.publishedAt }
        }
    }
    val csvFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                val output = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Не удалось открыть файл для записи.")
                output.bufferedWriter(Charsets.UTF_8).use { it.write(buildApkCsv(visible)) }
            }.onSuccess {
                Toast.makeText(context, "CSV-файл сохранён", Toast.LENGTH_LONG).show()
            }.onFailure {
                Toast.makeText(context, it.message ?: "Не удалось сохранить CSV", Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(16.dp))
        if (preferences.getBoolean("appearance_logo", true)) Text("✦ VersionHunterX", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) else Text("Поиск APK", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Поиск APK из релизов и отдельный каталог модификаций", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (preferences.getBoolean("modded_search_enabled", false)) {
            Spacer(Modifier.height(12.dp))
            QuickModSearchPanel(preferences)
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Название приложения или owner/repo") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, "Очистить") } }
        )
        Spacer(Modifier.height(8.dp))
        Text("Источники", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            sourceNames.forEach { source ->
                FilterChip(
                    selected = source in selectedSources,
                    onClick = { selectedSources = if (source in selectedSources) selectedSources - source else selectedSources + source },
                    label = { Text(source) }
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = includePrereleases, onClick = { includePrereleases = !includePrereleases }, label = { Text("Beta / pre-release") })
            Spacer(Modifier.width(8.dp))
            Box {
                OutlinedButton(onClick = { showSort = true }) { Icon(Icons.Default.Sort, null); Spacer(Modifier.width(5.dp)); Text(sort) }
                DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                    listOf("Дата", "Размер ↓", "Размер ↑", "Название", "Источник", "Звёзды ↓").forEach { option ->
                        DropdownMenuItem(text = { Text(option) }, onClick = { sort = option; showSort = false })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Период:", style = MaterialTheme.typography.labelMedium)
            listOf(0, 30, 90, 365).forEach { value ->
                TextButton(onClick = { days = value }) {
                    Text(if (value == 0) "Все" else "$value дн.", color = if (days == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        OutlinedTextField(
            value = resultFilter, onValueChange = { resultFilter = it }, modifier = Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Фильтр по найденным APK") },
            leadingIcon = { Icon(Icons.Default.FilterList, null) }
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Все", "Универсальный", "ARM64", "ARMv7", "x86_64", "x86").forEach { architecture ->
                FilterChip(
                    selected = abiFilter.value == architecture,
                    onClick = {
                        abiFilter.value = architecture
                        preferences.edit().putString("abi_filter", architecture).apply()
                    },
                    label = { Text(architecture) }
                )
            }
        }
        FilterChip(
            selected = compatibleOnly,
            onClick = { compatibleOnly = !compatibleOnly },
            label = { Text("Для моего устройства") },
            leadingIcon = { Icon(Icons.Default.PhoneAndroid, null) }
        )
        Button(onClick = { runSearch(query) }, modifier = Modifier.fillMaxWidth(), enabled = !loading) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Найти APK") }
        }
        if (history.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                history.take(5).forEach { item ->
                    AssistChip(onClick = { query = item; runSearch(item) }, label = { Text(item, maxLines = 1) })
                }
            }
        }
        if (error.isNotBlank()) Text(error, Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.error)
        if (visible.isNotEmpty()) {
            val totalSize = visible.sumOf { it.sizeBytes }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Найдено: ${visible.size} APK · ${formatSize(totalSize)}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(buildApkCsv(visible)))
                    Toast.makeText(context, "CSV скопирован · ${visible.size} строк", Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Default.TableView, null); Spacer(Modifier.width(4.dp)); Text("CSV") }
                TextButton(onClick = { csvFileLauncher.launch("VersionHunterX-results.csv") }) {
                    Icon(Icons.Default.Save, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Файл")
                }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(visible, key = { it.downloadUrl }) { apk -> ApkCard(apk, preferences) }
        }
    }
}

@Composable
private fun ApkCard(apk: ApkRelease, preferences: android.content.SharedPreferences) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val key = "favorite_${apk.downloadUrl.hashCode()}"
    var favorite by remember(apk.downloadUrl) { mutableStateOf(preferences.getBoolean(key, false)) }
    var expanded by remember(apk.downloadUrl) { mutableStateOf(false) }
    val repositoryUrl = when (apk.source) {
        "GitHub" -> "https://github.com/${apk.repository}"
        "Codeberg" -> "https://codeberg.org/${apk.repository}"
        "GitLab" -> "https://gitlab.com/${apk.repository}"
        "F-Droid" -> "https://f-droid.org/packages/${apk.repository}/"
        else -> apk.downloadUrl
    }
    Card(shape = RoundedCornerShape(appearanceCardRadius(preferences)), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(appearanceCardPadding(preferences))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(apk.repository, fontWeight = FontWeight.Bold)
                    Text("${apk.source} · ${apk.version} · ${apk.publishedAt}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    favorite = !favorite
                    val edit = preferences.edit().putBoolean(key, favorite)
                    if (favorite) edit.putString("favorite_data_${apk.downloadUrl.hashCode()}", apk.toJson())
                    else edit.remove("favorite_data_${apk.downloadUrl.hashCode()}")
                    edit.apply()
                }) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Избранное", tint = MaterialTheme.colorScheme.primary) }
            }
            Text(apk.fileName, style = MaterialTheme.typography.bodyMedium)
            val metadata = "${formatSize(apk.sizeBytes)} · ★ ${apk.stars}" +
                if (preferences.getBoolean("show_architecture", true)) " · ${apkArchitecture(apk.fileName)}" else ""
            Text(metadata, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (apk.description.isNotBlank()) Text(apk.description, Modifier.padding(top = 6.dp), maxLines = 2, style = MaterialTheme.typography.bodySmall)
            if (expanded && preferences.getBoolean("show_release_notes", true) && apk.releaseNotes.isNotBlank()) Text(apk.releaseNotes, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Свернуть" else "Заметки релиза") }
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repositoryUrl))) }
                        .onFailure { Toast.makeText(context, "Не удалось открыть страницу источника.", Toast.LENGTH_SHORT).show() }
                }) { Text("Репозиторий") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    clipboard.setText(AnnotatedString(apk.downloadUrl))
                    Toast.makeText(context, "Ссылка скопирована", Toast.LENGTH_SHORT).show()
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("Ссылка")
                }
                OutlinedButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, apk.downloadUrl)
                    context.startActivity(Intent.createChooser(share, "Поделиться APK"))
                }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Share, null); Spacer(Modifier.width(6.dp)); Text("Поделиться")
                }
            }
            Button(onClick = { enqueueApk(context, apk, preferences) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Download, null); Spacer(Modifier.width(8.dp)); Text("Скачать APK")
            }
        }
    }
}

@Composable
private fun FavoritesPage(preferences: android.content.SharedPreferences, modifier: Modifier = Modifier, onSearch: () -> Unit) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("favorite_") == true || key?.startsWith("favorite_data_") == true) revision++
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val favorites = remember(revision) {
        preferences.all.filter { (key, value) -> key.startsWith("favorite_data_") && value is String }
            .values.mapNotNull { runCatching { parseApkRelease(it as String) }.getOrNull() }
    }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Text("Избранное", style = MaterialTheme.typography.headlineMedium)
        if (favorites.isNotEmpty()) {
            FavoriteUpdatesPanel(favorites) { update -> enqueueApk(context, update, preferences) }
            Spacer(Modifier.height(10.dp))
        }
        if (favorites.isEmpty()) {
            Text("Здесь будут сохранённые APK.", Modifier.padding(top = 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onSearch, Modifier.padding(top = 12.dp)) { Text("Перейти к поиску") }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) { items(favorites, key = { it.downloadUrl }) { ApkCard(it, preferences) } }
    }
}

private data class DownloadRow(val id: Long, val title: String, val status: Int, val downloaded: Long, val total: Long)

@Composable
private fun DownloadsPage(context: Context, modifier: Modifier = Modifier) {
    val preferences = remember { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    val clipboard = LocalClipboardManager.current
    var revision by remember { mutableIntStateOf(0) }
    var downloads by remember { mutableStateOf(emptyList<DownloadRow>()) }
    fun refresh() {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query())
        val rows = mutableListOf<DownloadRow>()
        cursor.use {
            val idCol = it.getColumnIndex(DownloadManager.COLUMN_ID)
            val titleCol = it.getColumnIndex(DownloadManager.COLUMN_TITLE)
            val statusCol = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val soFarCol = it.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val totalCol = it.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            while (it.moveToNext()) rows += DownloadRow(it.getLong(idCol), it.getString(titleCol) ?: "APK",
                it.getInt(statusCol), it.getLong(soFarCol), it.getLong(totalCol))
        }
        downloads = rows
    }
    DisposableEffect(preferences) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key?.startsWith("download_sha256_") == true) revision++
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    LaunchedEffect(Unit) { refresh() }
    val hashes = remember(revision) {
        preferences.all.entries.filter { it.key.startsWith("download_sha256_") && it.value is String }
            .sortedByDescending { it.key.removePrefix("download_sha256_").toLongOrNull() ?: 0L }
    }
    Column(modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Загрузки", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { refresh(); revision++ }) { Icon(Icons.Default.Refresh, "Обновить") }
        }
        ApkToolsPanel()
        Spacer(Modifier.height(8.dp))
        if (downloads.isEmpty()) Text("Загрузок пока нет.", Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(downloads, key = { it.id }) { row ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(row.title, fontWeight = FontWeight.SemiBold)
                        Text(downloadStatus(row.status, row.downloaded, row.total), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (row.total > 0 && row.status == DownloadManager.STATUS_RUNNING) LinearProgressIndicator(progress = { row.downloaded.toFloat() / row.total.toFloat() }, Modifier.fillMaxWidth().padding(top = 8.dp))
                        Row {
                            if (row.status == DownloadManager.STATUS_SUCCESSFUL) TextButton(onClick = {
                                val uri = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(row.id)
                                if (uri != null) runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                                }.onFailure { Toast.makeText(context, "Не удалось открыть APK.", Toast.LENGTH_SHORT).show() }
                            }) { Text("Открыть") }
                            if (row.status == DownloadManager.STATUS_RUNNING || row.status == DownloadManager.STATUS_PENDING) TextButton(onClick = {
                                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(row.id); refresh()
                            }) { Text("Отменить") }
                            TextButton(onClick = {
                                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(row.id)
                                refresh()
                            }) { Text("Удалить") }
                        }
                    }
                }
            }
        }
        Text("SHA-256", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
        if (hashes.isEmpty()) Text("Хеш появится после успешной загрузки.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hashes, key = { it.key }) { entry ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Загрузка #${entry.key.removePrefix("download_sha256_")}", style = MaterialTheme.typography.labelMedium)
                        Text(entry.value as String, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(entry.value as String))
                            Toast.makeText(context, "SHA-256 скопирован", Toast.LENGTH_SHORT).show()
                        }) { Icon(Icons.Default.ContentCopy, null); Spacer(Modifier.width(6.dp)); Text("Копировать") }
                        TextButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.virustotal.com/gui/search/${entry.value}")))
                        }) { Text("Найти хеш на VirusTotal") }
                    }
                }
            }
        }
        Text("SHA-256 подтверждает идентичность файла, но не является антивирусной проверкой.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}

private fun enqueueApk(context: Context, apk: ApkRelease, preferences: android.content.SharedPreferences) {
    try {
        val wifiOnly = preferences.getBoolean("wifi_only", true)
        val request = DownloadManager.Request(Uri.parse(apk.downloadUrl))
            .setTitle(apk.fileName)
            .setDescription("VersionHunterX · ${apk.repository}")
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, safeFileName(apk.fileName))
            .setAllowedOverMetered(!wifiOnly)
            .setAllowedOverRoaming(false)
        val id = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
        Toast.makeText(context, "Загрузка добавлена · #$id", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        Toast.makeText(context, e.message ?: "Ошибка загрузки", Toast.LENGTH_LONG).show()
    }
}

private fun isCompatibleWithDevice(fileName: String): Boolean {
    val architecture = apkArchitecture(fileName)
    if (architecture == "Универсальный" || architecture == "Не указана") return true
    val supported = android.os.Build.SUPPORTED_ABIS.map { it.lowercase(Locale.ROOT) }
    return when (architecture) {
        "ARM64" -> supported.any { it.contains("arm64") || it.contains("aarch64") }
        "ARMv7" -> supported.any { it.contains("armeabi-v7a") || it == "armv7" }
        "x86_64" -> supported.any { it.contains("x86_64") }
        "x86" -> supported.any { it == "x86" || it == "i686" }
        else -> true
    }
}


private fun buildApkCsv(apks: List<ApkRelease>): String {
    val header = listOf("Источник", "Репозиторий", "Версия", "Дата", "Файл", "Размер_байт", "Архитектура", "Ссылка")
    val rows = apks.map { apk ->
        listOf(apk.source, apk.repository, apk.version, apk.publishedAt, apk.fileName,
            apk.sizeBytes.toString(), apkArchitecture(apk.fileName), apk.downloadUrl)
    }
    return (listOf(header) + rows).joinToString("\n") { row ->
        row.joinToString(",") { csvCell(it) }
    }
}

private fun csvCell(value: String): String = "\"" + value.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ") + "\""

private fun apkArchitecture(fileName: String): String {
    val name = fileName.lowercase(Locale.ROOT)
    return when {
        listOf("universal", "all-abi", "all_arch", "noarch").any { it in name } -> "Универсальный"
        listOf("arm64", "aarch64", "arm64-v8a").any { it in name } -> "ARM64"
        listOf("armeabi-v7a", "armv7", "arm32").any { it in name } -> "ARMv7"
        listOf("x86_64", "x64").any { it in name } -> "x86_64"
        listOf("x86", "i686").any { it in name } -> "x86"
        else -> "Не указана"
    }
}

private fun safeFileName(value: String): String = value.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "download.apk" }

private fun ApkRelease.toJson(): String = org.json.JSONObject()
    .put("repository", repository).put("description", description).put("stars", stars)
    .put("version", version).put("publishedAt", publishedAt).put("fileName", fileName)
    .put("downloadUrl", downloadUrl).put("sizeBytes", sizeBytes).put("releaseNotes", releaseNotes)
    .put("source", source).put("prerelease", prerelease).toString()

private fun parseApkRelease(raw: String): ApkRelease = org.json.JSONObject(raw).let { json ->
    ApkRelease(json.optString("repository"), json.optString("description"), json.optInt("stars"),
        json.optString("version"), json.optString("publishedAt"), json.optString("fileName"),
        json.optString("downloadUrl"), json.optLong("sizeBytes"), json.optString("releaseNotes"),
        json.optString("source", "GitHub"), json.optBoolean("prerelease"))
}

private fun loadSearchHistory(preferences: android.content.SharedPreferences): List<String> =
    preferences.getString("search_history", "").orEmpty().split("\n").filter { it.isNotBlank() }.distinct()

private fun downloadStatus(status: Int, done: Long, total: Long): String = when (status) {
    DownloadManager.STATUS_PENDING -> "Ожидает загрузки"
    DownloadManager.STATUS_RUNNING -> "Загружается · ${formatSize(done)} / ${formatSize(total)}"
    DownloadManager.STATUS_PAUSED -> "Приостановлено"
    DownloadManager.STATUS_SUCCESSFUL -> "Загрузка завершена"
    DownloadManager.STATUS_FAILED -> "Ошибка загрузки"
    else -> "Статус неизвестен"
}

private fun String.toLongDate(): Long = runCatching {
    java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(this)?.time ?: 0L
}.getOrDefault(0L)

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024))
    else -> "${bytes / 1024} KB"
}
