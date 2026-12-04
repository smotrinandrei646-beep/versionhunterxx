package com.versionhunterx.app

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

object VersionHunterBackup {
    private const val FORMAT = "VersionHunterXBackup"
    private const val VERSION = 1

    private val allowedKeys = setOf(
        "include_prereleases",
        "wifi_only",
        "save_history",
        "notify_downloads",
        "show_architecture",
        "show_release_notes",
        "last_query",
        "search_history",
        "selected_sources",
        "release_days",
        "sort_mode",
        "abi_filter",
        "modded_search_enabled",
        "quick_mod_shortcuts",
        "appearance_theme",
        "appearance_accent",
        "appearance_cards",
        "appearance_density",
        "appearance_navigation",
        "appearance_font_scale",
        "appearance_animations",
        "appearance_logo",
        "appearance_gradient",
        "appearance_dividers",
        "appearance_badges"
    )

    private fun isAllowed(key: String): Boolean =
        key in allowedKeys ||
            key.startsWith("favorite_") ||
            key.startsWith("favorite_data_") ||
            key.startsWith("download_sha256_")

    fun export(preferences: SharedPreferences): String {
        val values = JSONObject()
        preferences.all.forEach { (key, value) ->
            if (!isAllowed(key)) return@forEach
            val entry = JSONObject()
            when (value) {
                is String -> entry.put("type", "string").put("value", value)
                is Boolean -> entry.put("type", "boolean").put("value", value)
                is Int -> entry.put("type", "int").put("value", value)
                is Long -> entry.put("type", "long").put("value", value)
                is Float -> entry.put("type", "float").put("value", value.toDouble())
                is Set<*> -> {
                    val array = JSONArray()
                    value.filterIsInstance<String>().forEach { array.put(it) }
                    entry.put("type", "stringSet").put("value", array)
                }
                else -> return@forEach
            }
            values.put(key, entry)
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("createdAt", System.currentTimeMillis())
            .put("values", values)
            .toString(2)
    }

    fun restore(preferences: SharedPreferences, raw: String): Int {
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "Это не резервная копия VersionHunterX." }
        require(root.optInt("version") in 1..VERSION) { "Версия резервной копии не поддерживается." }
        val values = root.optJSONObject("values") ?: throw IllegalArgumentException("В копии нет данных.")
        val editor = preferences.edit()
        var restored = 0
        val keys = values.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (!isAllowed(key)) continue
            val entry = values.optJSONObject(key) ?: continue
            val value = entry.opt("value")
            when (entry.optString("type")) {
                "string" -> if (value is String) editor.putString(key, value) else continue
                "boolean" -> editor.putBoolean(key, entry.optBoolean("value"))
                "int" -> editor.putInt(key, entry.optInt("value"))
                "long" -> editor.putLong(key, entry.optLong("value"))
                "float" -> editor.putFloat(key, entry.optDouble("value").toFloat())
                "stringSet" -> {
                    val array = entry.optJSONArray("value") ?: continue
                    val set = mutableSetOf<String>()
                    for (i in 0 until array.length()) array.optString(i).takeIf { it.isNotBlank() }?.let(set::add)
                    editor.putStringSet(key, set)
                }
                else -> continue
            }
            restored++
        }
        require(restored > 0) { "В резервной копии не найдено поддерживаемых данных." }
        editor.apply()
        return restored
    }
}
