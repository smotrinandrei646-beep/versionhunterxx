package com.versionhunterx.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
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
    val releaseNotes: String,
    val source: String = "GitHub",
    val prerelease: Boolean = false
)

object ApkSearchRepository {
    private const val TIMEOUT = 20000

    suspend fun search(
        query: String,
        sources: Set<String>,
        includePrereleases: Boolean = false
    ): List<ApkRelease> = withContext(Dispatchers.IO) {
        require(query.isNotBlank()) { "Введите название приложения или owner/repo." }
        require(sources.isNotEmpty()) { "Выберите хотя бы один источник поиска." }
        val jobs = sources.map { source ->
            async {
                try {
                    val found = when (source) {
                        "GitHub" -> searchGitHub(query, includePrereleases)
                        "Codeberg" -> searchCodeberg(query, includePrereleases)
                        "GitLab" -> searchGitLab(query, includePrereleases)
                        "F-Droid" -> searchFdroid(query)
                        else -> emptyList()
                    }
                    source to Result.success(found)
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    source to Result.failure<List<ApkRelease>>(error)
                }
            }
        }
        val outcomes = jobs.awaitAll()
        val results = outcomes.mapNotNull { it.second.getOrNull() }.flatten()
        val failures = outcomes.mapNotNull { (source, result) ->
            result.exceptionOrNull()?.let { "$source: ${it.message ?: "ошибка источника"}" }
        }
        if (results.isEmpty() && failures.isNotEmpty()) {
            throw IllegalStateException("Не удалось получить результаты. ${failures.joinToString(" · ")}")
        }
        results.distinctBy { it.downloadUrl }.sortedByDescending { it.publishedAt }
    }

    private fun searchGitHub(query: String, includePrereleases: Boolean): List<ApkRelease> {
        val repos = if (isOwnerRepo(query)) {
            JSONArray().put(JSONObject().put("full_name", query).put("description", "").put("stargazers_count", 0))
        } else {
            requestObject("https://api.github.com/search/repositories?q=${encode("$query in:name")}&sort=updated&per_page=30")
                .optJSONArray("items") ?: JSONArray()
        }
        val output = mutableListOf<ApkRelease>()
        for (i in 0 until repos.length()) {
            val repo = repos.optJSONObject(i) ?: continue
            val name = repo.optString("full_name")
            if (name.isBlank()) continue
            val releases = try { requestArray("https://api.github.com/repos/$name/releases?per_page=30") } catch (error: Exception) { throwIfRateLimit(error); continue }
            appendGitHubAssets(output, name, repo, releases, includePrereleases)
        }
        return output
    }

