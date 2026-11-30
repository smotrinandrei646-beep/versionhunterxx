package com.versionhunterx.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

private const val UPDATE_CHANNEL_ID = "versionhunterx_updates"
private const val UPDATE_WORK_NAME = "versionhunterx_favorite_updates"

class FavoriteUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val prefs = applicationContext.getSharedPreferences("vhx", Context.MODE_PRIVATE)
            val favorites = JSONArray(prefs.getString("favorite_items", "[]") ?: "[]")
            val token = prefs.getString("github_token", "").orEmpty()
            var updatesFound = 0

            for (index in 0 until favorites.length()) {
                val item = favorites.optJSONObject(index) ?: continue
                if (!item.optString("source").contains("GitHub", ignoreCase = true)) continue

                val pageUrl = item.optString("pageUrl")
                val parts = Uri.parse(pageUrl).pathSegments
                if (parts.size < 2) continue
                val owner = parts[0]
                val repository = parts[1]
                if (!owner.matches(Regex("^[A-Za-z0-9-]+$")) || !repository.matches(Regex("^[A-Za-z0-9_.-]+$"))) continue
                val savedVersion = item.optString("version")
                val latest = fetchLatestApkTag(owner, repository, token) ?: continue
                if (latest.isBlank() || latest.equals(savedVersion, ignoreCase = true)) continue

                val notificationKey = "notified_${owner}_${repository}"
                if (prefs.getString(notificationKey, "").equals(latest, ignoreCase = true)) continue

                if (canPostNotifications()) {
                    postUpdateNotification(
                        owner,
                        repository,
                        savedVersion,
                        latest,
                        pageUrl
                    )
                    prefs.edit().putString(notificationKey, latest).apply()
                    updatesFound++
                }
            }

            Result.success(androidx.work.workDataOf("updates_found" to updatesFound))
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun fetchLatestApkTag(owner: String, repository: String, token: String): String? {
        val connection = URL("https://api.github.com/repos/$owner/$repository/releases?per_page=30")
            .openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.setRequestProperty("User-Agent", "VersionHunterX/1.2.5")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            if (connection.responseCode !in 200..299) return null

            val releases = JSONArray(connection.inputStream.bufferedReader().use { it.readText() })
            for (index in 0 until releases.length()) {
                val release = releases.optJSONObject(index) ?: continue
                if (release.optBoolean("draft") || release.optBoolean("prerelease")) continue
                val assets = release.optJSONArray("assets") ?: continue
                val hasApk = (0 until assets.length()).any { assetIndex ->
                    assets.optJSONObject(assetIndex)?.optString("name")?.endsWith(".apk", true) == true
                }
                if (hasApk) {
                    val tag = release.optString("tag_name")
                    if (tag.isNotBlank()) return tag
                }
            }
            null
        } finally {
            connection.disconnect()
        }
    }

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < 33 ||
            applicationContext.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun postUpdateNotification(
        owner: String,
        repository: String,
        savedVersion: String,
        latestVersion: String,
        pageUrl: String
    ) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    UPDATE_CHANNEL_ID,
                    "Обновления приложений",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Новые версии избранных GitHub-репозиториев"
                }
            )
        }

        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            "$owner/$repository".hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, UPDATE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Доступно обновление: $repository")
            .setContentText("$savedVersion → $latestVersion")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$owner/$repository: сохранённая версия $savedVersion, новая версия $latestVersion."))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        NotificationManagerCompat.from(applicationContext)
            .notify("$owner/$repository".hashCode(), notification)
    }
}

fun configureFavoriteUpdateWork(context: Context, enabled: Boolean, intervalHours: Int) {
    val workManager = WorkManager.getInstance(context)
    if (!enabled) {
        workManager.cancelUniqueWork(UPDATE_WORK_NAME)
        return
    }

    val safeHours = intervalHours.coerceIn(6, 24)
    val request = PeriodicWorkRequestBuilder<FavoriteUpdateWorker>(
        safeHours.toLong(),
        TimeUnit.HOURS
    ).setConstraints(
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    ).build()

    workManager.enqueueUniquePeriodicWork(
        UPDATE_WORK_NAME,
        ExistingPeriodicWorkPolicy.UPDATE,
        request
    )
}
