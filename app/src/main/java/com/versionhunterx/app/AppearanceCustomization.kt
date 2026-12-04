package com.versionhunterx.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private data class AccentPreset(val title: String, val value: String)

private val accentPresets = listOf(
    AccentPreset("Фиолетовый", "purple"),
    AccentPreset("Лавандовый", "lavender"),
    AccentPreset("Синий", "blue"),
    AccentPreset("Бирюзовый", "teal"),
    AccentPreset("Розовый", "pink"),
    AccentPreset("Оранжевый", "orange")
)

@Composable
fun AppearanceCustomizationPanel(preferences: android.content.SharedPreferences) {
    var revision by remember { mutableIntStateOf(0) }
    val theme = preferences.getString("appearance_theme", "dark") ?: "dark"
    val accent = preferences.getString("appearance_accent", "purple") ?: "purple"
    val cardStyle = preferences.getString("appearance_cards", "rounded") ?: "rounded"
    val density = preferences.getString("appearance_density", "comfortable") ?: "comfortable"
    val navigation = preferences.getString("appearance_navigation", "labels") ?: "labels"
    val fontScale = preferences.getInt("appearance_font_scale", 100)
    val animations = preferences.getBoolean("appearance_animations", true)
    val logo = preferences.getBoolean("appearance_logo", true)
    val gradient = preferences.getBoolean("appearance_gradient", true)
    val dividers = preferences.getBoolean("appearance_dividers", false)
    val resultBadges = preferences.getBoolean("appearance_badges", true)

    fun save(key: String, value: Any) {
        val editor = preferences.edit()
        when (value) {
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
        }
        editor.apply()
        revision++
    }

    key(revision) {
        Column(Modifier.fillMaxWidth()) {
            Text("Кастомизация интерфейса", style = MaterialTheme.typography.headlineSmall)
            Text("Изменения применяются сразу и сохраняются на устройстве.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))

            Text("Тема приложения", style = MaterialTheme.typography.titleMedium)
            Column {
                listOf("dark" to "Тёмная", "amoled" to "AMOLED чёрная", "light" to "Светлая", "system" to "Как в Android").forEach { (value, label) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f))
                        RadioButton(theme == value, onClick = { save("appearance_theme", value) })
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text("Акцентный цвет", style = MaterialTheme.typography.titleMedium)
            Column {
                accentPresets.forEach { preset ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(preset.title, Modifier.weight(1f))
                        RadioButton(accent == preset.value, onClick = { save("appearance_accent", preset.value) })
                    }
                }
            }
            SwitchRow("Градиентные акценты", gradient) { save("appearance_gradient", it) }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text("Карточки APK", style = MaterialTheme.typography.titleMedium)
            listOf("rounded" to "Скруглённые", "square" to "Угловатые", "flat" to "Плоские").forEach { (value, label) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    RadioButton(cardStyle == value, onClick = { save("appearance_cards", value) })
                }
            }
            Text("Плотность интерфейса", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            listOf("comfortable" to "Обычная", "compact" to "Компактная", "spacious" to "Свободная").forEach { (value, label) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    RadioButton(density == value, onClick = { save("appearance_density", value) })
                }
            }
            SwitchRow("Показывать разделители", dividers) { save("appearance_dividers", it) }
            SwitchRow("Показывать бейджи источников", resultBadges) { save("appearance_badges", it) }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))

            Text("Навигация", style = MaterialTheme.typography.titleMedium)
            listOf("labels" to "Значки и подписи", "icons" to "Только значки", "compact" to "Компактная").forEach { (value, label) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    RadioButton(navigation == value, onClick = { save("appearance_navigation", value) })
                }
            }
            SwitchRow("Показывать логотип в заголовке", logo) { save("appearance_logo", it) }
            SwitchRow("Анимации интерфейса", animations) { save("appearance_animations", it) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Размер текста: $fontScale%", style = MaterialTheme.typography.titleMedium)
            Slider(value = fontScale.toFloat(), onValueChange = { save("appearance_font_scale", it.toInt()) }, valueRange = 85f..125f, steps = 7)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Меньше", style = MaterialTheme.typography.labelSmall)
                Text("Больше", style = MaterialTheme.typography.labelSmall)
            }
            OutlinedButton(onClick = {
                preferences.edit()
                    .putString("appearance_theme", "dark")
                    .putString("appearance_accent", "purple")
                    .putString("appearance_cards", "rounded")
                    .putString("appearance_density", "comfortable")
                    .putString("appearance_navigation", "labels")
                    .putInt("appearance_font_scale", 100)
                    .putBoolean("appearance_animations", true)
                    .putBoolean("appearance_logo", true)
                    .putBoolean("appearance_gradient", true)
                    .putBoolean("appearance_dividers", false)
                    .putBoolean("appearance_badges", true)
                    .apply()
                revision++
            }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text("Сбросить оформление") }
        }
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

fun appearanceCardRadius(preferences: android.content.SharedPreferences): androidx.compose.ui.unit.Dp =
    when (preferences.getString("appearance_cards", "rounded")) {
        "square" -> 8.dp
        "flat" -> 4.dp
        else -> 18.dp
    }

fun appearanceCardPadding(preferences: android.content.SharedPreferences): androidx.compose.ui.unit.Dp =
    when (preferences.getString("appearance_density", "comfortable")) {
        "compact" -> 10.dp
        "spacious" -> 20.dp
        else -> 15.dp
    }
