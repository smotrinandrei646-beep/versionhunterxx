package com.versionhunterx.core

import android.content.Context

object UpdateChecker {
    suspend fun check(ctx: Context, t: Tracked, token: String? = null): UpdateStatus {
        val latest = SourceSearch.releases(t.source, t.fullName, token, 10).firstOrNull { !it.prerelease }
        val installed = t.packageName?.let {
            runCatching { ctx.packageManager.getPackageInfo(it, 0).versionName }.getOrNull()
        } ?: t.installedVersion
        val has = latest != null && installed != null && VersionCompare.isNewer(latest.tag, installed)
        return UpdateStatus(t, installed, latest?.tag, has, latest)
    }

    suspend fun checkAll(ctx: Context, list: List<Tracked>, token: String? = null): List<UpdateStatus> =
        list.mapNotNull { runCatching { check(ctx, it, token) }.getOrNull() }
}
