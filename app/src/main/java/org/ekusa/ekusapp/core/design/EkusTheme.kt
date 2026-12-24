package org.ekusa.ekusapp.core.design

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import android.content.Context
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

object ThemePreference {
    var mode by mutableStateOf("System")
        private set
    var accent by mutableStateOf("Blue")
        private set
    var wallpaper by mutableStateOf("Plain")
        private set
    var compactFeed by mutableStateOf(false)
        private set
    fun feedLayout(context: Context, compact: Boolean) {
        compactFeed = compact
        context.getSharedPreferences("appearance", 0).edit().putBoolean("compact_feed", compact).apply()
    }
    var reducedMotion by mutableStateOf(false)
        private set
    var highContrast by mutableStateOf(false)
        private set
    var textScale by mutableStateOf(1f)
        private set
    val accents = mapOf("Blue" to Color(0xFF165FD1), "Violet" to Color(0xFF6744B8),
        "Rose" to Color(0xFFB52F62), "Forest" to Color(0xFF197456))
    fun load(context: Context) {
        val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
        mode = prefs.getString("mode", "System") ?: "System"
        accent = prefs.getString("accent", "Blue") ?: "Blue"
        wallpaper = prefs.getString("wallpaper", "Plain") ?: "Plain"
        compactFeed = prefs.getBoolean("compact_feed", false)
        reducedMotion = prefs.getBoolean("reduced_motion", false)
        highContrast = prefs.getBoolean("high_contrast", false)
        textScale = prefs.getFloat("text_scale", 1f).coerceIn(1f, 1.5f)
    }
    fun appearance(context: Context, newAccent: String = accent, newWallpaper: String = wallpaper) {
        accent = newAccent
        wallpaper = newWallpaper
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit()
            .putString("accent", accent).putString("wallpaper", wallpaper).apply()
    }
    fun accessibility(context: Context, motion: Boolean = reducedMotion, contrast: Boolean = highContrast, scale: Float = textScale) {
        reducedMotion = motion
        highContrast = contrast
        textScale = scale.coerceIn(1f, 1.5f)
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putBoolean("reduced_motion", motion)
            .putBoolean("high_contrast", contrast).putFloat("text_scale", textScale).apply()
    }
    fun save(context: Context, value: String) {
        mode = value
        context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString("mode", value).apply()
    }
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
    val context = LocalContext.current
    remember(context) { ThemePreference.load(context); true }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (ThemePreference.mode) { "Dark", "OLED" -> true; "Light", "Pearl" -> false; else -> systemDark }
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
    val base = when (ThemePreference.mode) {
        "OLED" -> DarkColors.copy(background = Color.Black, surface = Color.Black,
            surfaceVariant = Color(0xFF171717))
        "Pearl" -> LightColors.copy(background = Color(0xFFF4F0EB), surface = Color(0xFFFFFBF6),
            surfaceVariant = Color(0xFFEAE4DE))
        else -> if (darkTheme) DarkColors else LightColors
    }
    val accent = ThemePreference.accents[ThemePreference.accent]
    val colors = if (accent == null || ThemePreference.accent == "Blue") base else base.copy(
            primary = if (darkTheme) androidx.compose.ui.graphics.lerp(accent, Color.White, .48f) else accent,
            onPrimary = if (darkTheme) Color(0xFF171923) else Color.White,
            primaryContainer = if (darkTheme) androidx.compose.ui.graphics.lerp(accent, Color.Black, .45f)
                else androidx.compose.ui.graphics.lerp(accent, Color.White, .88f),
            onPrimaryContainer = if (darkTheme) Color.White else androidx.compose.ui.graphics.lerp(accent, Color.Black, .65f),
        )
    val layeredColors = colors.copy(
        surfaceContainer = if (darkTheme) Color(0xFF24252E) else Color(0xFFF0F2FA),
        surfaceContainerHigh = if (darkTheme) Color(0xFF30313B) else Color(0xFFE9ECF5),
        surfaceContainerLow = if (darkTheme) Color(0xFF191A21) else Color(0xFFF8F9FF),
    )
    val accessibleColors = if (ThemePreference.highContrast) layeredColors.copy(
        background = if (darkTheme) Color.Black else Color.White,
        surface = if (darkTheme) Color.Black else Color.White,
        onBackground = if (darkTheme) Color.White else Color.Black,
        onSurface = if (darkTheme) Color.White else Color.Black,
        onSurfaceVariant = if (darkTheme) Color.White else Color.Black,
        outline = if (darkTheme) Color.White else Color.Black,
    ) else layeredColors
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale * ThemePreference.textScale)
    ) {
        MaterialTheme(colorScheme = accessibleColors, content = content)
    }
}
