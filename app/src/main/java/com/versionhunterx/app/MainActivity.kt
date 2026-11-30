package com.versionhunterx.app

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

private data class InstalledAppRow(val label: String, val packageName: String, val version: String, val launchIntent: Intent?)

private data class DownloadRow(val id: Long, val title: String, val status: Int, val downloaded: Long, val total: Long, val verification: String = "")

private data class AppRelease(
    val name: String,
    val version: String,
    val description: String,
    val date: String,
    val size: String,
    val stars: Int,
    val source: String,
    val downloadUrl: String,
    val pageUrl: String,
    val prerelease: Boolean = false,
    val changelog: String = "",
    val sha256: String = ""
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VersionHunterApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VersionHunterApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("vhx", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<AppRelease>()) }
    var loading by remember { mutableStateOf(false) }
    var downloadRows by remember { mutableStateOf(listOf<DownloadRow>()) }
    var message by remember { mutableStateOf("Ищите приложения и APK в открытых репозиториях") }
    var source by remember { mutableStateOf("Все источники") }
    var tab by remember { mutableStateOf(0) }
    var hidePre by remember { mutableStateOf(true) }
    var onlyRecent by remember { mutableStateOf("Любая дата") }
    var sort by remember { mutableStateOf("Дата") }
    var apkArch by remember { mutableStateOf(prefs.getString("apk_arch", "Любая архитектура") ?: "Любая архитектура") }
    var resultsLimit by remember { mutableStateOf(prefs.getInt("results_limit", 8)) }
    var favorites by remember { mutableStateOf(prefs.getStringSet("favorites", emptySet()) ?: emptySet()) }
    var favoriteItems by remember { mutableStateOf(loadFavoriteItems(prefs.getString("favorite_items", "[]") ?: "[]")) }
    var recents by remember { mutableStateOf(prefs.getStringSet("recent", emptySet())?.toList() ?: emptyList()) }
    var token by remember { mutableStateOf(prefs.getString("github_token", "") ?: "") }
    var showSettings by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf(prefs.getString("theme_mode", if (prefs.getBoolean("dark", true)) "dark" else "light") ?: "dark") }
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) { "light" -> false; "dark", "amoled" -> true; else -> systemDark }
    var wifiOnly by remember { mutableStateOf(prefs.getBoolean("wifi_only", false)) }
    var notificationsEnabled by remember { mutableStateOf(prefs.getBoolean("notifications_enabled", false)) }
    var notificationHours by remember { mutableStateOf(prefs.getInt("notification_hours", 12).coerceIn(6, 24)) }
    var installCandidate by remember { mutableStateOf<DownloadRow?>(null) }
    var installWarning by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf(listOf<InstalledAppRow>()) }
    var appFilter by remember { mutableStateOf("") }
    var updateChecking by remember { mutableStateOf(false) }
    var updateStatuses by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var searchRequestId by remember { mutableStateOf(0) }

    fun submitSearch(rawQuery: String) {
        val searchText = rawQuery.trim()
        if (searchText.isBlank()) {
            message = "Введите название приложения или owner/repo."
            return
        }
        query = searchText
        searchRequestId += 1
        val requestId = searchRequestId
        loading = true
        message = "Поиск по выбранным источникам…"
        scope.launch {
            try {
                val found = searchSources(searchText, source, token, apkArch, resultsLimit)
                if (requestId == searchRequestId) {
                    results = found
                    message = if (found.isEmpty()) "Не найдено опубликованных релизов с APK. Попробуйте другое название или архитектуру." else "Найдено APK-релизов: ${found.size}"
                    recents = (listOf(searchText) + recents).distinct().take(12)
                    prefs.edit().putStringSet("recent", recents.toSet()).apply()
                }
            } catch (error: Exception) {
                if (requestId == searchRequestId) {
                    message = when {
                        error.message?.contains("403") == true || error.message?.contains("rate limit", true) == true ->
                            "GitHub ограничил частоту запросов. Добавьте токен в настройках или попробуйте позже."
                        error.message?.contains("429") == true -> "Источник временно ограничил запросы. Попробуйте позже."
                        else -> "Ошибка поиска: ${error.message ?: "проверьте интернет"}"
                    }
                }
            } finally {
                if (requestId == searchRequestId) loading = false
            }
        }
    }

    LaunchedEffect(notificationsEnabled, notificationHours) {
        configureFavoriteUpdateWork(context, notificationsEnabled, notificationHours)
    }

    LaunchedEffect(tab) {
        if (tab == 3) {
            installedApps = withContext(Dispatchers.IO) { loadInstalledApps(context) }
        }
        if (tab == 2) {
            while (true) {
                downloadRows = withContext(Dispatchers.IO) { readDownloads(context) }
                kotlinx.coroutines.delay(1200)
            }
        }
    }

    val exportFavoritesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(saveFavoriteItems(favoriteItems).toByteArray(Charsets.UTF_8)) }
            message = "Избранное экспортировано."
        }.onFailure { message = "Ошибка экспорта: ${it.message}" }
    }
    val importFavoritesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Файл пуст")
            val imported = loadFavoriteItems(raw)
            favoriteItems = (favoriteItems + imported).distinctBy { it.pageUrl }.takeLast(300)
            favorites = favoriteItems.map { it.pageUrl }.toSet()
            prefs.edit().putStringSet("favorites", favorites).putString("favorite_items", saveFavoriteItems(favoriteItems)).apply()
            message = "Импортировано записей: ${imported.size}"
        }.onFailure { message = "Не удалось импортировать файл: ${it.message}" }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runCatching {
            val backup = JSONObject().apply {
                put("format", "VersionHunterX-backup-v1")
                put("favorites", saveFavoriteItems(favoriteItems))
                put("recent", org.json.JSONArray(recents))
                put("dark", dark)
                put("themeMode", themeMode)
                put("wifiOnly", wifiOnly)
                put("notificationsEnabled", notificationsEnabled)
                put("notificationHours", notificationHours)
                put("apkArch", apkArch)
                put("resultsLimit", resultsLimit)
                put("hidePre", hidePre)
                put("onlyRecent", onlyRecent)
                put("sort", sort)
            }
            context.contentResolver.openOutputStream(uri)?.use { it.write(backup.toString(2).toByteArray(Charsets.UTF_8)) }
                ?: error("Не удалось создать файл")
            message = "Резервная копия создана. GitHub-токен в неё не включён."
        }.onFailure { message = "Ошибка резервного копирования: ${it.message}" }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Не удалось прочитать файл")
            val backup = JSONObject(raw)
            require(backup.optString("format") == "VersionHunterX-backup-v1") { "Неподдерживаемый формат копии" }
            favoriteItems = loadFavoriteItems(backup.optString("favorites", "[]"))
            favorites = favoriteItems.map { it.pageUrl }.toSet()
            recents = backup.optJSONArray("recent")?.let { array -> (0 until array.length()).map { array.optString(it) } } ?: emptyList()
            themeMode = backup.optString("themeMode", if (backup.optBoolean("dark", true)) "dark" else "light")
            wifiOnly = backup.optBoolean("wifiOnly", false)
            notificationsEnabled = backup.optBoolean("notificationsEnabled", false)
            notificationHours = backup.optInt("notificationHours", 12).coerceIn(6, 24)
            apkArch = backup.optString("apkArch", "Любая архитектура")
            resultsLimit = backup.optInt("resultsLimit", 8).coerceIn(5, 30)
            hidePre = backup.optBoolean("hidePre", true)
            onlyRecent = backup.optString("onlyRecent", "Любая дата")
            sort = backup.optString("sort", "Дата")
            prefs.edit()
                .putString("favorite_items", saveFavoriteItems(favoriteItems))
                .putStringSet("favorites", favorites)
                .putStringSet("recent", recents.toSet())
                .putBoolean("dark", dark)
                .putString("theme_mode", themeMode)
                .putBoolean("wifi_only", wifiOnly)
                .putBoolean("notifications_enabled", notificationsEnabled)
                .putInt("notification_hours", notificationHours)
                .putString("apk_arch", apkArch)
                .putInt("results_limit", resultsLimit)
                .apply()
            message = "Резервная копия восстановлена. Текущий GitHub-токен сохранён отдельно."
        }.onFailure { message = "Не удалось восстановить копию: ${it.message}" }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            notificationsEnabled = true
            prefs.edit().putBoolean("notifications_enabled", true).apply()
            message = "Уведомления об обновлениях включены."
        } else {
            notificationsEnabled = false
            prefs.edit().putBoolean("notifications_enabled", false).apply()
            message = "Разрешите уведомления в настройках Android, чтобы получать сообщения об обновлениях."
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) query = spoken
    }

    val colors = when {
        themeMode == "material" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        themeMode == "amoled" -> darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFFD0BCFF),
            secondary = androidx.compose.ui.graphics.Color(0xFFCCC2DC),
            tertiary = androidx.compose.ui.graphics.Color(0xFFEFB8C8),
            background = androidx.compose.ui.graphics.Color.Black,
            surface = androidx.compose.ui.graphics.Color(0xFF050505)
        )
        dark -> darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFFC6A4FF),
            onPrimary = androidx.compose.ui.graphics.Color(0xFF241044),
            secondary = androidx.compose.ui.graphics.Color(0xFFE0B8FF),
            tertiary = androidx.compose.ui.graphics.Color(0xFFFFB8D2),
            background = androidx.compose.ui.graphics.Color(0xFF080711),
            surface = androidx.compose.ui.graphics.Color(0xFF12101D),
            surfaceVariant = androidx.compose.ui.graphics.Color(0xFF211B30),
            outline = androidx.compose.ui.graphics.Color(0xFF514663)
        )
        else -> lightColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFF7042C5),
            secondary = androidx.compose.ui.graphics.Color(0xFF8051C9),
            tertiary = androidx.compose.ui.graphics.Color(0xFFB04D83),
            background = androidx.compose.ui.graphics.Color(0xFFFAF7FF),
            surface = androidx.compose.ui.graphics.Color(0xFFFFFFFF),
            surfaceVariant = androidx.compose.ui.graphics.Color(0xFFF0EAF8)
        )
    }

    MaterialTheme(colorScheme = colors) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(
                                shape = RoundedCornerShape(15.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                            }
                            Column {
                                Text("VersionHunterX", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleLarge)
                                Text("APP DISCOVERY CENTER", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Tune, "Настройки")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 6.dp
                ) {
                    listOf("Поиск", "Избранное", "Загрузки", "Приложения").forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { tab = index },
                            icon = {
                                Icon(
                                    when (index) {
                                        0 -> Icons.Default.Search
                                        1 -> Icons.Default.Favorite
                                        2 -> Icons.Default.Download
                                        else -> Icons.Default.Apps
                                    }, label
                                )
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
                if (tab == 0) {
                    Spacer(Modifier.height(12.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(18.dp)) {
                            Text("ТВОЯ БИБЛИОТЕКА ПРИЛОЖЕНИЙ", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(5.dp))
                            Text("Найди свою\nследующую версию.", style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold, lineHeight = MaterialTheme.typography.headlineSmall.lineHeight)
                            Spacer(Modifier.height(5.dp))
                            Text("Ищи релизы, сравнивай версии и загружай APK из открытых источников.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        singleLine = true,
                        label = { Text("Что будем искать?") },
                        placeholder = { Text("Например: Minecraft, VLC или owner/repo") },
                        trailingIcon = {
                            Row {
                                IconButton(onClick = {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                    }
                                    runCatching { voiceLauncher.launch(intent) }.onFailure { message = "Голосовой ввод недоступен на устройстве" }
                                }) { Icon(Icons.Default.Mic, "Голосовой поиск") }
                                IconButton(onClick = { submitSearch(query) }) { Icon(Icons.Default.ArrowForward, "Искать") }
                            }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("БЫСТРЫЙ ПОИСК", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(vertical = 3.dp)) {
                        items(listOf("Minecraft", "VLC", "Firefox", "Telegram", "OBS Studio")) { quickQuery ->
                            AssistChip(
                                onClick = { submitSearch(quickQuery) },
                                label = { Text(quickQuery) },
                                leadingIcon = { Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                    }
                    Text(
                        "Показываются только APK, прикреплённые к опубликованным релизам.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        var expanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { expanded = true }) { Text(source) }
                            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                listOf("Все источники", "GitHub", "Мои репозитории", "Codeberg", "GitLab").forEach {
                                    DropdownMenuItem(text = { Text(it) }, onClick = { source = it; expanded = false })
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        var filterExpanded by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { filterExpanded = true }) { Text("Фильтры") }
                            DropdownMenu(expanded = filterExpanded, onDismissRequest = { filterExpanded = false }) {
                                DropdownMenuItem(text = { Text(if (hidePre) "✓ Скрывать пре-релизы" else "Скрывать пре-релизы") }, onClick = { hidePre = !hidePre })
                                listOf("Любая дата", "30 дней", "90 дней", "365 дней").forEach {
                                    DropdownMenuItem(text = { Text("Релизы: $it") }, onClick = { onlyRecent = it; filterExpanded = false })
                                }
                                listOf("Дата", "Имя", "Звёзды", "Размер").forEach {
                                    DropdownMenuItem(text = { Text("Сортировка: $it") }, onClick = { sort = it; filterExpanded = false })
                                }
                                listOf("Любая архитектура", "arm64-v8a", "armeabi-v7a", "x86_64", "universal").forEach {
                                    DropdownMenuItem(text = { Text("APK: $it") }, onClick = { apkArch = it; prefs.edit().putString("apk_arch", it).apply(); filterExpanded = false })
                                }
                            }
                        }
                    }
                    if (recents.isNotEmpty()) {
                        Text("Недавние запросы", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                            items(recents) { item ->
                                AssistChip(onClick = { submitSearch(item) }, label = { Text(item, maxLines = 1) })
                            }
                        }
                    }
                    if (source == "Мои репозитории" && token.isBlank()) Text("Чтобы открыть свои GitHub-репозитории, добавьте GitHub token в настройках.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text(message, style = MaterialTheme.typography.bodySmall)
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    val visible = results
                        .filter { !hidePre || !it.prerelease }
                        .filter {
                            val days = when (onlyRecent) { "30 дней" -> 30; "90 дней" -> 90; "365 дней" -> 365; else -> Int.MAX_VALUE }
                            days == Int.MAX_VALUE || ageInDays(it.date) <= days
                        }
                        .let { list -> when (sort) {
                            "Имя" -> list.sortedBy { it.name.lowercase() }
                            "Звёзды" -> list.sortedByDescending { it.stars }
                            "Размер" -> list.sortedByDescending { parseSizeBytes(it.size) }
                            else -> list.sortedByDescending { it.date }
                        } }
                    if (!loading && visible.isEmpty()) {
                        EmptyStateCard(
                            Icons.Default.SearchOff,
                            if (query.isBlank()) "Начни с поиска" else "Ничего не найдено",
                            if (query.isBlank()) "Введи название приложения или нажми один из быстрых запросов выше."
                            else "Попробуй другое название, проверь источник или сними часть фильтров."
                        )
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val columnCount = if (maxWidth >= 720.dp) 2 else 1
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columnCount),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                        gridItems(visible) { item ->
                            ReleaseCard(
                                item = item,
                                favorite = favorites.contains(item.pageUrl),
                                onFavorite = {
                                    if (favorites.contains(item.pageUrl)) {
                                        favorites = favorites - item.pageUrl
                                        favoriteItems = favoriteItems.filterNot { it.pageUrl == item.pageUrl }
                                    } else {
                                        favorites = favorites + item.pageUrl
                                        favoriteItems = (favoriteItems.filterNot { it.pageUrl == item.pageUrl } + item).takeLast(100)
                                    }
                                    prefs.edit()
                                        .putStringSet("favorites", favorites)
                                        .putString("favorite_items", saveFavoriteItems(favoriteItems))
                                        .apply()
                                },
                                onDownload = { startDownload(context, item, wifiOnly) },
                                onOpen = { openUrl(context, item.pageUrl) },
                                onShare = { shareUrl(context, item.pageUrl, item.name) }
                            )
                        }
                        }
                    }
                } else if (tab == 1) {
                    SectionHeading(Icons.Default.Favorite, "Избранное", "Твои сохранённые релизы и контроль новых версий")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { exportFavoritesLauncher.launch("VersionHunterX-favorites.json") }) { Text("Экспорт") }
                        OutlinedButton(onClick = { importFavoritesLauncher.launch(arrayOf("application/json", "text/*")) }) { Text("Импорт") }
                        Button(enabled = favoriteItems.isNotEmpty() && !updateChecking, onClick = {
                            scope.launch {
                                updateChecking = true
                                updateStatuses = withContext(Dispatchers.IO) { checkFavoriteUpdates(favoriteItems, token) }
                                updateChecking = false
                            }
                        }) { Text(if (updateChecking) "Проверка…" else "Обновления") }
                    }
                    updateStatuses.forEach { (url, status) ->
                        val appName = favoriteItems.firstOrNull { it.pageUrl == url }?.name ?: url
                        Text("$appName: $status", style = MaterialTheme.typography.bodySmall)
                    }
                    if (favoriteItems.isEmpty()) {
                        EmptyStateCard(Icons.Default.FavoriteBorder, "Пока пусто", "Сохраняй интересные релизы на вкладке «Поиск» — они появятся здесь.")
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                        items(favoriteItems) { item ->
                            ReleaseCard(item, true, {
                                favorites = favorites - item.pageUrl
                                favoriteItems = favoriteItems.filterNot { it.pageUrl == item.pageUrl }
                                prefs.edit()
                                    .putStringSet("favorites", favorites)
                                    .putString("favorite_items", saveFavoriteItems(favoriteItems))
                                    .apply()
                            }, { startDownload(context, item, wifiOnly) }, { openUrl(context, item.pageUrl) }) {
                                shareUrl(context, item.pageUrl, item.name)
                            }
                        }
                        }
                    }
                } else if (tab == 2) {
                    SectionHeading(Icons.Default.Download, "Загрузки", "Управляй APK и проверяй ход загрузки")
                    Text("Статус обновляется автоматически • ${downloadRows.size} файлов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                            val completedIds = downloadRows.filter { it.status == DownloadManager.STATUS_SUCCESSFUL || it.status == DownloadManager.STATUS_FAILED }.map { it.id }.toLongArray()
                            if (completedIds.isNotEmpty()) {
                                manager.remove(*completedIds)
                                completedIds.forEach { forgetTrackedDownload(context, it) }
                                downloadRows = downloadRows.filterNot { it.id in completedIds.toSet() }
                            }
                        }, enabled = downloadRows.any { it.status == DownloadManager.STATUS_SUCCESSFUL || it.status == DownloadManager.STATUS_FAILED }) { Text("Очистить завершённые") }
                        Button(onClick = { runCatching { context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) } }) { Text("Все загрузки") }
                    }
                    if (downloadRows.isEmpty()) {
                        EmptyStateCard(Icons.Default.Download, "Загрузок пока нет", "Когда начнёшь скачивать APK, прогресс и результаты проверки появятся здесь.")
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(downloadRows) { row ->
                            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Text(row.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    val statusText = when (row.status) {
                                        DownloadManager.STATUS_PENDING -> "Ожидание"
                                        DownloadManager.STATUS_RUNNING -> "Загрузка"
                                        DownloadManager.STATUS_PAUSED -> "Приостановлено"
                                        DownloadManager.STATUS_SUCCESSFUL -> "Завершено"
                                        DownloadManager.STATUS_FAILED -> "Ошибка"
                                        else -> "Неизвестно"
                                    }
                                    SuggestionChip(onClick = {}, label = { Text(statusText) })
                                    if (row.status == DownloadManager.STATUS_RUNNING || row.status == DownloadManager.STATUS_PAUSED) {
                                        val progress = if (row.total > 0) row.downloaded.toFloat() / row.total.toFloat() else 0f
                                        LinearProgressIndicator(progress = progress.coerceIn(0f, 1f), modifier = Modifier.fillMaxWidth())
                                        Text(if (row.total > 0) "${(progress * 100).toInt()}%" else "Получение данных…")
                                    }
                                    if (row.verification.isNotBlank()) Text(row.verification, style = MaterialTheme.typography.bodySmall)
                                    if (row.status == DownloadManager.STATUS_SUCCESSFUL) {
                                        val installBlocked = row.verification.contains("НЕ СОВПАДАЕТ") ||
                                            row.verification.contains("не распознан как APK/ZIP") ||
                                            row.verification.contains("невозможно проверить файл")
                                        Button(
                                            enabled = !installBlocked,
                                            onClick = { installCandidate = row }
                                        ) { Text(if (installBlocked) "Установка заблокирована" else "Установить APK") }
                                    }
                                    if (row.status == DownloadManager.STATUS_PENDING || row.status == DownloadManager.STATUS_RUNNING || row.status == DownloadManager.STATUS_PAUSED) {
                                        TextButton(onClick = {
                                            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).remove(row.id)
                                            forgetTrackedDownload(context, row.id)
                                            downloadRows = downloadRows.filterNot { it.id == row.id }
                                        }) { Text("Отменить") }
                                    }
                                }
                            }
                        }
                        }
                    }
                } else {
                    SectionHeading(Icons.Default.Apps, "Приложения", "Установленные приложения на этом устройстве")
                    OutlinedTextField(value = appFilter, onValueChange = { appFilter = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Фильтр приложений") })
                    Text("Открытие, сведения и системное удаление. Удаление подтверждается Android.", style = MaterialTheme.typography.bodySmall)
                    val filteredApps = installedApps.filter { it.label.contains(appFilter, true) || it.packageName.contains(appFilter, true) }
                    if (installedApps.isEmpty()) {
                        EmptyStateCard(Icons.Default.Apps, "Список пока пуст", "Установленные приложения появятся здесь после загрузки списка Android.")
                    } else if (filteredApps.isEmpty()) {
                        EmptyStateCard(Icons.Default.SearchOff, "Ничего не найдено", "Измени запрос фильтра и попробуй ещё раз.")
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Surface(Modifier.size(44.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Android, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text(app.version, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (app.launchIntent != null) Button(onClick = { runCatching { context.startActivity(app.launchIntent) } }) { Text("Открыть") }
                                        OutlinedButton(onClick = { openAppDetails(context, app.packageName) }) { Text("Сведения") }
                                        TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))) } }) { Text("Удалить") }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
            }
        }

        if (installCandidate != null) {
            AlertDialog(
                onDismissRequest = { installCandidate = null },
                title = { Text("Установка APK") },
                text = { Text(if (installCandidate?.verification?.contains("совпадает с контрольной суммой") == true) "Контрольная сумма APK совпала с эталоном GitHub. Всё равно устанавливайте файл только если доверяете источнику." else "Перед установкой убедитесь, что доверяете источнику. SHA-256 рассчитан приложением, но эталонной суммы для сравнения нет.") },
                confirmButton = {
                    TextButton(onClick = {
                        val row = installCandidate
                        installCandidate = null
                        if (row != null) {
                            val uri = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).getUriForDownloadedFile(row.id)
                            if (uri != null) {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(uri, "application/vnd.android.package-archive")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(intent) }.onFailure { installWarning = "Не удалось открыть установщик Android: ${it.message ?: "ошибка"}" }
                            } else installWarning = "Файл загрузки не найден."
                        }
                    }) { Text("Продолжить") }
                },
                dismissButton = { TextButton(onClick = { installCandidate = null }) { Text("Отмена") } }
            )
        }
        if (installWarning.isNotBlank()) {
            AlertDialog(onDismissRequest = { installWarning = "" }, title = { Text("Предупреждение") },
                text = { Text(installWarning) }, confirmButton = { TextButton(onClick = { installWarning = "" }) { Text("Понятно") } })
        }

        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Настройки") },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Внешний вид", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        var themeMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { themeMenu = true }) {
                                Text("Тема: " + when (themeMode) {
                                    "system" -> "Системная"
                                    "light" -> "Светлая"
                                    "amoled" -> "AMOLED"
                                    else -> "Тёмная"
                                })
                            }
                            DropdownMenu(expanded = themeMenu, onDismissRequest = { themeMenu = false }) {
                                listOf("system" to "Системная", "material" to "Material You", "light" to "Светлая", "dark" to "Тёмная", "amoled" to "AMOLED").forEach { (value, label) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = {
                                        themeMode = value
                                        prefs.edit().putString("theme_mode", value).putBoolean("dark", value != "light").apply()
                                        themeMenu = false
                                    })
                                }
                            }
                        }
                        HorizontalDivider()
                        Text("Обновления", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Уведомления об обновлениях")
                                Text("Проверять избранные GitHub-релизы автоматически", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = notificationsEnabled, onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= 33 &&
                                    context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    notificationsEnabled = enabled
                                    prefs.edit().putBoolean("notifications_enabled", enabled).apply()
                                }
                            })
                        }
                        if (notificationsEnabled) {
                            var intervalMenu by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick = { intervalMenu = true }) { Text("Интервал проверки: каждые ${notificationHours} ч.") }
                                DropdownMenu(expanded = intervalMenu, onDismissRequest = { intervalMenu = false }) {
                                    listOf(6, 12, 24).forEach { hours ->
                                        DropdownMenuItem(text = { Text("Каждые $hours часов") }, onClick = {
                                            notificationHours = hours
                                            prefs.edit().putInt("notification_hours", hours).apply()
                                            intervalMenu = false
                                        })
                                    }
                                }
                            }
                        }
                        Text("Проверяются только GitHub-релизы из избранного. Для фоновой проверки нужно подключение к интернету.", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                        Text("Загрузки", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Только Wi-Fi")
                                Text("Не загружать APK через мобильную сеть", style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it; prefs.edit().putBoolean("wifi_only", it).apply() })
                        }
                        HorizontalDivider()
                        Text("Резервная копия", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { backupLauncher.launch("VersionHunterX-backup.json") }) { Text("Создать копию") }
                            OutlinedButton(onClick = { restoreLauncher.launch(arrayOf("application/json", "text/*")) }) { Text("Восстановить") }
                        }
                        Text("Копия включает избранное, историю и настройки. GitHub-токен не экспортируется.", style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider()
                        Text("GitHub", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        var showToken by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it; prefs.edit().putString("github_token", it).apply() },
                            label = { Text("GitHub token (необязательно)") },
                            singleLine = true,
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showToken) "Скрыть токен" else "Показать токен"
                                    )
                                }
                            }
                        )
                        Text("Токен хранится локально. Не отправляйте его другим людям.", style = MaterialTheme.typography.bodySmall)
                        var limitMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { limitMenu = true }) { Text("Проектов на источник: $resultsLimit") }
                            DropdownMenu(expanded = limitMenu, onDismissRequest = { limitMenu = false }) {
                                listOf(5, 8, 15, 30).forEach { count ->
                                    DropdownMenuItem(text = { Text("$count проектов") }, onClick = { resultsLimit = count; prefs.edit().putInt("results_limit", count).apply(); limitMenu = false })
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Готово") } }
            )
        }
    }
}

