package org.ekusa.ekusapp.core.design

import android.app.Activity
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat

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
    onPrimary = Color(0xFF003544),
    secondary = Color(0xFFA2D7E8),
    onSecondary = Color(0xFF16333D),
    background = Color(0xFF10191E),
    surface = Color(0xFF18252C),
    onSurface = Color(0xFFE5EEF2),
)

@Composable
fun EkusTheme(content: @Composable () -> Unit) {
    val darkTheme = isSystemInDarkTheme()
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            (view.context as? Activity)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
