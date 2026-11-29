package com.versionhunterx.core

enum class Source(val title: String) {
    GITHUB("GitHub"), CODEBERG("Codeberg"), GITLAB("GitLab"), FDROID("F-Droid"), GOOGLE_PLAY("Google Play")
}

data class ApkAsset(
    val name: String,
    val url: String,
    val sizeBytes: Long = 0,
    val checksumUrl: String? = null      // опубликованный автором .sha256, если есть
)

data class ReleaseInfo(
    val tag: String,
    val title: String,
    val publishedAt: String?,
    val notes: String,
    val prerelease: Boolean,
    val apks: List<ApkAsset>
)

data class RepoResult(
    val source: Source,
    val fullName: String,
    val description: String,
    val stars: Int,
    val pageUrl: String,
    val latestVersion: String? = null,
    val apks: List<ApkAsset> = emptyList(),
    val language: String? = null,
    val updatedAt: String? = null
)

enum class RiskLevel(val label: String) {
    SAFE("Безопасно"), LOW("Низкий риск"), MEDIUM("Средний риск"), HIGH("Высокий риск"), UNKNOWN("Нет данных")
}

data class VtVerdict(val malicious: Int, val suspicious: Int, val harmless: Int, val undetected: Int, val known: Boolean)

data class PermInfo(val name: String, val title: String, val level: Int)   // level 1..3

data class ApkReport(
    val sha256: String,
    val sizeBytes: Long,
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val dangerous: List<PermInfo>,
    val signerSha256: String?,
    val certSubject: String?,
    val certDebug: Boolean,
    val signerMatchesInstalled: Boolean?,   // null = приложение не установлено
    val publishedChecksumOk: Boolean?,      // null = автор не публиковал хэш
    val trackers: List<String>,
    val hints: List<String>,
    val abis: List<String>,
    val virusTotal: VtVerdict?,
    val risk: RiskLevel,
    val score: Int,
    val reasons: List<String>
)

data class SearchOptions(
    val sources: Set<Source> = setOf(Source.GITHUB, Source.CODEBERG, Source.GITLAB, Source.FDROID),
    val onlyWithApk: Boolean = false,
    val minStars: Int = 0
)

data class Tracked(val source: Source, val fullName: String, val packageName: String?, val installedVersion: String?)
data class UpdateStatus(val tracked: Tracked, val installed: String?, val latest: String?, val hasUpdate: Boolean, val release: ReleaseInfo?)
