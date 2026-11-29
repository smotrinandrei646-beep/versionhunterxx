package com.versionhunterx.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

private fun prefs(ctx: Context) = ctx.getSharedPreferences("vhx_store", Context.MODE_PRIVATE)

class FavoritesStore(private val ctx: Context) {
    fun all(): List<RepoResult> = runCatching {
        val a = JSONArray(prefs(ctx).getString("favs", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            RepoResult(Source.valueOf(it.getString("s")), it.getString("n"), it.optString("d"), it.optInt("st"), it.getString("u"))
        }
    }.getOrDefault(emptyList())

    fun isFav(r: RepoResult) = all().any { it.source == r.source && it.fullName == r.fullName }

    fun toggle(r: RepoResult): Boolean {
        val list = all().toMutableList()
        val existed = list.removeAll { it.source == r.source && it.fullName == r.fullName }
        if (!existed) list.add(0, r)
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("s", it.source.name).put("n", it.fullName).put("d", it.description).put("st", it.stars).put("u", it.pageUrl)) }
        prefs(ctx).edit().putString("favs", a.toString()).apply()
        return !existed
    }
}

class HistoryStore(private val ctx: Context) {
    fun all(): List<String> = runCatching {
        val a = JSONArray(prefs(ctx).getString("hist", "[]")); (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    fun add(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        val list = (listOf(t) + all().filter { !it.equals(t, true) }).take(50)
        prefs(ctx).edit().putString("hist", JSONArray(list).toString()).apply()
    }

    fun remove(q: String) = prefs(ctx).edit().putString("hist", JSONArray(all() - q).toString()).apply()
    fun clear() = prefs(ctx).edit().remove("hist").apply()
}

/** Приложения, за обновлениями которых следим. */
class TrackedStore(private val ctx: Context) {
    fun all(): List<Tracked> = runCatching {
        val a = JSONArray(prefs(ctx).getString("tracked", "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Tracked(Source.valueOf(it.getString("s")), it.getString("n"), it.optString("p").ifBlank { null }, it.optString("v").ifBlank { null })
        }
    }.getOrDefault(emptyList())

    fun add(t: Tracked) = save(all().filter { !(it.source == t.source && it.fullName == t.fullName) } + t)
    fun remove(t: Tracked) = save(all().filter { !(it.source == t.source && it.fullName == t.fullName) })

    private fun save(list: List<Tracked>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("s", it.source.name).put("n", it.fullName).put("p", it.packageName ?: "").put("v", it.installedVersion ?: "")) }
        prefs(ctx).edit().putString("tracked", a.toString()).apply()
    }
}
