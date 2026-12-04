package com.versionhunterx.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ApkRelease(
    val repository: String,
    val description: String,
    val stars: Int,
    val version: String,
    val publishedAt: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val releaseNotes: String
)

object ApkSearchRepository {
    suspend fun search(query: String): List<ApkRelease> = withContext(Dispatchers.IO) {
        require(query.isNotBlank()) { "Введите название приложения или owner/repo." }
        val repositories = if (query.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))) {
            JSONArray().put(
                org.json.JSONObject()
                    .put("full_name", query)
                    .put("description", "")
                    .put("stargazers_count", 0)
            )
        } else {
            val encoded = URLEncoder.encode("$query in:name", "UTF-8")
            val json = request("https://api.github.com/search/repositories?q=$encoded&sort=updated&per_page=12")
            json.optJSONArray("items") ?: JSONArray()
        }

        val found = mutableListOf<ApkRelease>()
        for (i in 0 until repositories.length()) {
            val repo = repositories.optJSONObject(i) ?: continue
            val fullName = repo.optString("full_name")
            if (fullName.isBlank()) continue

            val releases = try {
                requestArray("https://api.github.com/repos/$fullName/releases?per_page=8")
            } catch (e: Exception) {
                if (e.message?.contains("лимит запросов", ignoreCase = true) == true) throw e
                continue
            }

            for (j in 0 until releases.length()) {
                val release = releases.optJSONObject(j) ?: continue
                if (release.optBoolean("draft", true)) continue
                val assets = release.optJSONArray("assets") ?: continue
                for (k in 0 until assets.length()) {
                    val asset = assets.optJSONObject(k) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (!name.endsWith(".apk", ignoreCase = true) || !url.startsWith("https://")) continue
                    found += ApkRelease(
                        repository = fullName,
                        description = repo.optString("description"),
                        stars = repo.optInt("stargazers_count"),
                        version = release.optString("tag_name", "Без версии"),
                        publishedAt = release.optString("published_at").take(10),
                        fileName = name,
                        downloadUrl = url,
                        sizeBytes = asset.optLong("size"),
                        releaseNotes = release.optString("body").take(500)
                    )
                }
            }
        }
        found.distinctBy { it.downloadUrl }.sortedByDescending { it.publishedAt }
    }

    private fun request(url: String): org.json.JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "VersionHunterX-Android")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) {
                val message = org.json.JSONObject(body).optString("message", "HTTP $code")
                throw IllegalStateException(
                    if (code == 403 || code == 429) "GitHub временно ограничил частоту запросов. Попробуйте позже."
                    else message
                )
            }
            return org.json.JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun requestArray(url: String): JSONArray {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "VersionHunterX-Android")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (code !in 200..299) {
                val message = runCatching { org.json.JSONObject(body).optString("message") }
                    .getOrDefault("HTTP $code")
                throw IllegalStateException(
                    if (code == 403 || code == 429) "GitHub временно ограничил частоту запросов. Попробуйте позже."
                    else "GitHub API: $message"
                )
            }
            return JSONArray(body)
        } finally {
            connection.disconnect()
        }
    }
}
