package com.versionhunterx.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val Purple = Color(0xFFA855F7)
val Pink = Color(0xFFEC4899)
val Cyan = Color(0xFF22D3EE)
val Bg = Color(0xFF0C0818)
val Card1 = Color(0xFF1A1230)
val Card2 = Color(0xFF241A42)
val Good = Color(0xFF34D399)
val Warn = Color(0xFFFBBF24)
val Bad = Color(0xFFF87171)
val TextMain = Color(0xFFF1ECFF)
val TextDim = Color(0xFFB7A9D9)

val BrandBrush = Brush.linearGradient(listOf(Purple, Pink))
val HeaderBrush = Brush.verticalGradient(listOf(Purple.copy(alpha = 0.45f), Pink.copy(alpha = 0.15f), Bg))

@Composable
fun VhxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Purple, secondary = Pink, tertiary = Cyan,
            background = Bg, surface = Card1, surfaceVariant = Card2,
            onBackground = TextMain, onSurface = TextMain, onSurfaceVariant = TextDim,
            onPrimary = Color.White, outline = Color(0xFF3A2D63)
        ),
        content = content
    )
}
