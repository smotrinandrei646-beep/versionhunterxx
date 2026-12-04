package com.versionhunterx.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("versionhunterx_settings", MODE_PRIVATE)
        setContent {
            var revision by remember { mutableIntStateOf(0) }
            DisposableEffect(preferences) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key?.startsWith("appearance_") == true) revision++
                }
                preferences.registerOnSharedPreferenceChangeListener(listener)
                onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            val theme = remember(revision) { preferences.getString("appearance_theme", "dark") ?: "dark" }
            val accentName = remember(revision) { preferences.getString("appearance_accent", "purple") ?: "purple" }
            val accent = when (accentName) {
                "lavender" -> Color(0xFFB69CFF)
                "blue" -> Color(0xFF79A9FF)
                "teal" -> Color(0xFF62D6C8)
                "pink" -> Color(0xFFFF8FC7)
                "orange" -> Color(0xFFFFB36B)
                else -> Color(0xFF9B72FF)
            }
            val dark = when (theme) {
                "light" -> false
                "system" -> androidx.compose.foundation.isSystemInDarkTheme()
                else -> true
            }
            val scheme = if (dark) {
                darkColorScheme(
                    primary = accent,
                    secondary = accent.copy(alpha = 0.78f),
                    tertiary = Color(0xFFE0C8FF),
                    background = if (theme == "amoled") Color.Black else Color(0xFF090811),
                    surface = if (theme == "amoled") Color(0xFF080808) else Color(0xFF151321),
                    surfaceVariant = if (theme == "amoled") Color(0xFF171717) else Color(0xFF252236)
                )
            } else {
                lightColorScheme(
                    primary = accent,
                    secondary = accent.copy(alpha = 0.82f),
                    background = Color(0xFFF7F4FC),
                    surface = Color.White,
                    surfaceVariant = Color(0xFFECE7F5)
                )
            }
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            val scale = remember(revision) { (preferences.getInt("appearance_font_scale", 100) / 100f).coerceIn(0.85f, 1.25f) }
            CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(baseDensity.density, baseDensity.fontScale * scale)) {
                MaterialTheme(colorScheme = scheme) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        VersionHunterApp(preferences)
                    }
                }
            }
        }
    }
}
