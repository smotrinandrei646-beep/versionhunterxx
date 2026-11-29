package com.versionhunterx.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
private const val TTL = 10 * 60 * 1000L

object SourceSearch {

    suspend fun searchAll(query: String, opts: SearchOptions = SearchOptions(), githubToken: String? = null): List<RepoResult> = coroutineScope {
        val jobs = buildList {
            if (Source.GITHUB in opts.sources) add(async { runCatching { github(query, githubToken) } })
            if (Source.CODEBERG in opts.sources) add(async { runCatching { codeberg(query) } })
            if (Source.GITLAB in opts.sources) add(async { runCatching { gitlab(query) } })
            if (Source.FDROID in opts.sources) add(async { runCatching { fdroid(query) } })
        }
        val results = jobs.map { it.await() }
        // если все источники упали и последняя причина — лимит, пробросим её наверх
        if (results.isNotEmpty() && results.all { it.isFailure }) results.first().exceptionOrNull()?.let { throw it }
        results.flatMap { it.getOrDefault(emptyList()) }
            .filter { it.stars >= opts.minStars && (!opts.onlyWithApk || it.apks.isNotEmpty()) }
            .sortedWith(compareByDescending<RepoResult> { it.apks.isNotEmpty() }.thenByDescending { it.stars })
    }

    private fun ghHeaders(token: String?) = buildMap {
        put("Accept", "application/vnd.github+json")
        if (!token.isNullOrBlank()) put("Authorization", "Bearer $token")
    }

    suspend fun github(q: String, token: String?): List<RepoResult> {
        val body = Http.get("https://api.github.com/search/repositories?q=${enc("$q android")}&sort=stars&per_page=15", ghHeaders(token), TTL)
            ?: return emptyList()
        val items = JSONObject(body).getJSONArray("items")
        return (0 until items.length()).map { items.getJSONObject(it) }.map { o ->
            val full = o.getString("full_name")
            val rel = runCatching { releases(Source.GITHUB, full, token, 1).firstOrNull { !it.prerelease } }.getOrNull()
            RepoResult(Source.GITHUB, full, o.optString("description", ""), o.optInt("stargazers_count"),
                o.getString("html_url"), rel?.tag, rel?.apks.orEmpty(), o.optString("language").ifBlank { null }, o.optString("pushed_at").ifBlank { null })
        }
    }

    suspend fun codeberg(q: String): List<RepoResult> {
        val body = Http.get("https://codeberg.org/api/v1/repos/search?q=${enc(q)}&sort=stars&limit=15", ttlMs = TTL) ?: return emptyList()
        val data = JSONObject(body).getJSONArray("data")
        return (0 until data.length()).map { data.getJSONObject(it) }.map { o ->
            val full = o.getString("full_name")
            val rel = runCatching { releases(Source.CODEBERG, full, null, 1).firstOrNull { !it.prerelease } }.getOrNull()
            RepoResult(Source.CODEBERG, full, o.optString("description", ""), o.optInt("stars_count"),
                o.getString("html_url"), rel?.tag, rel?.apks.orEmpty(), o.optString("language").ifBlank { null }, o.optString("updated_at").ifBlank { null })
        }
    }

    suspend fun gitlab(q: String): List<RepoResult> {
        val body = Http.get("https://gitlab.com/api/v4/projects?search=${enc(q)}&order_by=star_count&per_page=10", ttlMs = TTL) ?: return emptyList()
        val arr = JSONArray(body)
        return (0 until arr.length()).map { arr.getJSONObject(it) }.map { o ->
            val full = o.getString("path_with_namespace")
            val rel = runCatching { releases(Source.GITLAB, full, null, 1).firstOrNull() }.getOrNull()
            RepoResult(Source.GITLAB, full, o.optString("description", ""), o.optInt("star_count"),
                o.getString("web_url"), rel?.tag, rel?.apks.orEmpty(), null, o.optString("last_activity_at").ifBlank { null })
        }
    }