@Composable
private fun ReleaseCard(item: AppRelease, favorite: Boolean, onFavorite: () -> Unit, onDownload: () -> Unit, onOpen: () -> Unit, onShare: () -> Unit) {
    val context = LocalContext.current
    var showChangelog by remember(item.pageUrl, item.version) { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Apps, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold,
                        maxLines = 2)
                    Text(item.source, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onFavorite) {
                    Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        "Избранное", tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                SuggestionChip(onClick = {}, label = { Text(item.version, maxLines = 1) })
                if (item.prerelease) SuggestionChip(onClick = {}, label = { Text("Pre-release") })
                SuggestionChip(onClick = {}, label = { Text("★ ${item.stars}") })
            }
            if (item.description.isNotBlank()) {
                Text(item.description, maxLines = 3, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("ОБНОВЛЕНО", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.date.ifBlank { "Дата неизвестна" }, style = MaterialTheme.typography.labelLarge)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("РАЗМЕР APK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.size, style = MaterialTheme.typography.labelLarge)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onDownload, enabled = item.downloadUrl.isNotBlank(),
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Default.Download, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (item.downloadUrl.isBlank()) "Нет APK" else "Скачать APK")
                }
                OutlinedButton(onClick = onOpen, shape = RoundedCornerShape(15.dp)) {
                    Icon(Icons.Default.OpenInNew, null)
                    Spacer(Modifier.width(5.dp))
                    Text("Источник")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onShare) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(5.dp)); Text("Поделиться") }
                if (item.changelog.isNotBlank()) {
                    TextButton(onClick = { showChangelog = true }) { Text("Что нового") }
                }
                TextButton(onClick = { openUrl(context, "https://www.virustotal.com/gui/home/url") }) { Text("VirusTotal") }
            }
        }
    }
    if (showChangelog) {
        AlertDialog(
            onDismissRequest = { showChangelog = false },
            title = { Text("Изменения • ${item.version}") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(item.changelog, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { showChangelog = false }) { Text("Закрыть") } }
        )
    }
}



