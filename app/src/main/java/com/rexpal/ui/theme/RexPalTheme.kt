package com.rexpal.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexpal.data.ThemeMode
import com.rexpal.terminal.TerminalFontLoader
import com.rexpal.terminal.TerminalPalette

@Immutable
data class RexStatusColors(
    val live: Color,
    val done: Color,
    val waiting: Color,
    val offline: Color,
)

private val DarkStatusColors = RexStatusColors(
    live = Color(0xFF6CC98B),
    done = Color(0xFF7FB2F0),
    waiting = Color(0xFFF5B53D),
    offline = Color(0xFFFF7B6E),
)

private val LightStatusColors = RexStatusColors(
    live = Color(0xFF1A7A45),
    done = Color(0xFF1F5FB0),
    waiting = Color(0xFF8F5600),
    offline = Color(0xFFB3302A),
)

private val RexDarkColorScheme = darkColorScheme(
    primary = Color(0xFFECEEEA),
    onPrimary = Color(0xFF121312),
    primaryContainer = Color(0xFF333733),
    onPrimaryContainer = Color(0xFFECEEEA),
    inversePrimary = Color(0xFF151715),
    secondary = Color(0xFFC4C8C1),
    onSecondary = Color(0xFF1F211F),
    secondaryContainer = Color(0xFF292C29),
    onSecondaryContainer = Color(0xFFECEEEA),
    tertiary = Color(0xFFC4C8C1),
    onTertiary = Color(0xFF1F211F),
    tertiaryContainer = Color(0xFF292C29),
    onTertiaryContainer = Color(0xFFECEEEA),
    background = Color(0xFF121312),
    onBackground = Color(0xFFECEEEA),
    surface = Color(0xFF121312),
    onSurface = Color(0xFFECEEEA),
    surfaceVariant = Color(0xFF292C29),
    onSurfaceVariant = Color(0xFFA3A8A1),
    surfaceTint = Color(0xFFECEEEA),
    inverseSurface = Color(0xFFECEEEA),
    inverseOnSurface = Color(0xFF151715),
    surfaceContainerLowest = Color(0xFF0C0D0C),
    surfaceContainerLow = Color(0xFF1B1D1B),
    surfaceContainer = Color(0xFF1F211F),
    surfaceContainerHigh = Color(0xFF292C29),
    surfaceContainerHighest = Color(0xFF333733),
    outline = Color(0xFF656A64),
    outlineVariant = Color(0xFF2B2E2B),
    error = Color(0xFFFF7B6E),
    onError = Color(0xFF3A0905),
    errorContainer = Color(0xFF48211D),
    onErrorContainer = Color(0xFFFFD9D4),
)

private val RexLightColorScheme = lightColorScheme(
    primary = Color(0xFF151715),
    onPrimary = Color(0xFFF7F8F6),
    primaryContainer = Color(0xFFD2D7CF),
    onPrimaryContainer = Color(0xFF151715),
    inversePrimary = Color(0xFFECEEEA),
    secondary = Color(0xFF3F443E),
    onSecondary = Color(0xFFF7F8F6),
    secondaryContainer = Color(0xFFE1E5DE),
    onSecondaryContainer = Color(0xFF151715),
    tertiary = Color(0xFF3F443E),
    onTertiary = Color(0xFFF7F8F6),
    tertiaryContainer = Color(0xFFE1E5DE),
    onTertiaryContainer = Color(0xFF151715),
    background = Color(0xFFF1F3EF),
    onBackground = Color(0xFF151715),
    surface = Color(0xFFF1F3EF),
    onSurface = Color(0xFF151715),
    surfaceVariant = Color(0xFFE1E5DE),
    onSurfaceVariant = Color(0xFF555B54),
    surfaceTint = Color(0xFF151715),
    inverseSurface = Color(0xFF1F211F),
    inverseOnSurface = Color(0xFFECEEEA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFE9ECE7),
    surfaceContainerHigh = Color(0xFFE1E5DE),
    surfaceContainerHighest = Color(0xFFD7DCD4),
    outline = Color(0xFF7F867D),
    outlineVariant = Color(0xFFD9DDD6),
    error = Color(0xFFB3302A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF8DAD6),
    onErrorContainer = Color(0xFF4A0F0B),
)

