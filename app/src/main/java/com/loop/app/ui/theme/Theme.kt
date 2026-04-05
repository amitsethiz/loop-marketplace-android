package com.loop.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColors = lightColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFF4F46E5),
    secondary = androidx.compose.ui.graphics.Color(0xFF0EA5E9),
    tertiary = androidx.compose.ui.graphics.Color(0xFF14B8A6),
    background = androidx.compose.ui.graphics.Color(0xFFF8FAFC),
    surface = androidx.compose.ui.graphics.Color(0xFFFFFFFF)
)

private val DarkColors = darkColorScheme(
    primary = androidx.compose.ui.graphics.Color(0xFFA5B4FC),
    secondary = androidx.compose.ui.graphics.Color(0xFF7DD3FC),
    tertiary = androidx.compose.ui.graphics.Color(0xFF5EEAD4)
)

@Composable
fun LoopTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}