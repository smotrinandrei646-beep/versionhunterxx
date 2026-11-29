package com.versionhunterx.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import java.io.File
import java.util.concurrent.TimeUnit

class RateLimitException(msg: String) : Exception(msg)

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /** Тело ответа, null при 404. Кэш на ttlMs. Лимит GitHub -> RateLimitException. */
    suspend fun get(url: String, headers: Map<String, String> = emptyMap(), ttlMs: Long = 0): String? {
        if (ttlMs > 0) TtlCache.get<String>(url)?.let { return it }
        val body = withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).apply {
                header("User-Agent", "VersionHunterX")
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            client.newCall(req).execute().use { r ->
                if (r.code == 404) return@use null
                if (r.code == 403 || r.code == 429) {
                    if (r.header("x-ratelimit-remaining") == "0" || r.code == 429)
                        throw RateLimitException("Лимит запросов исчерпан. Добавь токен в настройках или подожди.")
                }
                if (!r.isSuccessful) error("HTTP ${r.code}")
                r.body?.string()
            }
        }
        if (body != null && ttlMs > 0) TtlCache.put(url, body, ttlMs)
        return body
    }

    suspend fun post(url: String, body: RequestBody, headers: Map<String, String>): String = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).post(body).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
        client.newCall(req).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) error("HTTP ${r.code}: ${text.take(200)}")
            text
        }
    }

    suspend fun download(url: String, dest: File, maxBytes: Long, onProgress: (Long, Long) -> Unit) = withContext(Dispatchers.IO) {
        require(url.startsWith("https://")) { "Разрешены только HTTPS-ссылки" }
        val req = Request.Builder().url(url).header("User-Agent", "VersionHunterX").build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            val body = r.body ?: error("Пустой ответ")
            val total = body.contentLength()
            if (total > maxBytes) error("Файл слишком большой")
            dest.parentFile?.mkdirs()
            var done = 0L
            body.byteStream().use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        done += n
                        if (done > maxBytes) error("Файл слишком большой")
                        out.write(buf, 0, n); onProgress(done, total)
                    }
                }
            }
        }
    }
}
