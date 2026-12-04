package com.versionhunterx.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("versionhunterx_settings", MODE_PRIVATE)
        setContent {
            val scheme = darkColorScheme(
                primary = Color(0xFFB69CFF),
                secondary = Color(0xFFCEBDFF),
                background = Color(0xFF090811),
                surface = Color(0xFF151321),
                surfaceVariant = Color(0xFF252236)
            )
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    SettingsScreen(preferences)
                }
            }
        }
    }
}