private val RexShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

val RexSheetShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

private const val UI_FONT_ASSET = "fonts/SchibstedGrotesk-Variable.ttf"

@Volatile
private var cachedUiFontFamily: FontFamily? = null

@OptIn(ExperimentalTextApi::class)
private fun uiFontFamily(context: Context): FontFamily {
    cachedUiFontFamily?.let { return it }
    val assets = context.applicationContext.assets
    val family = FontFamily(
        listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
            Font(
                path = UI_FONT_ASSET,
                assetManager = assets,
                weight = weight,
                variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
            )
        },
    )
    cachedUiFontFamily = family
    return family
}

private fun rexTypography(ui: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.ui(
        weight: FontWeight = FontWeight.Normal,
        tracking: TextUnit = 0.sp,
    ) = copy(fontFamily = ui, fontWeight = weight, letterSpacing = tracking)
    return base.copy(
        displaySmall = base.displaySmall.ui(FontWeight.SemiBold, (-0.8).sp),
        headlineMedium = base.headlineMedium.ui(FontWeight.SemiBold, (-0.6).sp),
        headlineSmall = base.headlineSmall.ui(FontWeight.SemiBold, (-0.5).sp),
        titleLarge = base.titleLarge.ui(FontWeight.SemiBold, (-0.3).sp).copy(fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = base.titleMedium.ui(FontWeight.SemiBold, (-0.1).sp),
        titleSmall = base.titleSmall.ui(FontWeight.SemiBold),
        bodyLarge = base.bodyLarge.ui(),
        bodyMedium = base.bodyMedium.ui(),
        bodySmall = base.bodySmall.ui().copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = base.labelLarge.ui(FontWeight.SemiBold),
        labelMedium = base.labelMedium.ui(FontWeight.Medium),
        labelSmall = base.labelSmall.ui(FontWeight.Medium, 0.1.sp).copy(fontSize = 12.sp, lineHeight = 16.sp),
    )
}

val LocalRexStatusColors = staticCompositionLocalOf { DarkStatusColors }
val LocalMonoFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }
val LocalAppIsDark = staticCompositionLocalOf { true }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
        LocalAppIsDark provides isDark,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = RexShapes,
            typography = remember(context) { rexTypography(uiFontFamily(context)) },
        ) {
            content(isDark)
        }
    }
}

@Composable
fun TerminalChromeTheme(palette: TerminalPalette, content: @Composable () -> Unit) {
    val colors = remember(palette) {
        val bg = Color(palette.background)
        val fg = Color(palette.foreground)
        fun mix(amount: Float) = lerp(bg, fg, amount)
        val base = if (palette.isDark) RexDarkColorScheme else RexLightColorScheme
        base.copy(
            primary = fg,
            onPrimary = bg,
            primaryContainer = mix(0.20f),
            onPrimaryContainer = fg,
            secondaryContainer = mix(0.14f),
            onSecondaryContainer = fg,
            background = bg,
            onBackground = fg,
            surface = bg,
            onSurface = fg,
            onSurfaceVariant = mix(0.68f),
            surfaceContainerLowest = bg,
            surfaceContainerLow = mix(0.04f),
            surfaceContainer = mix(0.07f),
            surfaceContainerHigh = mix(0.12f),
            surfaceContainerHighest = mix(0.18f),
            outline = mix(0.42f),
            outlineVariant = mix(0.13f),
        )
    }
    CompositionLocalProvider(
        LocalRexStatusColors provides if (palette.isDark) DarkStatusColors else LightStatusColors,
        LocalAppIsDark provides palette.isDark,
    ) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
