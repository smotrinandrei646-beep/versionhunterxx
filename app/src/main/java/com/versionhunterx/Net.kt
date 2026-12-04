package com.versionhunterx

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * One downloadable APK asset from a published release or the F-Droid package repository.
 * SHA-256 is only populated when the source provides a trustworthy digest.
 */
data class Apk(
    val src: String, val repo: String, val repoUrl: String, val tag: String,
    val date: String, val file: String, val size: Long, val dl: String, val sha: String,
    val pre: Boolean = false, val notes: String = "", val stars: Int = 0, val desc: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("src", src).put("repo", repo).put("repoUrl", repoUrl)
        .put("tag", tag).put("date", date).put("file", file).put("size", size)
        .put("dl", dl).put("sha", sha).put("pre", pre).put("notes", notes)
        .put("stars", stars).put("desc", desc)

    companion object {
        fun fromJson(o: JSONObject) = Apk(
            o.getString("src"), o.getString("repo"), o.optString("repoUrl"), o.optString("tag"),
            o.optString("date"), o.optString("file"), o.optLong("size"), o.getString("dl"),
            o.optString("sha"), o.optBoolean("pre"), o.optString("notes"), o.optInt("stars"), o.optString("desc"),
        )
    }
}

internal fun JSONArray?.objs(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { i ->
        runCatching { optJSONObject(i) }.getOrNull()
    }

private fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k)
private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
private const val USER_AGENT = "VersionHunterX/13.50 (Android)"
private const val CONNECT_TIMEOUT = 12_000
private const val READ_TIMEOUT = 20_000
private val DIRECT_REPO = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

