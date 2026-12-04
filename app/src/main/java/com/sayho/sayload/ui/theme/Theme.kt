package com.sayho.sayload.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.sayho.sayload.data.ThemeMode

private val Purple = Color(0xFF7C4DFF)
private val PurpleDark = Color(0xFF5B34CC)
private val Teal = Color(0xFF00C2A8)

private val DarkColors = darkColorScheme(
    primary = Purple,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2A1F55),
    onPrimaryContainer = Color(0xFFD9CCFF),
    secondary = Teal,
    onSecondary = Color(0xFF00201B),
    background = Color(0xFF0B1020),
    onBackground = Color(0xFFE8E9F3),
    surface = Color(0xFF121729),
    onSurface = Color(0xFFE8E9F3),
    surfaceVariant = Color(0xFF1C2237),
    onSurfaceVariant = Color(0xFFB9BDD4),
    outline = Color(0xFF3A4160),
    error = Color(0xFFFF6B6B)
)

private val LightColors = lightColorScheme(
    primary = PurpleDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E1FF),
    onPrimaryContainer = Color(0xFF23005C),
    secondary = Color(0xFF00897B),
    onSecondary = Color.White,
    background = Color(0xFFF7F7FB),
    onBackground = Color(0xFF14161F),
    surface = Color.White,
    onSurface = Color(0xFF14161F),
    surfaceVariant = Color(0xFFEDEEF6),
    onSurfaceVariant = Color(0xFF474B60),
    outline = Color(0xFFC6C8D8),
    error = Color(0xFFB3261E)
)

@Composable
fun NazzelTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides if (com.sayho.sayload.i18n.Tr.isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = Typography(),
            content = content
        )
    }
}
