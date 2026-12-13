package com.rexpal.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.rexpal.data.ThemeMode
import com.rexpal.terminal.TerminalFontLoader

@Immutable
data class RexStatusColors(
    val live: Color,
    val liveContainer: Color,
    val waiting: Color,
    val waitingContainer: Color,
    val offline: Color,
    val offlineContainer: Color,
)

private val DarkStatusColors = RexStatusColors(
    live = Color(0xFF34D399),
    liveContainer = Color(0xFF103227),
    waiting = Color(0xFFFBBF24),
    waitingContainer = Color(0xFF3B2B0E),
    offline = Color(0xFFF87171),
    offlineContainer = Color(0xFF3E1719),
)

private val LightStatusColors = RexStatusColors(
    live = Color(0xFF0F7B55),
    liveContainer = Color(0xFFD4F5E7),
    waiting = Color(0xFFB45309),
    waitingContainer = Color(0xFFFEF0C7),
    offline = Color(0xFFC53030),
    offlineContainer = Color(0xFFFDE2E2),
)

private val RexDarkColorScheme = darkColorScheme(
    primary = Color(0xFF82B1FF),
    onPrimary = Color(0xFF08244E),
    primaryContainer = Color(0xFF163A6E),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF9DB2CE),
    onSecondary = Color(0xFF152538),
    secondaryContainer = Color(0xFF273447),
    onSecondaryContainer = Color(0xFFD5E2F5),
    tertiary = Color(0xFF5EEAD4),
    onTertiary = Color(0xFF04322B),
    background = Color(0xFF101318),
    onBackground = Color(0xFFE6ECF5),
    surface = Color(0xFF101318),
    onSurface = Color(0xFFE6ECF5),
    surfaceVariant = Color(0xFF1E242E),
    onSurfaceVariant = Color(0xFF9AA6B8),
    surfaceContainerLowest = Color(0xFF0B0E12),
    surfaceContainerLow = Color(0xFF161A21),
    surfaceContainer = Color(0xFF1C212A),
    surfaceContainerHigh = Color(0xFF242A35),
    surfaceContainerHighest = Color(0xFF2E3543),
    outline = Color(0xFF495366),
    outlineVariant = Color(0xFF2A313E),
    error = Color(0xFFF87171),
    onError = Color(0xFF470C0E),
    errorContainer = Color(0xFF3E1719),
    onErrorContainer = Color(0xFFFECACA),
)

private val RexLightColorScheme = lightColorScheme(
    primary = Color(0xFF1A56DB),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8E6FF),
    onPrimaryContainer = Color(0xFF092252),
    secondary = Color(0xFF475A75),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE5F2),
    onSecondaryContainer = Color(0xFF15253A),
    tertiary = Color(0xFF0F766E),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F7FA),
    onBackground = Color(0xFF141922),
    surface = Color(0xFFF5F7FA),
    onSurface = Color(0xFF141922),
    surfaceVariant = Color(0xFFE5EAF2),
    onSurfaceVariant = Color(0xFF505C6F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF1F6),
    surfaceContainer = Color(0xFFE7ECF3),
    surfaceContainerHigh = Color(0xFFDDE3EC),
    surfaceContainerHighest = Color(0xFFD3DBE6),
    outline = Color(0xFF7A8699),
    outlineVariant = Color(0xFFCDD5E1),
    error = Color(0xFFC53030),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE2E2),
    onErrorContainer = Color(0xFF5C1111),
)

val LocalRexStatusColors = staticCompositionLocalOf { DarkStatusColors }
val LocalMonoFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

@Composable
fun RexPalTheme(
    themeMode: ThemeMode,
    dynamicColor: Boolean,
    content: @Composable (isDark: Boolean) -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> RexDarkColorScheme
        else -> RexLightColorScheme
    }
    val statusColors = if (isDark) DarkStatusColors else LightStatusColors
    val monoFamily = TerminalFontLoader.composeFontFamily(context)

    CompositionLocalProvider(
        LocalRexStatusColors provides statusColors,
        LocalMonoFontFamily provides monoFamily,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography(),
        ) {
            content(isDark)
        }
    }
}
