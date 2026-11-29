package com.versionhunterx.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Ключи API хранятся зашифрованно на устройстве. В код и в Git их не класть. */
class SecureSettings(ctx: Context) {
    private val prefs = EncryptedSharedPreferences.create(
        ctx, "vhx_secure",
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    var virusTotalKey: String
        get() = prefs.getString("vt", "") ?: ""
        set(v) = prefs.edit().putString("vt", v.trim()).apply()

    var aiKey: String
        get() = prefs.getString("ai", "") ?: ""
        set(v) = prefs.edit().putString("ai", v.trim()).apply()

    var githubToken: String
        get() = prefs.getString("gh", "") ?: ""
        set(v) = prefs.edit().putString("gh", v.trim()).apply()

    var targetLang: String
        get() = prefs.getString("lang", "русский") ?: "русский"
        set(v) = prefs.edit().putString("lang", v).apply()
}
