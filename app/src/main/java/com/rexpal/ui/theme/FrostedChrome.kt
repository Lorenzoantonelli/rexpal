package com.rexpal.ui.theme

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * Frosted Mineral Chrome helpers.
 *
 * Uses Haze 2.2 hardware backdrop blur (RenderEffect on API 31+, automatic translucent fallback on
 * API 28-30) with subtle specular hairline edges so chrome reads cleanly over scrolling lists and
 * live terminal canvases without ever turning into decorative glass noise.
 */
@Composable
fun rememberFrostedBarStyle(
    baseColor: Color = MaterialTheme.colorScheme.background,
    isDark: Boolean = LocalAppIsDark.current,
    blurRadius: Dp = 20.dp,
): HazeBlurStyle = remember(baseColor, isDark, blurRadius) {
    val tintAlpha = if (isDark) 0.72f else 0.78f
    HazeBlurStyle {
        backgroundColor(baseColor)
        colorEffects(listOf(HazeColorEffect.tint(baseColor.copy(alpha = tintAlpha))))
        blurRadius(blurRadius)
        noiseFactor(0.015f)
        fallbackColorEffect(HazeColorEffect.tint(baseColor.copy(alpha = 0.94f)))
    }
}

@Composable
fun rememberFrostedOverlayStyle(
    baseColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    isDark: Boolean = LocalAppIsDark.current,
    blurRadius: Dp = 22.dp,
): HazeBlurStyle = remember(baseColor, isDark, blurRadius) {
    val tintAlpha = if (isDark) 0.68f else 0.78f
    HazeBlurStyle {
        backgroundColor(baseColor)
        colorEffects(listOf(HazeColorEffect.tint(baseColor.copy(alpha = tintAlpha))))
        blurRadius(blurRadius)
        noiseFactor(0.02f)
        fallbackColorEffect(HazeColorEffect.tint(baseColor.copy(alpha = 0.94f)))
    }
}

@Composable
fun frostedBorderColor(isDark: Boolean = LocalAppIsDark.current): Color {
    val fg = MaterialTheme.colorScheme.onSurface
    return fg.copy(alpha = if (isDark) 0.12f else 0.09f)
}

@Composable
fun frostedSheetContainerColor(isDark: Boolean = LocalAppIsDark.current): Color {
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    return base.copy(alpha = if (isDark) 0.92f else 0.95f)
}

@Composable
fun frostedSheetScrimColor(isDark: Boolean = LocalAppIsDark.current): Color {
    return if (isDark) Color(0x8806080C) else Color(0x4D0D1420)
}

fun Modifier.frostedOverlay(
    hazeState: HazeState,
    baseColor: Color,
    isDark: Boolean,
    shape: Shape = RoundedCornerShape(999.dp),
    borderWidth: Dp = 0.75.dp,
    blurRadius: Dp = 20.dp,
): Modifier = composed {
    val style = rememberFrostedOverlayStyle(baseColor = baseColor, isDark = isDark, blurRadius = blurRadius)
    val stroke = frostedBorderColor(isDark)
    this
        .clip(shape)
        .hazeBlur(input = HazeInput.Sources(hazeState), style = style)
        .border(borderWidth, stroke, shape)
}

/**
 * Gently blurs the underlying screen content on Android 12+ (API 31+) whenever a modal bottom
 * sheet or confirmation dialog is active, giving real spatial depth behind translucent sheets.
 */
fun Modifier.modalBackdropBlur(
    active: Boolean,
    radius: Dp = 10.dp,
): Modifier = composed {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@composed this
    val animatedRadius by animateDpAsState(
        targetValue = if (active) radius else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "modal_backdrop_blur",
    )
    if (animatedRadius > 0.5.dp) {
        this.blur(radius = animatedRadius, edgeTreatment = BlurredEdgeTreatment.Rectangle)
    } else {
        this
    }
}