@Composable
private fun SectionHeading(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Surface(Modifier.size(42.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        }
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyStateCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Surface(
                modifier = Modifier.size(58.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp))
                }
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

private suspend fun searchSources(query: String, selected: String, token: String, apkArch: String, resultsLimit: Int): List<AppRelease> = withContext(Dispatchers.IO) {
    val output = mutableListOf<AppRelease>()
    val errors = mutableListOf<String>()
    val exact = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(query)

    // GitHub: показываем только опубликованные релизы с подходящим APK в assets.
    if (selected == "Мои репозитории" && token.isNotBlank()) {
        runCatching {
            val repos = requestArray("https://api.github.com/user/repos?per_page=100&sort=updated", token)
            for (i in 0 until repos.length()) {
                val repo = repos.getJSONObject(i)
                val fullName = repo.optString("full_name")
                if (query.isNotBlank() && !matchesRepositoryName(fullName, query)) continue

                val releases = requestArray("https://api.github.com/repos/$fullName/releases?per_page=30", token)
                for (j in 0 until minOf(releases.length(), 30)) {
                    val rel = releases.getJSONObject(j)
                    if (rel.optBoolean("draft")) continue
                    val assets = rel.optJSONArray("assets")
                    var apkUrl = ""
                    var size = "—"
                    var expectedSha256 = ""
                    for (k in 0 until (assets?.length() ?: 0)) {
                        val asset = assets!!.getJSONObject(k)
                        val assetName = asset.optString("name")
                        if (assetName.endsWith(".apk", true) && apkAssetMatches(assetName, apkArch) && isHttpsUrl(asset.optString("browser_download_url"))) {
                            apkUrl = asset.optString("browser_download_url")
                            size = formatBytes(asset.optLong("size"))
                            expectedSha256 = asset.optString("digest").removePrefix("sha256:").lowercase(Locale.US)
                            break
                        }
                    }
                    if (apkUrl.isNotBlank()) {
                        output += AppRelease(
                            fullName, rel.optString("tag_name", "release"), repo.optString("description"),
                            rel.optString("published_at").take(10), size, repo.optInt("stargazers_count"),
                            "GitHub • Мои", apkUrl, rel.optString("html_url", repo.optString("html_url")),
                            rel.optBoolean("prerelease"), rel.optString("body").take(12000), expectedSha256
                        )
                    }
                }
            }
        }.onFailure { errors += "GitHub (мои репозитории): ${it.message ?: "ошибка запроса"}" }
    }

    if (selected == "Все источники" || selected == "GitHub") {
        runCatching {
            val encoded = URLEncoder.encode(if (exact) "repo:$query" else "$query in:name", "UTF-8")
            val repos = if (exact) {
                org.json.JSONArray().put(requestJson("https://api.github.com/repos/$query", token))
            } else {
                requestJson("https://api.github.com/search/repositories?q=$encoded&per_page=$resultsLimit", token)
                    .optJSONArray("items") ?: org.json.JSONArray()
            }

            for (i in 0 until repos.length()) {
                val repo = repos.getJSONObject(i)
                val fullName = repo.optString("full_name")
                if (fullName.isBlank()) continue
                val releases = requestArray("https://api.github.com/repos/$fullName/releases?per_page=30", token)

                for (j in 0 until minOf(releases.length(), 30)) {
                    val rel = releases.getJSONObject(j)
                    if (rel.optBoolean("draft")) continue
                    val assets = rel.optJSONArray("assets")
                    var apkUrl = ""
                    var size = "—"
                    var expectedSha256 = ""

                    for (k in 0 until (assets?.length() ?: 0)) {
                        val asset = assets!!.getJSONObject(k)
                        val assetName = asset.optString("name")
                        if (assetName.endsWith(".apk", true) && apkAssetMatches(assetName, apkArch) && isHttpsUrl(asset.optString("browser_download_url"))) {
                            apkUrl = asset.optString("browser_download_url")
                            size = formatBytes(asset.optLong("size"))
                            expectedSha256 = asset.optString("digest").removePrefix("sha256:").lowercase(Locale.US)
                            break
                        }
                    }

                    if (apkUrl.isNotBlank()) {
                        output += AppRelease(
                            fullName, rel.optString("tag_name", "release"), repo.optString("description"),
                            rel.optString("published_at").take(10), size, repo.optInt("stargazers_count"),
                            "GitHub", apkUrl, rel.optString("html_url", repo.optString("html_url")),
                            rel.optBoolean("prerelease"), rel.optString("body").take(12000), expectedSha256
                        )
                    }
                }
            }
        }.onFailure { errors += "GitHub: ${it.message ?: "ошибка запроса"}" }
    }

    // Codeberg: ищем проекты по имени, затем проверяем вложения опубликованных релизов.
    if (selected == "Все источники" || selected == "Codeberg") {
        runCatching {
            val repos = if (exact) {
                org.json.JSONArray().put(requestJson("https://codeberg.org/api/v1/repos/$query", ""))
            } else {
                val encoded = URLEncoder.encode(query, "UTF-8")
                requestJson("https://codeberg.org/api/v1/repos/search?q=$encoded&limit=$resultsLimit", "")
                    .optJSONArray("data") ?: org.json.JSONArray()
            }

            for (i in 0 until repos.length()) {
                val repo = repos.getJSONObject(i)
                val fullName = repo.optString("full_name")
                if (fullName.isBlank() || !matchesRepositoryName(fullName, query)) continue
                val releases = requestArray("https://codeberg.org/api/v1/repos/$fullName/releases?limit=30")

                for (j in 0 until minOf(releases.length(), 30)) {
                    val rel = releases.getJSONObject(j)
                    if (rel.optBoolean("draft")) continue
                    val assets = rel.optJSONArray("assets")
                    var apkUrl = ""
                    var size = "—"
                    var expectedSha256 = ""

                    for (k in 0 until (assets?.length() ?: 0)) {
                        val asset = assets!!.getJSONObject(k)
                        val assetName = asset.optString("name")
                        if (assetName.endsWith(".apk", true) && apkAssetMatches(assetName, apkArch) && isHttpsUrl(asset.optString("browser_download_url"))) {
                            apkUrl = asset.optString("browser_download_url")
                            size = formatBytes(asset.optLong("size"))
                            expectedSha256 = asset.optString("digest").removePrefix("sha256:").lowercase(Locale.US)
                            break
                        }
                    }

                    if (apkUrl.isNotBlank()) {
                        output += AppRelease(
                            fullName, rel.optString("tag_name", "release"), repo.optString("description"),
                            rel.optString("published_at", rel.optString("created_at")).take(10), size,
                            repo.optInt("stars_count"), "Codeberg", apkUrl,
                            rel.optString("html_url", repo.optString("html_url")),
                            rel.optBoolean("prerelease"), rel.optString("body").take(12000), expectedSha256
                        )
                    }
                }
            }
        }.onFailure { errors += "Codeberg: ${it.message ?: "ошибка запроса"}" }
    }

    // GitLab: учитываем только APK-ссылки, прикреплённые к опубликованным Release.
    if (selected == "Все источники" || selected == "GitLab") {
        runCatching {
            val projects = if (exact) {
                val encodedPath = URLEncoder.encode(query, "UTF-8")
                org.json.JSONArray().put(requestJson("https://gitlab.com/api/v4/projects/$encodedPath", ""))
            } else {
                val encoded = URLEncoder.encode(query, "UTF-8")
                requestArray("https://gitlab.com/api/v4/projects?search=$encoded&per_page=$resultsLimit")
            }

            for (i in 0 until projects.length()) {
                val project = projects.getJSONObject(i)
                val projectId = project.optLong("id")
                val projectName = project.optString("path_with_namespace")
                if (projectId <= 0L || projectName.isBlank() || !matchesRepositoryName(projectName, query)) continue
                val releases = requestArray("https://gitlab.com/api/v4/projects/$projectId/releases?per_page=30")

                for (j in 0 until minOf(releases.length(), 30)) {
                    val rel = releases.getJSONObject(j)
                    val links = rel.optJSONObject("assets")?.optJSONArray("links")
                    var apkUrl = ""
                    var apkSize = "—"

                    for (k in 0 until (links?.length() ?: 0)) {
                        val link = links!!.getJSONObject(k)
                        val linkName = link.optString("name")
                        val directUrl = link.optString("direct_asset_url")
                        val regularUrl = link.optString("url")
                        val candidateUrl = directUrl.ifBlank { regularUrl }
                        val candidatePath = Uri.parse(candidateUrl).lastPathSegment.orEmpty()
                        val apkName = if (linkName.endsWith(".apk", true)) linkName else candidatePath
                        if (candidateUrl.isNotBlank() && isHttpsUrl(candidateUrl) && apkName.endsWith(".apk", true) && apkAssetMatches(apkName, apkArch)) {
                            apkUrl = candidateUrl
                            break
                        }
                    }

                    if (apkUrl.isNotBlank()) {
                        val tag = rel.optString("tag_name", "release")
                        val releasePage = project.optString("web_url") + "/-/releases/" + URLEncoder.encode(tag, "UTF-8")
                        output += AppRelease(
                            projectName, tag, project.optString("description"),
                            rel.optString("released_at", rel.optString("created_at")).take(10),
                            apkSize, project.optInt("star_count"), "GitLab", apkUrl,
                            releasePage.ifBlank { project.optString("web_url") },
                            false, rel.optString("description").take(12000)
                        )
                    }
                }
            }
        }.onFailure { errors += "GitLab: ${it.message ?: "ошибка запроса"}" }
    }

    if (output.isEmpty() && errors.isNotEmpty()) {
        throw IllegalStateException(errors.joinToString("; "))
    }
    output.distinctBy { it.pageUrl + it.version + it.downloadUrl }
}
private fun requestJson(url: String, token: String): JSONObject {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "VersionHunterX/1.2.4")
        connection.setRequestProperty("Accept", "application/json, application/vnd.github+json")
        if (token.isNotBlank() && url.contains("api.github.com")) connection.setRequestProperty("Authorization", "Bearer $token")
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw IllegalStateException("HTTP $code: ${body.take(240)}")
        return JSONObject(body)
    } finally {
        connection.disconnect()
    }
}
private fun requestArray(url: String, token: String = ""): org.json.JSONArray {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10000
        connection.readTimeout = 15000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "VersionHunterX/1.2.4")
        connection.setRequestProperty("Accept", "application/json, application/vnd.github+json")
        if (token.isNotBlank() && url.contains("api.github.com")) connection.setRequestProperty("Authorization", "Bearer $token")
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) throw IllegalStateException("HTTP $code: ${body.take(240)}")
        return org.json.JSONArray(body)
    } finally {
        connection.disconnect()
    }
}
private fun readDownloads(context: Context): List<DownloadRow> {
    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val prefs = context.getSharedPreferences("vhx", Context.MODE_PRIVATE)
    val trackedIds = prefs.getStringSet("download_ids", emptySet())?.toSet().orEmpty()
    val cursor = manager.query(DownloadManager.Query())
    val rows = mutableListOf<DownloadRow>()
    cursor.use {
        val idCol = it.getColumnIndex(DownloadManager.COLUMN_ID)
        val titleCol = it.getColumnIndex(DownloadManager.COLUMN_TITLE)
        val statusCol = it.getColumnIndex(DownloadManager.COLUMN_STATUS)
        val downloadedCol = it.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
        val totalCol = it.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
        val uriCol = it.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
        while (it.moveToNext()) {
            val id = it.getLong(idCol)
            if (id.toString() !in trackedIds) continue
            val status = it.getInt(statusCol)
            var verification = prefs.getString("download_hash_$id", "") ?: ""
            if (status == DownloadManager.STATUS_SUCCESSFUL && verification.isBlank()) {
                val localUri = if (uriCol >= 0) it.getString(uriCol) else null
                verification = when {
                    localUri.isNullOrBlank() -> "ВНИМАНИЕ: невозможно проверить файл. Установка заблокирована."
                    !hasApkZipSignature(context, Uri.parse(localUri)) ->
                        "ВНИМАНИЕ: файл не распознан как APK/ZIP. Установка заблокирована."
                    else -> {
                        val actual = runCatching { sha256Of(context, Uri.parse(localUri)) }.getOrNull().orEmpty()
                        if (actual.isBlank()) {
                            "ВНИМАНИЕ: невозможно проверить файл. Установка заблокирована."
                        } else {
                            val meta = runCatching { JSONObject(prefs.getString("download_meta_$id", "{}") ?: "{}") }.getOrDefault(JSONObject())
                            val expected = meta.optString("sha256").lowercase(Locale.US)
                            if (expected.isNotBlank()) {
                                if (actual.equals(expected, true)) "SHA-256: совпадает с контрольной суммой источника"
                                else "ВНИМАНИЕ: SHA-256 НЕ СОВПАДАЕТ с контрольной суммой источника"
                            } else {
                                "ZIP/APK-заголовок распознан • SHA-256: $actual • источник не предоставил эталон"
                            }
                        }
                    }
                }
                prefs.edit().putString("download_hash_$id", verification).apply()
            }
            rows += DownloadRow(id, it.getString(titleCol) ?: "Файл", status,
                it.getLong(downloadedCol), it.getLong(totalCol), verification)
        }
    }
    return rows
}
private fun hasApkZipSignature(context: Context, uri: Uri): Boolean = runCatching {
    context.contentResolver.openInputStream(uri)?.use { input ->
        val header = ByteArray(4)
        input.read(header) == 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    } ?: false
}.getOrDefault(false)

