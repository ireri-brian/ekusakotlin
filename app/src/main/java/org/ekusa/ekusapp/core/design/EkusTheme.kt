package org.ekusa.ekusapp.core.design

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/** EKUSA brand accents, used for small gradients and expressive moments across the app. */
object EkusBrandColors {
    val Blue = Color(0xFF1769E0)
    val Violet = Color(0xFF7555D9)
    val Coral = Color(0xFFE84A79)
    val loginGradient = listOf(Color(0xFF1458CF), Color(0xFF6850D5), Color(0xFFD94D83))
    val loginSurfaceGradient = listOf(Color(0xFFE1EEFF), Color(0xFFEDE6FF), Color(0xFFFFE5EF))
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF165FD1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7EFFF),
    onPrimaryContainer = Color(0xFF102F68),
    secondary = Color(0xFF6C4BC4),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0EAFE),
    onSecondaryContainer = Color(0xFF352166),
    tertiary = Color(0xFFD93D70),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE8EF),
    onTertiaryContainer = Color(0xFF6F1938),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF171923),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171923),
    surfaceVariant = Color(0xFFECEEF4),
    onSurfaceVariant = Color(0xFF555B6A),
    outline = Color(0xFFB8BECC),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF91B8FF),
    onPrimary = Color(0xFF062C68),
    primaryContainer = Color(0xFF17458E),
    onPrimaryContainer = Color(0xFFE5EDFF),
    secondary = Color(0xFFC3A9FF),
    onSecondary = Color(0xFF321E64),
    secondaryContainer = Color(0xFF493583),
    onSecondaryContainer = Color(0xFFECE4FF),
    tertiary = Color(0xFFFF9AB7),
    onTertiary = Color(0xFF5D1531),
    tertiaryContainer = Color(0xFF7B2948),
    onTertiaryContainer = Color(0xFFFFE2EB),
    background = Color(0xFF101116),
    onBackground = Color(0xFFF4F4F8),
    surface = Color(0xFF191A21),
    onSurface = Color(0xFFF4F4F8),
    surfaceVariant = Color(0xFF292A33),
    onSurfaceVariant = Color(0xFFCACBD5),
    outline = Color(0xFF777986),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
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
