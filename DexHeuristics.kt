package com.versionhunterx.core

/**
 * Лёгкий статический анализ: признаки, которые стоит проверить глазами.
 * Это подсказки, а не приговор — легальные приложения тоже могут использовать эти API.
 */
object DexHeuristics {
    data class Hint(val needle: String, val text: String, val weight: Int)

    private val hints = listOf(
        Hint("dalvik/system/DexClassLoader", "Подгружает код динамически (DexClassLoader)", 2),
        Hint("dalvik/system/InMemoryDexClassLoader", "Загружает код из памяти (InMemoryDexClassLoader)", 2),
        Hint("android/telephony/SmsManager", "Умеет отправлять SMS", 1),
        Hint("android/accessibilityservice/AccessibilityService", "Использует службу спецвозможностей", 2),
        Hint("android/app/admin/DevicePolicyManager", "Работает с правами администратора устройства", 2),
        Hint("android/content/pm/PackageInstaller", "Может устанавливать пакеты", 1)
    )

    fun scan(dexAsLatin1: String): List<Hint> = hints.filter { dexAsLatin1.contains(it.needle) }
}