    /** F-Droid: точный поиск по имени пакета (например org.schabi.newpipe). */
    suspend fun fdroid(q: String): List<RepoResult> {
        val pkg = q.trim()
        if (!Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$").matches(pkg)) return emptyList()
        val body = Http.get("https://f-droid.org/api/v1/packages/$pkg", ttlMs = TTL) ?: return emptyList()
        val o = JSONObject(body)
        val vc = o.optLong("suggestedVersionCode")
        val list = o.optJSONArray("packages") ?: JSONArray()
        val ver = (0 until list.length()).map { list.getJSONObject(it) }.firstOrNull { it.optLong("versionCode") == vc }?.optString("versionName")
        val apk = ApkAsset("${pkg}_$vc.apk", "https://f-droid.org/repo/${pkg}_$vc.apk")
        return listOf(RepoResult(Source.FDROID, pkg, "Пакет из F-Droid (проверенный открытый каталог)", 0, "https://f-droid.org/packages/$pkg/", ver, listOf(apk)))
    }

    /** Все версии (релизы) репозитория. */
    suspend fun releases(source: Source, full: String, token: String? = null, limit: Int = 20): List<ReleaseInfo> = when (source) {
        Source.GITHUB -> Http.get("https://api.github.com/repos/$full/releases?per_page=$limit", ghHeaders(token), TTL)
            ?.let { parseGiteaLike(it) }.orEmpty()
        Source.CODEBERG -> Http.get("https://codeberg.org/api/v1/repos/$full/releases?limit=$limit", ttlMs = TTL)
            ?.let { parseGiteaLike(it) }.orEmpty()
        Source.GITLAB -> Http.get("https://gitlab.com/api/v4/projects/${enc(full)}/releases?per_page=$limit", ttlMs = TTL)
            ?.let { parseGitlab(it) }.orEmpty()
        else -> emptyList()
    }

    /** README репозитория (сырой текст). */
    suspend fun readme(source: Source, full: String, token: String? = null): String? = when (source) {
        Source.GITHUB -> Http.get("https://api.github.com/repos/$full/readme", ghHeaders(token) + ("Accept" to "application/vnd.github.raw"), TTL)
        Source.CODEBERG -> Http.get("https://codeberg.org/api/v1/repos/$full/raw/README.md", ttlMs = TTL)
        Source.GITLAB -> Http.get("https://gitlab.com/api/v4/projects/${enc(full)}/repository/files/README.md/raw?ref=HEAD", ttlMs = TTL)
        else -> null
    }

    private fun assets(arr: JSONArray?, nameKey: String, urlKey: String, sizeKey: String?): List<ApkAsset> {
        if (arr == null) return emptyList()
        val all = (0 until arr.length()).map { arr.getJSONObject(it) }
        val urls = all.associate { it.optString(nameKey) to it.optString(urlKey).ifBlank { it.optString("url") } }
        return all.filter { it.optString(nameKey).endsWith(".apk", true) }.map { o ->
            val n = o.getString(nameKey)
            val url = o.optString(urlKey).ifBlank { o.optString("url") }
            ApkAsset(n, url, sizeKey?.let { o.optLong(it) } ?: 0L, urls["$n.sha256"] ?: urls["$n.sha256sum"] ?: urls["$n.sha256.txt"])
        }
    }

    private fun parseGiteaLike(json: String): List<ReleaseInfo> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { arr.getJSONObject(it) }.filter { !it.optBoolean("draft") }.map { r ->
            ReleaseInfo(r.optString("tag_name"), r.optString("name"), r.optString("published_at").ifBlank { null },
                r.optString("body"), r.optBoolean("prerelease"), assets(r.optJSONArray("assets"), "name", "browser_download_url", "size"))
        }
    }

    private fun parseGitlab(json: String): List<ReleaseInfo> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { arr.getJSONObject(it) }.map { r ->
            val links = r.optJSONObject("assets")?.optJSONArray("links")
            ReleaseInfo(r.optString("tag_name"), r.optString("name"), r.optString("released_at").ifBlank { null },
                r.optString("description"), false, assets(links, "name", "direct_asset_url", null))
        }
    }
}

/** Google Play — только открыть официальный поиск. Скачивание APK оттуда не реализуется. */
object StoreLinks {
    fun openGooglePlay(ctx: Context, query: String) =
        open(ctx, "market://search?q=${enc(query)}&c=apps", "https://play.google.com/store/search?q=${enc(query)}&c=apps")

    fun openGooglePlayPackage(ctx: Context, pkg: String) =
        open(ctx, "market://details?id=$pkg", "https://play.google.com/store/apps/details?id=$pkg")

    fun openFDroid(ctx: Context, query: String) =
        open(ctx, "https://search.f-droid.org/?q=${enc(query)}", "https://search.f-droid.org/?q=${enc(query)}")

    fun openUrl(ctx: Context, url: String) = open(ctx, url, url)

    private fun open(ctx: Context, primary: String, fallback: String) {
        fun i(u: String) = Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i(primary)) } catch (_: Exception) { ctx.startActivity(i(fallback)) }
    }
}
