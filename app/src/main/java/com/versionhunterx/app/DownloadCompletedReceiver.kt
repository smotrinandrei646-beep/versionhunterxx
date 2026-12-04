package com.versionhunterx.app

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import java.security.MessageDigest

class DownloadCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (id < 0) return
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val cursor = manager.query(DownloadManager.Query().setFilterById(id))
        cursor.use {
            if (!it.moveToFirst()) return
            val status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            if (status != DownloadManager.STATUS_SUCCESSFUL) return
            val uri = manager.getUriForDownloadedFile(id) ?: return
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            } ?: return
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            context.getSharedPreferences("versionhunterx_settings", Context.MODE_PRIVATE)
                .edit().putString("download_sha256_$id", hash).apply()
            if (context.getSharedPreferences("versionhunterx_settings", Context.MODE_PRIVATE)
                    .getBoolean("notify_downloads", true)) {
                Toast.makeText(context, "Загрузка завершена · SHA-256 рассчитан", Toast.LENGTH_LONG).show()
            }
        }
    }
}
