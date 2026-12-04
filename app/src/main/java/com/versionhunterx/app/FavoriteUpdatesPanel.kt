package com.versionhunterx.app

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private data class FavoriteUpdateResult(
    val saved: ApkRelease,
    val update: ApkRelease?,
    val error: String?
)

@Composable
fun FavoriteUpdatesPanel(
    favorites: List<ApkRelease>,
    onDownload: (ApkRelease) -> Unit
) {
    val scope = rememberCoroutineScope()
    val tracked = remember(favorites) {
        favorites.groupBy { it.source + "|" + it.repository }
            .values.mapNotNull { group -> group.maxByOrNull { it.publishedAt } }
            .take(8)
    }
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Проверяй избранные проекты на новые APK-релизы.") }
    var results by remember { mutableStateOf(emptyList<FavoriteUpdateResult>()) }

    fun checkUpdates() {
        if (checking || tracked.isEmpty()) return
        scope.launch {
            checking = true
            checked = false
            message = "Проверяем новые релизы избранных проектов…"
            results = emptyList()
            try {
                val checkedResults = coroutineScope {
                    tracked.map { saved ->
                        async {
                            try {
                                val releases = ApkSearchRepository.search(
                                    query = saved.repository,
                                    sources = setOf(saved.source),
                                    includePrereleases = false
                                )
                                val latest = releases
                                    .filter { candidate ->
                                        candidate.repository.equals(saved.repository, ignoreCase = true) &&
                                            candidate.version != saved.version &&
                                            candidate.downloadUrl != saved.downloadUrl &&
                                            (saved.publishedAt.isBlank() || candidate.publishedAt >= saved.publishedAt)
                                    }
                                    .maxByOrNull { it.publishedAt }
                                FavoriteUpdateResult(saved, latest, null)
                            } catch (error: Exception) {
                                FavoriteUpdateResult(saved, null, error.message ?: "Источник временно недоступен")
                            }
                        }
                    }.awaitAll()
                }
                results = checkedResults
                val count = checkedResults.count { it.update != null }
                val failed = checkedResults.count { it.error != null }
                message = "Проверено проектов: " + checkedResults.size +
                    " · найдено новых версий: " + count +
                    if (failed > 0) " · ошибок источников: " + failed else ""
                checked = true
            } catch (error: Exception) {
                message = error.message ?: "Не удалось завершить проверку."
            } finally {
                checking = false
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Радар обновлений", style = MaterialTheme.typography.titleMedium)
                    Text("Следит за APK в сохранённых проектах", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { checkUpdates() }, enabled = !checking) {
                    Icon(Icons.Default.Refresh, contentDescription = "Проверить обновления")
                }
            }
            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (!checked && !checking) {
                Button(onClick = { checkUpdates() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Проверить избранные проекты")
                }
            }
            if (checked && results.none { it.update != null } && results.none { it.error != null }) {
                Text("Новых APK-релизов не найдено.", style = MaterialTheme.typography.bodySmall)
            }
            results.filter { it.update != null }.forEach { result ->
                val update = result.update!!
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(result.saved.repository, style = MaterialTheme.typography.titleSmall)
                        Text(
                            result.saved.version + " → " + update.version + " · " + update.publishedAt,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(update.fileName, style = MaterialTheme.typography.labelSmall)
                        Button(onClick = { onDownload(update) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Скачать новую версию")
                        }
                    }
                }
            }
            results.filter { it.error != null }.forEach { result ->
                Text(
                    result.saved.repository + ": " + result.error,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (tracked.size < favorites.map { it.source + "|" + it.repository }.distinct().size) {
                Text(
                    "За один запуск проверяются первые 8 разных проектов. Повторный запуск проверит тот же список.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
