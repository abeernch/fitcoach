package com.abeernch.fitcoach.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Fixed colours for each kind of number, the same in every screen and chart. */
object Palette {
    val Accent = Color(0xFF10B981)
    val AccentDeep = Color(0xFF047857)
    val Calories = Color(0xFFF97316)
    val Protein = Color(0xFF3B82F6)
    val Carbs = Color(0xFFF59E0B)
    val Fat = Color(0xFFEC4899)
    val Fibre = Color(0xFF8B5CF6)
    val Water = Color(0xFF06B6D4)
    val Trend = Color(0xFF10B981)
    val Warning = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
}

/** Colours that change between light and dark that Material does not name. */
data class Extra(val card: Color, val subtle: Color, val track: Color, val faint: Color)

val LocalExtra = staticCompositionLocalOf { Extra(Color.White, Color.Gray, Color.LightGray, Color.LightGray) }

private val Light = lightColorScheme(
    primary = Palette.AccentDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1FAE5),
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF334155),
    background = Color(0xFFF5F6F8),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF5F6F8),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE9ECF1),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD5E1),
    error = Palette.Danger,
)

private val Dark = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Color(0xFF022C22),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFFCBD5E1),
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFE5E7EB),
    surface = Color(0xFF0B0F14),
    onSurface = Color(0xFFE5E7EB),
    surfaceVariant = Color(0xFF1A2029),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF334155),
    error = Palette.Danger,
)

private val Type = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

@Composable
fun FitTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val extra = if (dark) Extra(Color(0xFF141A22), Color(0xFF94A3B8), Color(0xFF263040), Color(0xFF1E2631))
    else Extra(Color.White, Color(0xFF64748B), Color(0xFFE2E8F0), Color(0xFFF1F5F9))
    androidx.compose.runtime.CompositionLocalProvider(LocalExtra provides extra) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = Type, content = content)
    }
}
