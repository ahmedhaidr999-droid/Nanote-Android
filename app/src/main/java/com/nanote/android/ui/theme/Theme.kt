package com.nanote.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Nanote design system — exact port of the web app's ink-on-paper palette
 * (globals.css :root / .dark variables).
 */
data class NanoteExtra(
    val success: Color,
    val warning: Color,
    val surfaceVariant: Color,
    val secondaryFg: Color,
    val accentFg: Color,
    val ink: Color,          // ink dark for light paper, light for dark paper
    val paper: Color,        // editor page default in current theme
)

val LocalNanoteExtra = staticCompositionLocalOf {
    NanoteExtra(
        success = Color(0xFF22A06B), warning = Color(0xFFFF9F1C),
        surfaceVariant = Color(0xFFEEF2F8), secondaryFg = Color(0xFF0A3A8F),
        accentFg = Color(0xFF0A3A8F), ink = Color(0xFF16233A), paper = Color(0xFFFFFFFF),
    )
}

private val LightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF1E6FF2),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8F0FE),
    onPrimaryContainer = Color(0xFF0A3A8F),
    secondary = Color(0xFFEEF2F8),
    onSecondary = Color(0xFF0A3A8F),
    secondaryContainer = Color(0xFFEEF2F8),
    onSecondaryContainer = Color(0xFF0A3A8F),
    tertiary = Color(0xFF22A06B),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF16233A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16233A),
    surfaceVariant = Color(0xFFEEF2F8),
    onSurfaceVariant = Color(0xFF5A6B85),
    outline = Color(0xFFE2E8F1),
    outlineVariant = Color(0xFFE2E8F1),
    error = Color(0xFFE5484D),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE8E8),
    onErrorContainer = Color(0xFF7A2426),
    inverseSurface = Color(0xFF16233A),
    inverseOnSurface = Color(0xFFF7F9FC),
    scrim = Color(0xFF000000),
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF6BA6FF),
    onPrimary = Color(0xFF0A2050),
    primaryContainer = Color(0xFF1B2A44),
    onPrimaryContainer = Color(0xFFBAD4FF),
    secondary = Color(0xFF1C2838),
    onSecondary = Color(0xFFBAD4FF),
    secondaryContainer = Color(0xFF1C2838),
    onSecondaryContainer = Color(0xFFBAD4FF),
    tertiary = Color(0xFF3ECF8E),
    onTertiary = Color(0xFF0A3A2E),
    background = Color(0xFF0E1622),
    onBackground = Color(0xFFE8EEF7),
    surface = Color(0xFF16202E),
    onSurface = Color(0xFFE8EEF7),
    surfaceVariant = Color(0xFF1C2838),
    onSurfaceVariant = Color(0xFF94A6C0),
    outline = Color(0xFF24324A),
    outlineVariant = Color(0xFF24324A),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0808),
    errorContainer = Color(0xFF3A1212),
    onErrorContainer = Color(0xFFFFC9C9),
    inverseSurface = Color(0xFFE8EEF7),
    inverseOnSurface = Color(0xFF16233A),
    scrim = Color(0xFF000000),
)

@Composable
fun NanoteTheme(
    themeMode: com.nanote.core.model.ThemeMode,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        com.nanote.core.model.ThemeMode.LIGHT -> false
        com.nanote.core.model.ThemeMode.DARK -> true
        com.nanote.core.model.ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val extra = if (dark) NanoteExtra(
        success = Color(0xFF3ECF8E), warning = Color(0xFFFFB84D),
        surfaceVariant = Color(0xFF1C2838), secondaryFg = Color(0xFFBAD4FF),
        accentFg = Color(0xFFBAD4FF), ink = Color(0xFFE8EEF7), paper = Color(0xFF1A1F2E),
    ) else NanoteExtra(
        success = Color(0xFF22A06B), warning = Color(0xFFFF9F1C),
        surfaceVariant = Color(0xFFEEF2F8), secondaryFg = Color(0xFF0A3A8F),
        accentFg = Color(0xFF0A3A8F), ink = Color(0xFF16233A), paper = Color(0xFFFFFFFF),
    )
    CompositionLocalProvider(LocalNanoteExtra provides extra) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = NanoteTypography,
            content = content,
        )
    }
}
