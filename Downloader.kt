package com.versionhunterx.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import java.io.File

sealed interface DlState {
    data class Progress(val done: Long, val total: Long) : DlState
    data class Done(val file: File, val sha256: String) : DlState
    data class Failed(val message: String) : DlState
}

object Downloader {
    private const val MAX_BYTES = 400L * 1024 * 1024

    fun safeName(name: String): String {
        val n = name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (n.endsWith(".apk", true)) n else "$n.apk"
    }

    fun download(ctx: Context, asset: ApkAsset): Flow<DlState> = channelFlow {
        try {
            val f = File(ctx.cacheDir, "apks/${safeName(asset.name)}")
            Http.download(asset.url, f, MAX_BYTES) { d, t -> trySend(DlState.Progress(d, t)) }
            send(DlState.Done(f, SafetyScanner.sha256(f)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(DlState.Failed(e.message ?: "Ошибка загрузки"))
        }
    }.conflate()

    fun clearCache(ctx: Context): Long {
        val dir = File(ctx.cacheDir, "apks"); var freed = 0L
        dir.listFiles()?.forEach { freed += it.length(); it.delete() }
        return freed
    }

    fun cacheFiles(ctx: Context): List<File> = File(ctx.cacheDir, "apks").listFiles()?.toList().orEmpty()
}
