package com.versionhunterx.app

import android.content.SharedPreferences
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun BackupFileActions(preferences: SharedPreferences) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Резервную копию можно сохранить в файл и перенести на другое устройство.") }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = VersionHunterBackup.export(preferences)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(json)
                } ?: throw IllegalStateException("Не удалось открыть файл для записи.")
            }.onSuccess {
                status = "Резервная копия сохранена."
                Toast.makeText(context, status, Toast.LENGTH_LONG).show()
            }.onFailure {
                status = it.message ?: "Не удалось сохранить копию."
                Toast.makeText(context, status, Toast.LENGTH_LONG).show()
            }
        }
    }

    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    ?: throw IllegalStateException("Не удалось прочитать выбранный файл.")
                VersionHunterBackup.restore(preferences, raw)
            }.onSuccess { count ->
                status = "Восстановлено параметров: " + count + "."
                Toast.makeText(context, status, Toast.LENGTH_LONG).show()
            }.onFailure {
                status = it.message ?: "Не удалось восстановить копию."
                Toast.makeText(context, status, Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = { saveLauncher.launch("VersionHunterX-backup.json") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Сохранить резервную копию в файл") }

        OutlinedButton(
            onClick = { openLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Восстановить из файла") }

        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