    private fun appendGitHubAssets(output: MutableList<ApkRelease>, name: String, repo: JSONObject, releases: JSONArray, includePrereleases: Boolean) {
        for (i in 0 until releases.length()) {
            val release = releases.optJSONObject(i) ?: continue
            if (release.optBoolean("draft", false)) continue
            if (!includePrereleases && release.optBoolean("prerelease", false)) continue
            val assets = release.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val file = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (!isApk(file, url)) continue
                output += ApkRelease(name, repo.optString("description"), repo.optInt("stargazers_count"),
                    release.optString("tag_name", "Без версии"), release.optString("published_at").take(10),
                    file, url, asset.optLong("size"), release.optString("body").take(1200), "GitHub",
                    release.optBoolean("prerelease", false))
            }
        }
    }

    private fun searchCodeberg(query: String, includePrereleases: Boolean): List<ApkRelease> {
        val repos = if (isOwnerRepo(query)) {
            JSONArray().put(JSONObject().put("full_name", query).put("description", "").put("stars_count", 0))
        } else {
            requestObject("https://codeberg.org/api/v1/repos/search?q=${encode(query)}&limit=30").optJSONArray("data") ?: JSONArray()
        }
        val output = mutableListOf<ApkRelease>()
        for (i in 0 until repos.length()) {
            val repo = repos.optJSONObject(i) ?: continue
            val name = repo.optString("full_name")
            if (name.isBlank()) continue
            val releases = try { requestArray("https://codeberg.org/api/v1/repos/$name/releases?limit=30") } catch (_: Exception) { continue }
            for (j in 0 until releases.length()) {
                val release = releases.optJSONObject(j) ?: continue
                if (release.optBoolean("draft", false) || (!includePrereleases && release.optBoolean("prerelease", false))) continue
                val assets = release.optJSONArray("assets") ?: continue
                for (k in 0 until assets.length()) {
                    val asset = assets.optJSONObject(k) ?: continue
                    val file = asset.optString("name")
                    val url = asset.optString("browser_download_url").ifBlank { asset.optString("url") }
                    if (!isApk(file, url)) continue
                    output += ApkRelease(name, repo.optString("description"), repo.optInt("stars_count"),
                        release.optString("tag_name", "Без версии"), release.optString("published_at").take(10),
                        file, url, asset.optLong("size"), release.optString("body").take(1200), "Codeberg",
                        release.optBoolean("prerelease", false))
                }
            }
        }
        return output
    }

    private fun searchGitLab(query: String, includePrereleases: Boolean): List<ApkRelease> {
        val projects = if (isOwnerRepo(query)) {
            JSONArray().put(requestObject("https://gitlab.com/api/v4/projects/${encode(query)}"))
        } else {
            requestArray("https://gitlab.com/api/v4/projects?search=${encode(query)}&simple=true&per_page=30&order_by=last_activity_at")
        }
        val output = mutableListOf<ApkRelease>()
        for (i in 0 until projects.length()) {
            val project = projects.optJSONObject(i) ?: continue
            val id = project.optLong("id")
            if (id <= 0) continue
            val name = project.optString("path_with_namespace", project.optString("name"))
            val releases = try { requestArray("https://gitlab.com/api/v4/projects/$id/releases?per_page=30") } catch (_: Exception) { continue }
            for (j in 0 until releases.length()) {
                val release = releases.optJSONObject(j) ?: continue
                val tag = release.optString("tag_name")
                val upcoming = release.optString("upcoming_release").toBoolean()
                if (upcoming || (!includePrereleases && tag.contains(Regex("(?i)(alpha|beta|rc|preview|nightly)")))) continue
                val links = release.optJSONObject("assets")?.optJSONArray("links") ?: JSONArray()
                for (k in 0 until links.length()) {
                    val asset = links.optJSONObject(k) ?: continue
                    val url = asset.optString("direct_asset_url").ifBlank { asset.optString("url") }
                    val file = asset.optString("name").ifBlank { url.substringAfterLast("/") }
                    if (!isApk(file, url)) continue
                    output += ApkRelease(name, project.optString("description"), project.optInt("star_count"),
                        tag.ifBlank { "Без версии" }, release.optString("released_at").take(10),
                        file, url, asset.optLong("size"), release.optString("description").take(1200), "GitLab", false)
                }
            }
        }
        return output
    }

    private fun searchFdroid(query: String): List<ApkRelease> {
        val index = requestObject("https://f-droid.org/repo/index-v1.json")
        val packages = index.optJSONObject("packages") ?: return emptyList()
        val output = mutableListOf<ApkRelease>()
        val needle = normalizeSearchText(query)
        val terms = needle.split(Regex("\\s+")).filter { it.length >= 2 }
        val keys = packages.keys()
        while (keys.hasNext() && output.size < 60) {
            val packageId = keys.next()
            val item = packages.optJSONObject(packageId) ?: continue
            val name = item.optString("name", packageId)
            val summary = item.optString("summary")
            val searchableName = normalizeSearchText("$packageId $name")
            if (terms.isNotEmpty() && !terms.all { searchableName.contains(it) }) continue
            val versionsObject = item.optJSONObject("versions")
            val versionsArray = item.optJSONArray("versions")
            val versions = mutableListOf<JSONObject>()
            if (versionsObject != null) {
                val versionKeys = versionsObject.keys()
                while (versionKeys.hasNext() && versions.size < 5) {
                    versionsObject.optJSONObject(versionKeys.next())?.let { versions.add(it) }
                }
            } else if (versionsArray != null) {
                for (i in 0 until minOf(versionsArray.length(), 5)) {
                    versionsArray.optJSONObject(i)?.let { versions.add(it) }
                }
            }
            versions.sortByDescending { it.optString("added") }
            for (version in versions) {
                val file = version.optString("apkName")
                val url = "https://f-droid.org/repo/$file"
                if (!isApk(file, url)) continue
                output += ApkRelease(packageId, summary, 0, version.optString("versionName", "F-Droid"),
                    version.optString("added").take(10), file, url, version.optLong("size"),
                    "Пакет F-Droid: $packageId", "F-Droid", false)
            }
        }
        return output
    }

    private fun normalizeSearchText(value: String): String =
        value.lowercase(java.util.Locale.ROOT)
            .replace('ё', 'е')
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private fun isOwnerRepo(query: String) = query.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))

    private fun isApk(file: String, url: String): Boolean =
        file.endsWith(".apk", true) && url.startsWith("https://") && !url.contains(" ")

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun throwIfRateLimit(error: Throwable) {
        if (error.message?.contains("ограничил частоту", true) == true) throw IllegalStateException(error.message)
    }

    private fun requestObject(url: String): JSONObject = JSONObject(requestText(url))
    private fun requestArray(url: String): JSONArray = JSONArray(requestText(url))

    private fun requestText(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT
            readTimeout = TIMEOUT
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "VersionHunterX-Android/14.5")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(body).optString("message") }.getOrDefault("")
                val message = if (code == 403 || code == 429) "Источник временно ограничил частоту запросов. Попробуйте позже."
                    else "Ошибка API ($code): ${detail.ifBlank { connection.responseMessage ?: "неизвестная ошибка" }}"
                throw IllegalStateException(message)
            }
            return body
        } finally {
            connection.disconnect()
        }
    }
}
