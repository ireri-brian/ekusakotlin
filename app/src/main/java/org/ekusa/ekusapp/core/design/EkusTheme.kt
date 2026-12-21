package org.ekusa.ekusapp.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CoastalBlue = Color(0xFF176B87)
private val DeepBlue = Color(0xFF124B62)
private val Mist = Color(0xFFF5F8FA)
private val Ink = Color(0xFF17252D)

private val LightColors = lightColorScheme(
    primary = CoastalBlue,
    onPrimary = Color.White,
    secondary = DeepBlue,
    background = Mist,
    surface = Color.White,
    onSurface = Ink,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF72C7E2),
    secondary = Color(0xFFA2D7E8),
    background = Color(0xFF10191E),
    surface = Color(0xFF18252C),
    onSurface = Color(0xFFE5EEF2),
)

@Composable
fun EkusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
