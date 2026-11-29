package com.versionhunterx.core

/** Простой LRU-кэш с временем жизни. Нужен, чтобы не упираться в лимиты API. */
object TtlCache {
    private class Entry(val value: Any, val expires: Long)
    private val map = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > 300
    }

    @Synchronized @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(key: String): T? {
        val e = map[key] ?: return null
        if (e.expires < System.currentTimeMillis()) { map.remove(key); return null }
        return e.value as? T
    }

    @Synchronized fun put(key: String, value: Any, ttlMs: Long) { map[key] = Entry(value, System.currentTimeMillis() + ttlMs) }
    @Synchronized fun clear() = map.clear()
}
