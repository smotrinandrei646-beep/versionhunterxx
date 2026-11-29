package com.versionhunterx.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

/** Раз в 12 часов проверяет обновления отслеживаемых приложений и присылает уведомление. */
class UpdateWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val token = runCatching { SecureSettings(ctx).githubToken }.getOrDefault("")
        val updates = UpdateChecker.checkAll(ctx, TrackedStore(ctx).all(), token).filter { it.hasUpdate }
        if (updates.isNotEmpty()) notify(ctx, updates)
        return Result.success()
    }

    private fun notify(ctx: Context, ups: List<UpdateStatus>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CH, "Обновления приложений", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val text = ups.joinToString("\n") { "${it.tracked.fullName}: ${it.installed} → ${it.latest}" }
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Доступны обновления: ${ups.size}")
            .setContentText(ups.first().tracked.fullName)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true).build()
        NotificationManagerCompat.from(ctx).notify(4201, n)
    }

    companion object {
        private const val CH = "vhx_updates"
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("vhx_updates", ExistingPeriodicWorkPolicy.KEEP, req)
        }
        fun cancel(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork("vhx_updates")
    }
}
