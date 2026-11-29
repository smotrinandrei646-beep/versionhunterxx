package com.versionhunterx.core

object VersionCompare {
    private fun parts(v: String): List<Long> =
        Regex("\\d+").findAll(v.trim().removePrefix("v").removePrefix("V")).map { it.value.toLongOrNull() ?: 0L }.toList()

    fun compare(a: String, b: String): Int {
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0L }.compareTo(y.getOrElse(i) { 0L })
            if (c != 0) return c
        }
        return 0
    }

    fun isNewer(remote: String, local: String) = compare(remote, local) > 0
}
