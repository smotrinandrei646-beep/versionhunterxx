package com.versionhunterx.app

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun DashboardScreen(
    preferences: SharedPreferences,
    onSearch: () -> Unit,
    onFavorites: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit
) {
    val favorites = preferences.all.count { (key, value) ->
        key.startsWith("favorite_data_") && value is String
    }
    val history = preferences.getString("search_history", "").orEmpty()
        .lineSequence().count { it.isNotBlank() }
    val hashes = preferences.all.count { (key, value) ->
        key.startsWith("download_sha256_") && value is String
    }
    val lastQuery = preferences.getString("last_query", "").orEmpty()
    val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    val model = Build.MODEL
    val androidVersion = Build.VERSION.RELEASE
    val abis = Build.SUPPORTED_ABIS.take(3).joinToString(" · ").ifBlank { "Не определено" }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("VersionHunterX", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Твой центр поиска приложений", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer) {
                Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.padding(14.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Найди нужную версию", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Ищи APK в публичных релизах GitHub, Codeberg, GitLab и F-Droid.", color = MaterialTheme.colorScheme.onPrimaryContainer)
                Button(onClick = onSearch, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Открыть поиск APK")
                }
            }
        }

        Text("Твоя статистика", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardMetric("Избранное", favorites.toString(), Icons.Default.Favorite, Modifier.weight(1f), onFavorites)
            DashboardMetric("Запросы", history.toString(), Icons.Default.History, Modifier.weight(1f), onSearch)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DashboardMetric("SHA-256", hashes.toString(), Icons.Default.VerifiedUser, Modifier.weight(1f), onDownloads)
            DashboardMetric("Версия", BuildConfig.VERSION_NAME, Icons.Default.Apps, Modifier.weight(1f), onSettings)
        }

        if (lastQuery.isNotBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Последний запрос", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(lastQuery, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onSearch) { Icon(Icons.Default.ArrowForward, contentDescription = "К поиску") }
                }
            }
        }

        Text("Устройство", style = MaterialTheme.typography.titleLarge)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DeviceInfoRow("Модель", manufacturer + " " + model)
                DeviceInfoRow("Android", androidVersion + " · API " + Build.VERSION.SDK_INT)
                DeviceInfoRow("Архитектуры", abis)
                DeviceInfoRow("Минимум приложения", "Android 5.0 (API 21)")
            }
        }

        Text("Быстрый доступ", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = onFavorites, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Favorite, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Моё избранное")
        }
        OutlinedButton(onClick = onDownloads, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Загрузки и SHA-256")
        }
        OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Tune, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Настроить приложение")
        }

        Text(
            "Важно: наличие SHA-256 не означает, что APK безопасен. Проверяй источник, разрешения и результат VirusTotal отдельно.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun DashboardMetric(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier,
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DeviceInfoRow(title: String, value: String) {
    Column {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
