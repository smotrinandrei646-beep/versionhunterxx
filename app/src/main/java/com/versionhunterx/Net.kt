package com.versionhunterx

import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Apk(
    val src: String, val repo: String, val repoUrl: String, val tag: String,
    val date: String, val file: String, val size: Long, val dl: String, val sha: String,
    val pre: Boolean = false, val notes: String = "", val stars: Int = 0, val desc: String = "",
) {
    fun toJson(): JSONObject = JSONObject().put("src", src).put("repo", repo).put("repoUrl", repoUrl)
        .put("tag", tag).put("date", date).put("file", file).put("size", size).put("dl", dl)
        .put("sha", sha).put("pre", pre).put("notes", notes).put("stars", stars).put("desc", desc)

    companion object {
        fun fromJson(o: JSONObject) = Apk(
            o.getString("src"), o.getString("repo"), o.optString("repoUrl"), o.optString("tag"),
            o.optString("date"), o.optString("file"), o.optLong("size"), o.getString("dl"),
            o.optString("sha"), o.optBoolean("pre"), o.optString("notes"), o.optInt("stars"), o.optString("desc"),
        )
    }
}

internal fun JSONArray?.objs(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

private fun JSONObject.str(k: String) = if (isNull(k)) "" else optString(k)
private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

private fun get(url: String, token: String = ""): String {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 10_000
    c.readTimeout = 15_000
    c.setRequestProperty("User-Agent", "VersionHunterX")
    c.setRequestProperty("Accept", "application/json")
    if (token.isNotBlank()) c.setRequestProperty("Authorization", "Bearer $token")
    try {
        if (c.responseCode != 200) error("HTTP ${c.responseCode}")
        return c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}

private suspend fun fanout(items: List<JSONObject>, f: (JSONObject) -> List<Apk>): List<Apk> =
    coroutineScope {
        items.map { async(Dispatchers.IO) { runCatching { f(it) }.getOrDefault(emptyList()) } }
            .awaitAll().flatten()
    }

private fun JSONObject.isApk() = optString("name").endsWith(".apk", true)
private val DIRECT = Regex("^[\\w.-]+/[\\w.-]+$")

private fun ghApks(r: JSONObject, name: String, token: String, per: Int): List<Apk> =
    JSONArray(get("https://api.github.com/repos/$name/releases?per_page=$per", token)).objs()
        .filter { !it.optBoolean("draft") }
        .flatMap { rel ->
            rel.optJSONArray("assets").objs().filter { it.isApk() }.map { a ->
                Apk("GitHub", name, r.str("html_url"), rel.str("tag_name"),
                    rel.str("published_at").take(10), a.getString("name"), a.optLong("size"),
                    a.getString("browser_download_url"), a.str("digest").removePrefix("sha256:"),
                    pre = rel.optBoolean("prerelease"), notes = rel.str("body").take(800),
                    stars = r.optInt("stargazers_count"), desc = r.str("description"))
            }
        }

private fun cbApks(r: JSONObject, name: String, per: Int): List<Apk> =
    JSONArray(get("https://codeberg.org/api/v1/repos/$name/releases?limit=$per")).objs()
        .filter { !it.optBoolean("draft") }
        .flatMap { rel ->
            rel.optJSONArray("assets").objs().filter { it.isApk() }.map { a ->
                Apk("Codeberg", name, r.str("html_url"), rel.str("tag_name"),
                    rel.str("published_at").take(10), a.getString("name"), a.optLong("size"),
                    a.getString("browser_download_url"), "",
                    pre = rel.optBoolean("prerelease"), notes = rel.str("body").take(800),
                    stars = r.optInt("stars_count"), desc = r.str("description"))
            }
        }

private fun glApks(r: JSONObject, per: Int): List<Apk> {
    val id = r.getInt("id")
    return JSONArray(get("https://gitlab.com/api/v4/projects/$id/releases?per_page=$per")).objs().flatMap { rel ->
        rel.optJSONObject("assets")?.optJSONArray("links").objs()
            .filter { (it.optString("name") + it.optString("url")).contains(".apk", true) }
            .map { l ->
                Apk("GitLab", r.getString("path_with_namespace"), r.str("web_url"),
                    rel.str("tag_name"), rel.str("released_at").take(10),
                    l.str("name"), 0, l.str("direct_asset_url").ifBlank { l.str("url") }, "",
                    pre = rel.optBoolean("upcoming_release"), notes = rel.str("description").take(800),
                    stars = r.optInt("star_count"), desc = r.str("description"))
            }
    }
}

private fun one(src: String, repo: String, token: String, per: Int): List<Apk> = when (src) {
    "GitHub" -> ghApks(JSONObject(get("https://api.github.com/repos/$repo", token)), repo, token, per)
    "Codeberg" -> cbApks(JSONObject(get("https://codeberg.org/api/v1/repos/$repo")), repo, per)
    "GitLab" -> glApks(JSONObject(get("https://gitlab.com/api/v4/projects/${enc(repo)}")), per)
    else -> emptyList()
}

object Sources {
    val all = listOf("GitHub", "Codeberg", "GitLab", "F-Droid", "Мои")

    suspend fun search(src: String, q0: String, token: String, depth: Int): List<Apk> =
        withContext(Dispatchers.IO) {
            val q = q0.trim()
            when (src) {
                "GitHub" -> {
                    val repos = if (DIRECT.matches(q)) listOf(JSONObject(get("https://api.github.com/repos/$q", token)))
                    else JSONObject(get("https://api.github.com/search/repositories?q=${enc("$q android")}&per_page=$depth", token))
                        .getJSONArray("items").objs()
                    fanout(repos) { r -> ghApks(r, r.getString("full_name"), token, 3) }
                }
                "Codeberg" -> {
                    val repos = JSONObject(get("https://codeberg.org/api/v1/repos/search?q=${enc(q)}&limit=$depth"))
                        .getJSONArray("data").objs()
                    fanout(repos) { r -> cbApks(r, r.getString("full_name"), 3) }
                }
                "GitLab" -> {
                    val repos = JSONArray(get("https://gitlab.com/api/v4/projects?search=${enc(q)}&per_page=$depth&order_by=star_count")).objs()
                    fanout(repos) { r -> glApks(r, 3) }
                }
                else -> {
                    val apps = JSONObject(get("https://search.f-droid.org/api/search_apps?q=${enc(q)}"))
                        .optJSONArray("apps").objs().take(depth)
                    fanout(apps) { a ->
                        val url = a.str("url")
                        val id = url.trimEnd('/').substringAfterLast('/')
                        JSONObject(get("https://f-droid.org/api/v1/packages/$id")).optJSONArray("packages").objs().take(3).map { p ->
                            val vc = p.optLong("versionCode")
                            Apk("F-Droid", id, url, p.str("versionName"), "", "${id}_$vc.apk", 0,
                                "https://f-droid.org/repo/${id}_$vc.apk", "",
                                desc = a.str("summary").ifBlank { a.str("name") })
                        }
                    }
                }
            }
        }

    // Свои репозитории: записи вида "GitHub|owner/repo". Запрос "*" показывает всё.
    suspend fun custom(entries: List<String>, q0: String, token: String): List<Apk> = withContext(Dispatchers.IO) {
        val q = q0.trim()
        val all = coroutineScope {
            entries.map { e ->
                async {
                    val p = e.split("|", limit = 2)
                    runCatching { one(p[0], p.getOrElse(1) { "" }, token, 3) }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten()
        }
        if (q == "*") all else all.filter { (it.repo + it.file + it.tag + it.desc).contains(q, true) }.ifEmpty { all }
    }

    suspend fun repoReleases(src: String, repo: String, token: String, per: Int): List<Apk> =
        withContext(Dispatchers.IO) { one(src, repo, token, per) }

    suspend fun fdroidLatest(pkg: String): Pair<String, Long>? = withContext(Dispatchers.IO) {
        JSONObject(get("https://f-droid.org/api/v1/packages/$pkg")).optJSONArray("packages").objs()
            .maxByOrNull { it.optLong("versionCode") }?.let { it.str("versionName") to it.optLong("versionCode") }
    }

    suspend fun latestTag(src: String, repo: String, token: String): String? = withContext(Dispatchers.IO) {
        when (src) {
            "GitHub" -> JSONObject(get("https://api.github.com/repos/$repo/releases/latest", token)).str("tag_name").ifBlank { null }
            "Codeberg" -> JSONObject(get("https://codeberg.org/api/v1/repos/$repo/releases/latest")).str("tag_name").ifBlank { null }
            "GitLab" -> JSONArray(get("https://gitlab.com/api/v4/projects/${enc(repo)}/releases?per_page=1")).objs()
                .firstOrNull()?.str("tag_name")?.ifBlank { null }
            else -> null
        }
    }
}