private fun sha256Of(context: Context, uri: Uri): String {
    val digest = MessageDigest.getInstance("SHA-256")
    context.contentResolver.openInputStream(uri)?.use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    } ?: return ""
    return digest.digest().joinToString("") { "%02x".format(it) }
}
private fun saveFavoriteItems(items: List<AppRelease>): String {
    val array = org.json.JSONArray()
    items.forEach { item ->
        array.put(JSONObject().apply {
            put("name", item.name); put("version", item.version); put("description", item.description)
            put("date", item.date); put("size", item.size); put("stars", item.stars)
            put("source", item.source); put("downloadUrl", item.downloadUrl); put("pageUrl", item.pageUrl)
            put("prerelease", item.prerelease); put("changelog", item.changelog); put("sha256", item.sha256)
        })
    }
    return array.toString()
}
private fun loadFavoriteItems(raw: String): List<AppRelease> = runCatching {
    val array = org.json.JSONArray(raw)
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        AppRelease(o.optString("name"), o.optString("version"), o.optString("description"),
            o.optString("date"), o.optString("size"), o.optInt("stars"), o.optString("source"),
            o.optString("downloadUrl"), o.optString("pageUrl"), o.optBoolean("prerelease"), o.optString("changelog"), o.optString("sha256"))
    }
}.getOrDefault(emptyList())
private fun isHttpsUrl(url: String): Boolean =
    runCatching { Uri.parse(url).scheme.equals("https", ignoreCase = true) }.getOrDefault(false)

