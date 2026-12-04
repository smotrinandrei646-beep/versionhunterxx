package com.versionhunterx

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import java.util.concurrent.TimeUnit

class UpdateWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val store = Store(applicationContext)
        val favs = store.favorites()
        if (favs.isEmpty()) return Result.success()
        val seen = store.seen().toMutableMap()
        val found = mutableListOf<Pair<String, String>>()
        favs.distinctBy { it.repo }.forEach { f ->
            val t = runCatching { Sources.latestTag(f.src, f.repo, store.token) }.getOrNull()
            if (t != null && favs.none { it.repo == f.repo && it.tag == t } && seen[f.repo] != t) {
                found.add(f.repo to t); seen[f.repo] = t
            }
        }
        if (found.isNotEmpty()) { store.saveSeen(seen); notifyUpdates(found) }
        return Result.success()
    }

    private fun notifyUpdates(found: List<Pair<String, String>>) {
        val c = applicationContext
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel("upd", "Обновления избранного", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, "upd")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Новые версии в избранном: ${found.size}")
            .setContentText(found.first().let { "${it.first}: ${it.second}" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(found.joinToString("\n") { "${it.first}: ${it.second}" }))
            .setContentIntent(pi).setAutoCancel(true).build()
        runCatching { nm.notify(1, n) }
    }
}

fun scheduleChecks(ctx: Context, on: Boolean, hours: Long = 6) {
    val wm = WorkManager.getInstance(ctx)
    if (on) {
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(hours, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        wm.enqueueUniquePeriodicWork("upd", ExistingPeriodicWorkPolicy.UPDATE, req)
    } else wm.cancelUniqueWork("upd")
}
