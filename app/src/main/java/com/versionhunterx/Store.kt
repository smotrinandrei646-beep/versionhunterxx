package com.versionhunterx

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("vhx", Context.MODE_PRIVATE)

    var token: String
        get() = p.getString("token", "") ?: ""
        set(v) { p.edit().putString("token", v).apply() }
    var theme: Int
        get() = p.getInt("theme", 0)
        set(v) { p.edit().putInt("theme", v).apply() }
    var dynamic: Boolean
        get() = p.getBoolean("dyn", true)
        set(v) { p.edit().putBoolean("dyn", v).apply() }
    var abiOnly: Boolean
        get() = p.getBoolean("abi", true)
        set(v) { p.edit().putBoolean("abi", v).apply() }
    var showPre: Boolean
        get() = p.getBoolean("pre", true)
        set(v) { p.edit().putBoolean("pre", v).apply() }
    var autoInstall: Boolean
        get() = p.getBoolean("auto", false)
        set(v) { p.edit().putBoolean("auto", v).apply() }
    var bgCheck: Boolean
        get() = p.getBoolean("bg", false)
        set(v) { p.edit().putBoolean("bg", v).apply() }
    var wifiOnly: Boolean
        get() = p.getBoolean("wifi", false)
        set(v) { p.edit().putBoolean("wifi", v).apply() }
    var maxAge: Int
        get() = p.getInt("maxage", 0)
        set(v) { p.edit().putInt("maxage", v).apply() }
    var bgHours: Int
        get() = p.getInt("bghours", 6)
        set(v) { p.edit().putInt("bghours", v).apply() }
    var depth: Int
        get() = p.getInt("depth", 6)
        set(v) { p.edit().putInt("depth", v).apply() }
    var sort: Int
        get() = p.getInt("sort", 0)
        set(v) { p.edit().putInt("sort", v).apply() }
    var verifiedOnly: Boolean
        get() = p.getBoolean("verifiedOnly", false)
        set(v) { p.edit().putBoolean("verifiedOnly", v).apply() }
    var accent: Int
        get() = p.getInt("accent", 0)
        set(v) { p.edit().putInt("accent", v).apply() }

    fun favorites(): List<Apk> = runCatching {
        JSONArray(p.getString("fav", "[]")).objs().map { Apk.fromJson(it) }
    }.getOrDefault(emptyList())

    fun saveFavorites(l: List<Apk>) {
        p.edit().putString("fav", JSONArray(l.map { it.toJson() }).toString()).apply()
    }

    fun history(): List<String> = runCatching {
        val a = JSONArray(p.getString("hist", "[]")); (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    fun saveHistory(l: List<String>) { p.edit().putString("hist", JSONArray(l).toString()).apply() }

    fun seen(): Map<String, String> = runCatching {
        val o = JSONObject(p.getString("seen", "{}")); o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    fun saveSeen(m: Map<String, String>) { p.edit().putString("seen", JSONObject(m).toString()).apply() }

    fun customRepos(): List<String> = runCatching {
        val a = JSONArray(p.getString("custom", "[]")); (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    fun saveCustom(l: List<String>) { p.edit().putString("custom", JSONArray(l).toString()).apply() }

    fun sources(): Set<String> = p.getStringSet("src", null) ?: setOf("GitHub", "Codeberg", "GitLab", "GitCode", "Gitee", "F-Droid")
    fun saveSources(s: Set<String>) { p.edit().putStringSet("src", s).apply() }
}