private fun matchesRepositoryName(candidate: String, query: String): Boolean {
    val normalizedQuery = query.lowercase(Locale.US).filter { it.isLetterOrDigit() }
    val normalizedCandidate = candidate.lowercase(Locale.US).filter { it.isLetterOrDigit() }
    return normalizedQuery.isNotBlank() && normalizedCandidate.contains(normalizedQuery)
}

private fun apkAssetMatches(name: String, arch: String): Boolean {
    if (arch == "Любая архитектура") return true
    val lower = name.lowercase(Locale.US)
    return when (arch) {
        "universal" -> "universal" in lower || "all" in lower
        "arm64-v8a" -> "arm64" in lower || "arm64-v8a" in lower
        "armeabi-v7a" -> "armeabi" in lower || "armv7" in lower || "armeabi-v7a" in lower
        "x86_64" -> "x86_64" in lower || "x64" in lower
        else -> true
    }
}
private fun formatBytes(bytes: Long) = if (bytes <= 0) "—" else String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
private fun parseSizeBytes(size: String): Long {
    val value = size.trim().uppercase(Locale.US).replace(',', '.')
    val number = Regex("[0-9]+(?:\\.[0-9]+)?").find(value)?.value?.toDoubleOrNull() ?: return -1L
    val multiplier = when {
        "GB" in value -> 1024.0 * 1024.0 * 1024.0
        "MB" in value -> 1024.0 * 1024.0
        "KB" in value -> 1024.0
        else -> 1.0
    }
    return (number * multiplier).toLong()
}
private fun ageInDays(date: String): Int = runCatching {
    val d = java.time.LocalDate.parse(date.take(10))
    java.time.temporal.ChronoUnit.DAYS.between(d, java.time.LocalDate.now()).toInt()
}.getOrDefault(Int.MAX_VALUE)
private fun forgetTrackedDownload(context: Context, id: Long) {
    val prefs = context.getSharedPreferences("vhx", Context.MODE_PRIVATE)
    val trackedIds = prefs.getStringSet("download_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
    trackedIds.remove(id.toString())
    prefs.edit()
        .putStringSet("download_ids", trackedIds)
        .remove("download_meta_$id")
        .remove("download_hash_$id")
        .apply()
}

private fun startDownload(context: Context, item: AppRelease, wifiOnly: Boolean) {
    if (item.downloadUrl.isBlank() || !isHttpsUrl(item.downloadUrl)) return
    val safeName = item.name.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_').take(80).ifBlank { "app" }
    val safeVersion = item.version.replace(Regex("[^A-Za-z0-9._-]+"), "_").trim('_').take(40).ifBlank { "release" }
    val request = DownloadManager.Request(Uri.parse(item.downloadUrl))
        .setTitle(item.name + " " + item.version)
        .setDescription("Загрузка через VersionHunterX")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "${safeName}_${safeVersion}.apk")
        .setAllowedOverMetered(!wifiOnly)
        .setAllowedOverRoaming(false)
    val id = (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    val prefs = context.getSharedPreferences("vhx", Context.MODE_PRIVATE)
    val trackedIds = prefs.getStringSet("download_ids", emptySet())?.toMutableSet() ?: mutableSetOf()
    trackedIds += id.toString()
    prefs.edit()
        .putStringSet("download_ids", trackedIds)
        .putString("download_meta_$id", JSONObject().put("sha256", item.sha256).put("title", "${item.name} ${item.version}").toString())
        .apply()
}
private suspend fun checkFavoriteUpdates(items: List<AppRelease>, token: String): Map<String, String> = withContext(Dispatchers.IO) {
    items.filter { it.source.contains("GitHub") }.associate { item ->
        val result = runCatching {
            val uri = Uri.parse(item.pageUrl)
            val parts = uri.pathSegments
            if (parts.size < 2) return@runCatching "Не удалось определить репозиторий"
            val owner = parts[0]; val repoName = parts[1]
            if (!owner.matches(Regex("^[A-Za-z0-9-]+$")) || !repoName.matches(Regex("^[A-Za-z0-9_.-]+$"))) {
                return@runCatching "Некорректная ссылка на GitHub-репозиторий"
            }
            val releases = requestArray("https://api.github.com/repos/$owner/$repoName/releases?per_page=30", token)
            var latest = ""
            for (index in 0 until releases.length()) {
                val release = releases.optJSONObject(index) ?: continue
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
                val assets = release.optJSONArray("assets") ?: continue
                val hasApk = (0 until assets.length()).any { assetIndex ->
                    assets.optJSONObject(assetIndex)?.optString("name")?.endsWith(".apk", true) == true
                }
                if (hasApk) {
                    latest = release.optString("tag_name")
                    if (latest.isNotBlank()) break
                }
            }
            when {
                latest.isBlank() -> "Нет опубликованных релизов с APK"
                latest.equals(item.version, true) -> "Последняя версия с APK: $latest"
                else -> "Доступен релиз с APK $latest (сохранено: ${item.version})"
            }
        }.getOrElse { "Ошибка проверки: ${it.message ?: "нет ответа"}" }
        item.pageUrl to result
    }
}

private fun loadInstalledApps(context: Context): List<InstalledAppRow> = runCatching {
    val pm = context.packageManager
    @Suppress("DEPRECATION")
    pm.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA).map { info ->
        val launch = pm.getLaunchIntentForPackage(info.packageName)
        val label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName)
        val version = runCatching { pm.getPackageInfo(info.packageName, 0).versionName ?: "—" }.getOrDefault("—")
        InstalledAppRow(label, info.packageName, version, launch)
    }.sortedBy { it.label.lowercase(Locale.getDefault()) }
}.getOrDefault(emptyList())

private fun openAppDetails(context: Context, packageName: String) {
    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun shareUrl(context: Context, url: String, title: String) {
    if (url.isBlank()) return
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Поделиться ссылкой")) }
}
private fun openUrl(context: Context, url: String) {
    if (!isHttpsUrl(url)) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
