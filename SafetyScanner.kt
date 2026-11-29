package com.versionhunterx.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.zip.ZipFile

/**
 * Проверка скачанного APK: SHA-256, VirusTotal по хэшу (файл не загружается), сверка с хэшем автора,
 * подпись и сравнение с установленной версией, разрешения, трекеры, подозрительные API.
 * Это помощник, а не гарантия: «нет детектов» не значит «на 100% безопасно».
 */
object SafetyScanner {
    private const val MAX_DEX_BYTES = 60L * 1024 * 1024

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    suspend fun virusTotal(sha256: String, apiKey: String): VtVerdict? {
        if (apiKey.isBlank()) return null
        val body = Http.get("https://www.virustotal.com/api/v3/files/$sha256", mapOf("x-apikey" to apiKey), 60 * 60 * 1000L)
            ?: return VtVerdict(0, 0, 0, 0, known = false)
        val st = JSONObject(body).getJSONObject("data").getJSONObject("attributes").getJSONObject("last_analysis_stats")
        return VtVerdict(st.optInt("malicious"), st.optInt("suspicious"), st.optInt("harmless"), st.optInt("undetected"), true)
    }

    /** Сверяет файл с опубликованным автором хэшем. null — хэша нет. */
    suspend fun verifyPublished(hash: String, checksumUrl: String?): Boolean? {
        if (checksumUrl == null) return null
        val txt = runCatching { Http.get(checksumUrl) }.getOrNull() ?: return null
        val published = Regex("[a-fA-F0-9]{64}").find(txt)?.value?.lowercase() ?: return null
        return published == hash.lowercase()
    }

    @Suppress("DEPRECATION")
    suspend fun analyze(ctx: Context, apk: File, vtApiKey: String, checksumUrl: String? = null): ApkReport {
        val hash = sha256(apk)
        val vt = runCatching { virusTotal(hash, vtApiKey) }.getOrNull()
        val published = verifyPublished(hash, checksumUrl)

        val pm = ctx.packageManager
        val flags = PackageManager.GET_PERMISSIONS or
            (if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        val info = pm.getPackageArchiveInfo(apk.absolutePath, flags)
        info?.applicationInfo?.let { it.sourceDir = apk.absolutePath; it.publicSourceDir = apk.absolutePath }

        val perms = info?.requestedPermissions?.toList().orEmpty()
        val danger = perms.mapNotNull { PermissionExplainer.explain(it) }.sortedByDescending { it.level }

        // подпись
        fun signerBytes(pi: android.content.pm.PackageInfo?): ByteArray? = pi?.let {
            if (Build.VERSION.SDK_INT >= 28) it.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            else it.signatures?.firstOrNull()?.toByteArray()
        }
        val sigBytes = signerBytes(info)
        val signerHash = sigBytes?.let { hex(MessageDigest.getInstance("SHA-256").digest(it)) }
        val cert = sigBytes?.let { runCatching { CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(it)) as X509Certificate }.getOrNull() }
        val subject = cert?.subjectX500Principal?.name
        val debugCert = subject?.contains("Android Debug", true) == true

        // сравнение с установленной версией того же пакета
        val matches: Boolean? = info?.packageName?.let { pkg ->
            runCatching {
                val installed = pm.getPackageInfo(pkg, if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
                val ib = signerBytes(installed)
                if (ib != null && sigBytes != null) hex(MessageDigest.getInstance("SHA-256").digest(ib)) == signerHash else null
            }.getOrNull()
        }

        // содержимое zip: dex, нативные библиотеки
        val abis = mutableSetOf<String>()
        val trackers = mutableSetOf<String>()
        val hints = mutableListOf<DexHeuristics.Hint>()
        runCatching {
            ZipFile(apk).use { zip ->
                var dexRead = 0L
                for (e in zip.entries()) {
                    if (e.name.startsWith("lib/")) e.name.split('/').getOrNull(1)?.let { abis += it }
                    if (e.name.matches(Regex("classes\\d*\\.dex")) && dexRead + e.size <= MAX_DEX_BYTES) {
                        dexRead += e.size
                        val text = String(zip.getInputStream(e).readBytes(), Charsets.ISO_8859_1)
                        trackers += TrackerDetector.find(text)
                        hints += DexHeuristics.scan(text)
                    }
                }
            }
        }
        val uniqueHints = hints.distinctBy { it.needle }

        // оценка
        val reasons = mutableListOf<String>()
        var score = 0
        when {
            vt == null -> reasons += "VirusTotal не проверялся (нет ключа или сети)"
            !vt.known -> { score += 1; reasons += "VirusTotal не знает этот файл — это не значит, что он опасен" }
            vt.malicious > 0 -> { score += if (vt.malicious >= 3) 10 else 4; reasons += "VirusTotal: ${vt.malicious} антивирус(а) считают файл вредоносным" }
            vt.suspicious > 0 -> { score += 2; reasons += "VirusTotal: ${vt.suspicious} подозрительных срабатываний" }
            else -> reasons += "VirusTotal: детектов нет (${vt.harmless + vt.undetected} проверок)"
        }
        when (published) {
            true -> reasons += "Хэш совпадает с опубликованным автором — файл не подменён"
            false -> { score += 10; reasons += "Хэш НЕ совпадает с опубликованным автором — файл могли подменить" }
            null -> {}
        }
        if (info == null) { score += 3; reasons += "Не удалось прочитать APK — файл повреждён или это не APK" }
        if (info != null && sigBytes == null) { score += 3; reasons += "APK без подписи" }
        if (debugCert) { score += 2; reasons += "Подписан отладочным сертификатом (debug)" }
        if (matches == false) { score += 8; reasons += "Подпись отличается от установленной версии — возможна подделка, обновление не встанет" }
        if (matches == true) reasons += "Подпись совпадает с установленной версией"
        if (danger.isNotEmpty()) {
            score += minOf(danger.sumOf { it.level }, 5)
            reasons += "Чувствительные разрешения: ${danger.size} (например: ${danger.first().title.lowercase()})"
        }
        if (uniqueHints.isNotEmpty()) { score += minOf(uniqueHints.sumOf { it.weight }, 3); uniqueHints.forEach { reasons += it.text } }
        if (trackers.isNotEmpty()) reasons += "Трекеры/реклама: ${trackers.joinToString()}"
        if (info != null && info.applicationInfo != null && info.applicationInfo!!.targetSdkVersion < 26) {
            score += 1; reasons += "Старый targetSdk (${info.applicationInfo!!.targetSdkVersion}) — приложение давно не обновлялось"
        }

        val risk = when {
            info == null && vt == null -> RiskLevel.UNKNOWN
            score >= 8 -> RiskLevel.HIGH
            score >= 4 -> RiskLevel.MEDIUM
            score >= 1 -> RiskLevel.LOW
            else -> RiskLevel.SAFE
        }
        val vc = info?.let { if (Build.VERSION.SDK_INT >= 28) it.longVersionCode else it.versionCode.toLong() } ?: 0L
        return ApkReport(
            hash, apk.length(), info?.packageName, info?.versionName, vc,
            if (Build.VERSION.SDK_INT >= 24) info?.applicationInfo?.minSdkVersion ?: 0 else 0,
            info?.applicationInfo?.targetSdkVersion ?: 0,
            perms, danger, signerHash, subject, debugCert, matches, published,
            trackers.toList(), uniqueHints.map { it.text }, abis.toList(), vt, risk, score, reasons
        )
    }
}
