package org.ekusa.ekusapp.core.design

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/** EKUSA brand accents, used for gradients and expressive moments across the app. */
object EkusBrandColors {
    val Blue = Color(0xFF1A64E8)
    val Violet = Color(0xFF6B4CE0)
    val Coral = Color(0xFFE63E73)
    val Mint = Color(0xFF139A72)
    val Amber = Color(0xFFD97706)
    val loginGradient = listOf(Color(0xFF1452CC), Color(0xFF6344D4), Color(0xFFD93F78))
    val subtleGradient = listOf(Color(0xFF1A64E8), Color(0xFF5E47D1))
    val loginSurfaceGradient = listOf(Color(0xFFE8F1FF), Color(0xFFF0E9FF), Color(0xFFFFEBF2))
}

/** Shared hairline border & surface helpers for consistent A+ elevation and crispness. */
object EkusDesign {
    @Composable
    fun hairline(alpha: Float = 0.6f): BorderStroke =
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = alpha))

    @Composable
    fun accentHairline(color: Color = MaterialTheme.colorScheme.primary, alpha: Float = 0.22f): BorderStroke =
        BorderStroke(1.dp, color.copy(alpha = alpha))
}

val EkusShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val EkusTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.05.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.1.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.05.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.35.sp,
    ),
)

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
    val accents = mapOf(
        "Blue" to Color(0xFF165FD1),
        "Violet" to Color(0xFF6341C4),
        "Rose" to Color(0xFFC22D65),
        "Forest" to Color(0xFF147A58),
    )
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
    primaryContainer = Color(0xFFE5EEFF),
    onPrimaryContainer = Color(0xFF0B2960),
    secondary = Color(0xFF6341C4),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEE8FF),
    onSecondaryContainer = Color(0xFF2D1963),
    tertiary = Color(0xFFD6336C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE5EE),
    onTertiaryContainer = Color(0xFF6B1033),
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF12151E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF12151E),
    surfaceVariant = Color(0xFFEBEEF5),
    onSurfaceVariant = Color(0xFF525A6C),
    outline = Color(0xFFB4BCCB),
    outlineVariant = Color(0xFFDFE4EE),
    error = Color(0xFFC02626),
    onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8CB4FF),
    onPrimary = Color(0xFF06275F),
    primaryContainer = Color(0xFF163E82),
    onPrimaryContainer = Color(0xFFE2ECFF),
    secondary = Color(0xFFC2A8FF),
    onSecondary = Color(0xFF2E1A61),
    secondaryContainer = Color(0xFF422F7A),
    onSecondaryContainer = Color(0xFFECE4FF),
    tertiary = Color(0xFFFF96B6),
    onTertiary = Color(0xFF5A112E),
    tertiaryContainer = Color(0xFF762244),
    onTertiaryContainer = Color(0xFFFFE2EB),
    background = Color(0xFF0C0E14),
    onBackground = Color(0xFFF2F4F8),
    surface = Color(0xFF141720),
    onSurface = Color(0xFFF2F4F8),
    surfaceVariant = Color(0xFF222633),
    onSurfaceVariant = Color(0xFFAAB2C5),
    outline = Color(0xFF5E6578),
    outlineVariant = Color(0xFF262B38),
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
        "OLED" -> DarkColors.copy(
            background = Color.Black,
            surface = Color(0xFF08090C),
            surfaceVariant = Color(0xFF15171D),
            outlineVariant = Color(0xFF20232B),
        )
        "Pearl" -> LightColors.copy(
            background = Color(0xFFF5F1EB),
            surface = Color(0xFFFFFCF8),
            surfaceVariant = Color(0xFFECE5DC),
            outlineVariant = Color(0xFFE0D7CB),
        )
        else -> if (darkTheme) DarkColors else LightColors
    }
    val accent = ThemePreference.accents[ThemePreference.accent]
    val colors = if (accent == null || ThemePreference.accent == "Blue") base else base.copy(
        primary = if (darkTheme) androidx.compose.ui.graphics.lerp(accent, Color.White, .48f) else accent,
        onPrimary = if (darkTheme) Color(0xFF12151E) else Color.White,
        primaryContainer = if (darkTheme) androidx.compose.ui.graphics.lerp(accent, Color.Black, .45f)
        else androidx.compose.ui.graphics.lerp(accent, Color.White, .88f),
        onPrimaryContainer = if (darkTheme) Color.White else androidx.compose.ui.graphics.lerp(accent, Color.Black, .65f),
    )
    val layeredColors = colors.copy(
        surfaceContainerLowest = if (darkTheme) Color(0xFF0A0C10) else Color.White,
        surfaceContainerLow = if (darkTheme) Color(0xFF13161E) else Color(0xFFF9FAFD),
        surfaceContainer = if (darkTheme) Color(0xFF1A1E29) else Color(0xFFF0F3FA),
        surfaceContainerHigh = if (darkTheme) Color(0xFF222735) else Color(0xFFE7ECF6),
        surfaceContainerHighest = if (darkTheme) Color(0xFF2B3142) else Color(0xFFDFE5F1),
    )
    val accessibleColors = if (ThemePreference.highContrast) layeredColors.copy(
        background = if (darkTheme) Color.Black else Color.White,
        surface = if (darkTheme) Color.Black else Color.White,
        onBackground = if (darkTheme) Color.White else Color.Black,
        onSurface = if (darkTheme) Color.White else Color.Black,
        onSurfaceVariant = if (darkTheme) Color.White else Color.Black,
        outline = if (darkTheme) Color.White else Color.Black,
        outlineVariant = if (darkTheme) Color.White else Color.Black,
    ) else layeredColors
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
            density.density,
            density.fontScale * ThemePreference.textScale,
        )
    ) {
        MaterialTheme(
            colorScheme = accessibleColors,
            typography = EkusTypography,
            shapes = EkusShapes,
            content = content,
        )
    }
}