private fun get(url: String, token: String = ""): String {
    require(url.startsWith("https://", ignoreCase = true)) { "Разрешены только защищённые HTTPS-соединения." }
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT
        readTimeout = READ_TIMEOUT
        instanceFollowRedirects = true
        requestMethod = "GET"
        setRequestProperty("User-Agent", USER_AGENT)
        setRequestProperty("Accept", "application/json")
        if (token.isNotBlank()) {
            when {
                url.startsWith("https://api.github.com/") -> setRequestProperty("Authorization", "Bearer $token")
                url.startsWith("https://api.gitcode.com/") -> setRequestProperty("PRIVATE-TOKEN", token)
            }
        }
    }

    try {
        val code = connection.responseCode
        if (code !in 200..299) {
            val detail = runCatching {
                (connection.errorStream ?: connection.inputStream).bufferedReader().use { it.readText() }
            }.getOrDefault("")
            val message = when (code) {
                401, 403 -> if (detail.contains("rate limit", true))
                    "GitHub ограничил частоту запросов. Добавьте токен в настройках или повторите позже."
                else "Источник отклонил запрос (HTTP $code). Проверьте доступность репозитория."
                404 -> "Репозиторий или релиз не найден (HTTP 404)."
                429 -> "Слишком много запросов. Подождите немного и повторите."
                else -> "Ошибка источника: HTTP $code."
            }
            error(message)
        }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private val requestGate = Semaphore(4)

private suspend fun fanout(
    items: List<JSONObject>,
    f: (JSONObject) -> List<Apk>,
): List<Apk> = coroutineScope {
    items.map { item ->
        async(Dispatchers.IO) {
            requestGate.withPermit {
                runCatching { f(item) }.getOrDefault(emptyList())
            }
        }
    }.awaitAll().flatten()
}

private fun JSONObject.isApkAsset(): Boolean =
    optString("name").trim().lowercase(Locale.ROOT).endsWith(".apk")

private fun isApkLink(name: String, url: String): Boolean {
    val n = name.substringBefore('?').substringBefore('#').trim()
    val u = url.substringBefore('?').substringBefore('#').trim()
    return n.endsWith(".apk", true) || u.endsWith(".apk", true)
}

private fun ghApks(r: JSONObject, name: String, token: String, per: Int): List<Apk> =
    JSONArray(get("https://api.github.com/repos/$name/releases?per_page=$per", token))
        .objs()
        .filter { !it.optBoolean("draft") }
        .flatMap { release ->
            release.optJSONArray("assets").objs()
                .filter { it.isApkAsset() }
                .map { asset ->
                    Apk(
                        src = "GitHub",
                        repo = name,
                        repoUrl = r.str("html_url"),
                        tag = release.str("tag_name"),
                        date = release.str("published_at").take(10),
                        file = asset.str("name"),
                        size = asset.optLong("size"),
                        dl = asset.str("browser_download_url"),
                        sha = asset.str("digest").removePrefix("sha256:"),
                        pre = release.optBoolean("prerelease"),
                        notes = release.str("body").take(1200),
                        stars = r.optInt("stargazers_count"),
                        desc = r.str("description"),
                    )
                }
        }

private fun gitCodeApks(r: JSONObject, name: String, token: String, per: Int): List<Apk> =
    JSONArray(get("https://api.gitcode.com/api/v5/repos/$name/releases?per_page=$per", token))
        .objs().filter { !it.optBoolean("draft") }.flatMap { release ->
            release.optJSONArray("assets").objs().filter { it.isApkAsset() }.map { asset ->
                Apk("GitCode", name, r.str("html_url").ifBlank { r.str("web_url") }, release.str("tag_name"),
                    release.str("created_at").take(10), asset.str("name"), asset.optLong("size"),
                    asset.str("browser_download_url"), asset.str("digest").removePrefix("sha256:"),
                    release.optBoolean("prerelease"), release.str("body").take(1200),
                    r.optInt("stargazers_count"), r.str("description"))
            }
        }

private fun giteeApks(r: JSONObject, name: String, token: String, per: Int): List<Apk> =
    JSONArray(get("https://gitee.com/api/v5/repos/$name/releases?per_page=$per" + (if (token.isNotBlank()) "&access_token=${enc(token)}" else ""), token))
        .objs().filter { !it.optBoolean("draft") }.flatMap { release ->
            release.optJSONArray("assets").objs().filter { it.isApkAsset() }.map { asset ->
                Apk("Gitee", name, r.str("html_url"), release.str("tag_name"), release.str("created_at").take(10),
                    asset.str("name"), asset.optLong("size"), asset.str("browser_download_url").ifBlank { asset.str("url") },
                    asset.str("digest").removePrefix("sha256:"), release.optBoolean("prerelease"),
                    release.str("body").take(1200), r.optInt("stargazers_count"), r.str("description"))
            }
        }

private fun cbApks(r: JSONObject, name: String, per: Int): List<Apk> =
    JSONArray(get("https://codeberg.org/api/v1/repos/$name/releases?limit=$per"))
        .objs()
        .filter { !it.optBoolean("draft") }
        .flatMap { release ->
            release.optJSONArray("assets").objs()
                .filter { it.isApkAsset() }
                .map { asset ->
                    Apk(
                        src = "Codeberg",
                        repo = name,
                        repoUrl = r.str("html_url"),
                        tag = release.str("tag_name"),
                        date = release.str("published_at").take(10),
                        file = asset.str("name"),
                        size = asset.optLong("size"),
                        dl = asset.str("browser_download_url"),
                        sha = "",
                        pre = release.optBoolean("prerelease"),
                        notes = release.str("body").take(1200),
                        stars = r.optInt("stars_count"),
                        desc = r.str("description"),
                    )
                }
        }

private fun glApks(r: JSONObject, per: Int): List<Apk> {
    val id = r.optInt("id")
    if (id <= 0) return emptyList()
    return JSONArray(get("https://gitlab.com/api/v4/projects/$id/releases?per_page=$per"))
        .objs()
        .flatMap { release ->
            release.optJSONObject("assets")?.optJSONArray("links").objs()
                .filter { link -> isApkLink(link.str("name"), link.str("direct_asset_url").ifBlank { link.str("url") }) }
                .map { link ->
                    Apk(
                        src = "GitLab",
                        repo = r.str("path_with_namespace"),
                        repoUrl = r.str("web_url"),
                        tag = release.str("tag_name"),
                        date = release.str("released_at").take(10),
                        file = link.str("name").ifBlank { link.str("url").substringAfterLast('/') },
                        size = 0,
                        dl = link.str("direct_asset_url").ifBlank { link.str("url") },
                        sha = "",
                        pre = release.optBoolean("upcoming_release"),
                        notes = release.str("description").take(1200),
                        stars = r.optInt("star_count"),
                        desc = r.str("description"),
                    )
                }
        }
}

private fun one(src: String, repo: String, token: String, per: Int): List<Apk> {
    require(DIRECT_REPO.matches(repo)) { "Укажите репозиторий в формате owner/repo." }
    return when (src) {
        "GitHub" -> ghApks(JSONObject(get("https://api.github.com/repos/$repo", token)), repo, token, per)
        "Codeberg" -> cbApks(JSONObject(get("https://codeberg.org/api/v1/repos/$repo")), repo, per)
        "GitCode" -> gitCodeApks(JSONObject(get("https://api.gitcode.com/api/v5/repos/$repo", token)), repo, token, per)
        "Gitee" -> giteeApks(JSONObject(get("https://gitee.com/api/v5/repos/$repo" + (if (token.isNotBlank()) "?access_token=${enc(token)}" else ""), token)), repo, token, per)
        "GitLab" -> glApks(JSONObject(get("https://gitlab.com/api/v4/projects/${enc(repo)}")), per)
        else -> emptyList()
    }
}

object Sources {
    val all = listOf("GitHub", "Codeberg", "GitLab", "GitCode", "Gitee", "F-Droid", "Мои")

    suspend fun search(src: String, q0: String, token: String, depth: Int): List<Apk> =
        withContext(Dispatchers.IO) {
            val q = q0.trim()
            require(q.isNotEmpty()) { "Введите название приложения или owner/repo." }
            val count = depth.coerceIn(1, 20)
            when (src) {
                "GitHub" -> {
                    val repos = if (DIRECT_REPO.matches(q)) {
                        listOf(JSONObject(get("https://api.github.com/repos/$q", token)))
                    } else {
                        JSONObject(get("https://api.github.com/search/repositories?q=${enc("$q android")}&per_page=$count", token))
                            .optJSONArray("items").objs()
                    }
                    fanout(repos) { repo ->
                        val fullName = repo.str("full_name")
                        if (fullName.isBlank()) emptyList() else ghApks(repo, fullName, token, 3)
                    }
                }
                "GitCode" -> {
                    val suffix = if (token.isNotBlank()) "&access_token=${enc(token)}" else ""
                    val repos = if (DIRECT_REPO.matches(q)) {
                        listOf(JSONObject(get("https://api.gitcode.com/api/v5/repos/$q", token)))
                    } else {
                        JSONArray(get("https://api.gitcode.com/api/v5/search/repositories?q=${enc(q)}&per_page=${count.coerceAtMost(20)}$suffix", token)).objs()
                    }
                    fanout(repos) { repo ->
                        val fullName = repo.str("full_name")
                        if (fullName.isBlank()) emptyList() else gitCodeApks(repo, fullName, token, 3)
                    }
                }
                "Gitee" -> {
                    val suffix = if (token.isNotBlank()) "&access_token=${enc(token)}" else ""
                    val repos = if (DIRECT_REPO.matches(q)) {
                        listOf(JSONObject(get("https://gitee.com/api/v5/repos/$q" + (if (token.isNotBlank()) "?access_token=${enc(token)}" else ""), token)))
                    } else {
                        JSONArray(get("https://gitee.com/api/v5/search/repositories?q=${enc(q)}&per_page=$count$suffix", token)).objs()
                    }
                    fanout(repos) { repo ->
                        val fullName = repo.str("full_name")
                        if (fullName.isBlank()) emptyList() else giteeApks(repo, fullName, token, 3)
                    }
                }
                "Codeberg" -> {
                    val repos = JSONObject(get("https://codeberg.org/api/v1/repos/search?q=${enc(q)}&limit=$count"))
                        .optJSONArray("data").objs()
                    fanout(repos) { repo ->
                        val fullName = repo.str("full_name")
                        if (fullName.isBlank()) emptyList() else cbApks(repo, fullName, 3)
                    }
                }
                "GitLab" -> {
                    val repos = JSONArray(get("https://gitlab.com/api/v4/projects?search=${enc(q)}&per_page=$count&order_by=star_count"))
                        .objs()
                    fanout(repos) { repo -> glApks(repo, 3) }
                }
                "F-Droid" -> {
                    val apps = JSONObject(get("https://search.f-droid.org/api/search_apps?q=${enc(q)}"))
                        .optJSONArray("apps").objs().take(count)
                    fanout(apps) { app ->
                        val packageUrl = app.str("url")
                        val packageId = packageUrl.trimEnd('/').substringAfterLast('/')
                        if (packageId.isBlank()) emptyList() else {
                            val packages = JSONObject(get("https://f-droid.org/api/v1/packages/$packageId"))
                                .optJSONArray("packages").objs()
                            packages.take(3).mapNotNull { pkg ->
                                val versionCode = pkg.optLong("versionCode")
                                val apkName = "${packageId}_$versionCode.apk"
                                val downloadUrl = "https://f-droid.org/repo/$apkName"
                                if (versionCode <= 0) null else Apk(
                                    src = "F-Droid",
                                    repo = packageId,
                                    repoUrl = packageUrl,
                                    tag = pkg.str("versionName"),
                                    date = "",
                                    file = apkName,
                                    size = 0,
                                    dl = downloadUrl,
                                    sha = pkg.str("hash"),
                                    desc = app.str("summary").ifBlank { app.str("name") },
                                )
                            }
                        }
                    }
                }
                else -> emptyList()
            }
        }

    // Entries use the format "GitHub|owner/repo". A query of "*" lists all saved repositories.
    suspend fun custom(entries: List<String>, q0: String, token: String): List<Apk> =
        withContext(Dispatchers.IO) {
            val query = q0.trim()
            val found = coroutineScope {
                entries.map { entry ->
                    async(Dispatchers.IO) {
                        val parts = entry.split("|", limit = 2)
                        val source = parts.getOrElse(0) { "" }
                        val repo = parts.getOrElse(1) { "" }
                        runCatching { one(source, repo, token, 3) }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }
            if (query == "*") found
            else found.filter { apk ->
                listOf(apk.repo, apk.file, apk.tag).any { it.contains(query, ignoreCase = true) }
            }
        }

    suspend fun repoReleases(src: String, repo: String, token: String, per: Int): List<Apk> =
        withContext(Dispatchers.IO) { one(src, repo, token, per.coerceIn(1, 30)) }

    suspend fun fdroidLatest(pkg: String): Pair<String, Long>? = withContext(Dispatchers.IO) {
        val packages = JSONObject(get("https://f-droid.org/api/v1/packages/$pkg"))
            .optJSONArray("packages").objs()
        packages.maxByOrNull { it.optLong("versionCode") }
            ?.let { it.str("versionName") to it.optLong("versionCode") }
    }

    suspend fun latestTag(src: String, repo: String, token: String): String? = withContext(Dispatchers.IO) {
        when (src) {
            "GitHub" -> JSONObject(get("https://api.github.com/repos/$repo/releases/latest", token))
                .str("tag_name").ifBlank { null }
            "Codeberg" -> JSONObject(get("https://codeberg.org/api/v1/repos/$repo/releases/latest"))
                .str("tag_name").ifBlank { null }
            "GitCode" -> JSONArray(get("https://api.gitcode.com/api/v5/repos/$repo/releases?per_page=1", token))
                .objs().firstOrNull()?.str("tag_name")?.ifBlank { null }
            "Gitee" -> JSONArray(get("https://gitee.com/api/v5/repos/$repo/releases?per_page=1" + (if (token.isNotBlank()) "&access_token=${enc(token)}" else ""), token))
                .objs().firstOrNull()?.str("tag_name")?.ifBlank { null }
            "GitLab" -> JSONArray(get("https://gitlab.com/api/v4/projects/${enc(repo)}/releases?per_page=1"))
                .objs().firstOrNull()?.str("tag_name")?.ifBlank { null }
            else -> null
        }
    }
}
