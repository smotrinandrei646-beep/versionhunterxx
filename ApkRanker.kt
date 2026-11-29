package com.versionhunterx.core

import android.os.Build

/** Выбирает из списка APK тот, что лучше подходит под архитектуру телефона. */
object ApkRanker {
    private val abiTokens = mapOf(
        "arm64-v8a" to listOf("arm64-v8a", "arm64", "aarch64"),
        "armeabi-v7a" to listOf("armeabi-v7a", "armv7", "armeabi", "arm32"),
        "x86_64" to listOf("x86_64", "x64"),
        "x86" to listOf("x86", "i386")
    )

    fun score(name: String, abis: List<String> = Build.SUPPORTED_ABIS.toList()): Int {
        val n = name.lowercase()
        var s = 0
        if ("universal" in n || "all" in n) s += 50
        abis.forEachIndexed { i, abi ->
            if (abiTokens[abi].orEmpty().any { it in n }) s += 100 - i * 10
        }
        // чужая архитектура — сильный минус
        val foreign = abiTokens.filterKeys { it !in abis }.values.flatten()
        if (foreign.any { it in n } && abis.none { a -> abiTokens[a].orEmpty().any { it in n } }) s -= 200
        if ("debug" in n) s -= 80
        if ("unsigned" in n) s -= 150
        if ("release" in n) s += 10
        return s
    }

    fun best(apks: List<ApkAsset>): ApkAsset? = apks.maxByOrNull { score(it.name) }
    fun sorted(apks: List<ApkAsset>): List<ApkAsset> = apks.sortedByDescending { score(it.name) }
}
