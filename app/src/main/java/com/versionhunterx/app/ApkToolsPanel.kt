package com.versionhunterx.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

private data class ApkAudit(
    val label: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: String,
    val targetSdk: Int,
    val sizeBytes: Long,
    val sha256: String,
    val certificateSha256: List<String>,
    val permissions: List<String>
)

@Composable
fun ApkToolsPanel() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var expanded by remember { mutableStateOf(false) }
    var first by remember { mutableStateOf<ApkAudit?>(null) }
    var second by remember { mutableStateOf<ApkAudit?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    fun inspect(uri: Uri, slot: Int) {
        if (busy) return
        scope.launch {
            busy = true
            status = "Читаем APK и проверяем его структуру…"
            try {
                val result = withContext(Dispatchers.IO) { inspectApkFile(context, uri) }
                if (slot == 1) first = result else second = result
                status = "Файл разобран. SHA-256 рассчитан локально."
            } catch (error: Exception) {
                status = error.message ?: "Не удалось прочитать APK."
            } finally {
                busy = false
            }
        }
    }

    val firstPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) inspect(uri, 1)
    }
    val secondPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) inspect(uri, 2)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("APK-лаборатория", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Анализ файлов, SHA-256 и сравнение двух APK", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Свернуть" else "Открыть")
                }
            }

            if (expanded) {
                HorizontalDivider()
                Text("Проверка APK", style = MaterialTheme.typography.titleSmall)
                Button(
                    onClick = { firstPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (first == null) "Выбрать APK для анализа" else "Выбрать другой первый APK")
                }
                first?.let { ApkAuditCard(it, "Файл A") }

                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("Сравнение версий", style = MaterialTheme.typography.titleSmall)
                OutlinedButton(
                    onClick = { secondPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (second == null) "Выбрать второй APK" else "Выбрать другой второй APK")
                }
                second?.let { ApkAuditCard(it, "Файл B") }

                if (first != null && second != null) {
                    ApkComparisonCard(first!!, second!!)
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        first = null
                        second = null
                        status = "Результаты анализа очищены."
                    }) { Text("Очистить результаты") }
                    TextButton(onClick = {
                        val value = first?.sha256
                        if (value != null) {
                            clipboard.setText(AnnotatedString(value))
                            Toast.makeText(context, "SHA-256 скопирован", Toast.LENGTH_SHORT).show()
                        }
                    }, enabled = first != null) { Text("Копировать SHA-256 A") }
                }
                Text(
                    "Анализ выполняется на устройстве. Он показывает метаданные, заявленные разрешения и отпечаток сертификата, но не является антивирусной проверкой и не гарантирует безопасность файла.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ApkAuditCard(audit: ApkAudit, title: String) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showPermissions by remember(audit.packageName, audit.sha256) { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(7.dp))
                Text(title + ": " + audit.label, fontWeight = FontWeight.SemiBold)
            }
            AuditLine("Пакет", audit.packageName)
            AuditLine("Версия", audit.versionName + " (" + audit.versionCode + ")")
            AuditLine("Минимальный Android", audit.minSdk)
            AuditLine("Целевой API", audit.targetSdk.toString())
            AuditLine("Размер", formatAuditSize(audit.sizeBytes))
            AuditLine("Разрешения", audit.permissions.size.toString())
            Text("SHA-256 файла", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(audit.sha256, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(audit.sha256))
                    Toast.makeText(context, "Хеш скопирован", Toast.LENGTH_SHORT).show()
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null)
                    Spacer(Modifier.width(5.dp))
                    Text("Копировать")
                }
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.virustotal.com/gui/search/" + audit.sha256)))
                    }
                }) { Text("VirusTotal") }
            }
            if (audit.certificateSha256.isNotEmpty()) {
                Text("SHA-256 сертификата подписи", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                audit.certificateSha256.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            } else {
                Text("Сертификат подписи не удалось прочитать.", style = MaterialTheme.typography.bodySmall)
            }
            if (audit.permissions.isNotEmpty()) {
                TextButton(onClick = { showPermissions = !showPermissions }) {
                    Text(if (showPermissions) "Скрыть разрешения" else "Показать разрешения (" + audit.permissions.size + ")")
                }
                if (showPermissions) {
                    audit.permissions.take(40).forEach { permission ->
                        Text("• " + permission, style = MaterialTheme.typography.labelSmall)
                    }
                    if (audit.permissions.size > 40) {
                        Text("И ещё " + (audit.permissions.size - 40) + " разрешений…", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkComparisonCard(first: ApkAudit, second: ApkAudit) {
    val samePackage = first.packageName == second.packageName
    val sameSigner = first.certificateSha256.isNotEmpty() &&
        first.certificateSha256.toSet() == second.certificateSha256.toSet()
    val added = second.permissions.toSet() - first.permissions.toSet()
    val removed = first.permissions.toSet() - second.permissions.toSet()

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Результат сравнения", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            AuditLine("Пакет", if (samePackage) "Совпадает" else "РАЗНЫЙ — это разные приложения")
            AuditLine("Версии", first.versionName + " → " + second.versionName)
            AuditLine("Подпись", when {
                first.certificateSha256.isEmpty() || second.certificateSha256.isEmpty() -> "Не удалось сравнить"
                sameSigner -> "Отпечаток сертификата совпадает"
                else -> "ОТПЕЧАТКИ СЕРТИФИКАТОВ РАЗЛИЧАЮТСЯ"
            })
            AuditLine("Добавлено разрешений", added.size.toString())
            AuditLine("Убрано разрешений", removed.size.toString())
            if (added.isNotEmpty()) {
                Text("Добавлены во втором APK:", style = MaterialTheme.typography.labelMedium)
                added.take(15).forEach { Text("+ " + it, style = MaterialTheme.typography.labelSmall) }
            }
            if (removed.isNotEmpty()) {
                Text("Отсутствуют во втором APK:", style = MaterialTheme.typography.labelMedium)
                removed.take(15).forEach { Text("− " + it, style = MaterialTheme.typography.labelSmall) }
            }
            if (samePackage && !sameSigner) {
                Text(
                    "У APK одного пакета разные подписи. Android обычно не разрешит обновить приложение поверх версии с другим сертификатом.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun AuditLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(0.9f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.1f), style = MaterialTheme.typography.bodySmall)
    }
}

private fun inspectApkFile(context: Context, uri: Uri): ApkAudit {
    val temporary = File.createTempFile("vhx-audit-", ".apk", context.cacheDir)
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        var byteCount = 0L
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Не удалось открыть выбранный файл.")
        input.use { source ->
            FileOutputStream(temporary).use { destination ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    byteCount += count
                    require(byteCount <= 1024L * 1024L * 1024L) { "Файл больше 1 ГБ. Выберите APK меньшего размера." }
                    digest.update(buffer, 0, count)
                    destination.write(buffer, 0, count)
                }
            }
        }

        val signatureFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val packageInfo = context.packageManager.getPackageArchiveInfo(
            temporary.absolutePath,
            PackageManager.GET_PERMISSIONS or signatureFlag
        ) ?: throw IllegalArgumentException("Файл не распознан как корректный APK.")

        val application = packageInfo.applicationInfo
        if (application != null) {
            application.sourceDir = temporary.absolutePath
            application.publicSourceDir = temporary.absolutePath
        }
        val label = runCatching {
            if (application != null) context.packageManager.getApplicationLabel(application).toString()
            else packageInfo.packageName
        }.getOrDefault(packageInfo.packageName)

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }
        val minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && application != null) {
            application.minSdkVersion.toString()
        } else {
            "Не предоставлено этим API"
        }

        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners?.toList().orEmpty()
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures?.toList().orEmpty()
        }
        val certificateHashes = signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02X".format(it) }
        }.distinct()

        val permissions = packageInfo.requestedPermissions?.distinct()?.sorted().orEmpty()

        return ApkAudit(
            label = label,
            packageName = packageInfo.packageName.orEmpty(),
            versionName = packageInfo.versionName ?: "Не указана",
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = application?.targetSdkVersion ?: -1,
            sizeBytes = byteCount,
            sha256 = digest.digest().joinToString("") { "%02x".format(it) },
            certificateSha256 = certificateHashes,
            permissions = permissions
        )
    } finally {
        temporary.delete()
    }
}

private fun formatAuditSize(bytes: Long): String {
    if (bytes < 1024L) return bytes.toString() + " B"
    if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    return String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
