package com.rexpal.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.rexpal.core.PaneInfo
import com.rexpal.core.ProgramActivity
import com.rexpal.core.RectFraction
import com.rexpal.core.SplitDirection
import com.rexpal.ui.theme.LocalRexStatusColors
import kotlinx.coroutines.delay

internal val PaneMapSize = DpSize(26.dp, 20.dp)
private const val IDLE_TILE_ALPHA = 0.2f

@Composable
internal fun activityColor(activity: ProgramActivity): Color {
    val status = LocalRexStatusColors.current
    return when (activity) {
        ProgramActivity.WAITING -> status.waiting
        ProgramActivity.WORKING -> status.live
        ProgramActivity.DONE -> status.done
        ProgramActivity.ERROR -> status.offline
        ProgramActivity.IDLE -> MaterialTheme.colorScheme.outline
    }
}

@Composable
internal fun PaneMap(
    panes: List<PaneInfo>,
    modifier: Modifier = Modifier,
    focusedBlockId: String? = null,
    size: DpSize = PaneMapSize,
) {
    val tiled = remember(panes) {
        panes.filterNot { it.isFloating }.ifEmpty { listOf(PaneInfo(blockId = "")) }
    }
    val screen = LocalConfiguration.current
    val rects = remember(tiled, screen) {
        // Match TerminalWorkspaceScreen's arrangePanes (minus ~120dp chrome) so map and terminal agree.
        arrangePanes(tiled.map { it.rect }, screen.screenWidthDp.toFloat(), (screen.screenHeightDp - 120f).coerceAtLeast(1f)).rects
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val fills = tiled.map { pane ->
        val activity = pane.status?.activity ?: ProgramActivity.IDLE
        when {
            activity != ProgramActivity.IDLE -> activityColor(activity)
            tiled.size > 1 && pane.blockId == focusedBlockId -> ink
            else -> ink.copy(alpha = IDLE_TILE_ALPHA)
        }
    }

    val waiting = tiled.any { it.status?.activity == ProgramActivity.WAITING }
    var cursorOn by remember { mutableStateOf(true) }
    LaunchedEffect(waiting) {
        // Blink 4 times then hold solid (WCAG 2.2.2).
        cursorOn = true
        val animationsOff = coroutineContext[MotionDurationScale]?.scaleFactor == 0f
        if (!waiting || animationsOff) return@LaunchedEffect
        repeat(4) {
            delay(530)
            cursorOn = false
            delay(530)
            cursorOn = true
        }
    }

    Canvas(modifier = modifier.size(size).clip(RoundedCornerShape(20))) {
        tiled.forEachIndexed { index, pane ->
            val blinkedOff = !cursorOn && pane.status?.activity == ProgramActivity.WAITING
            drawPane(rects[index], if (blinkedOff) fills[index].copy(alpha = 0.25f) else fills[index])
        }
    }
}

@Composable
internal fun SplitGlyph(
    direction: SplitDirection,
    color: Color,
    modifier: Modifier = Modifier,
    size: DpSize = DpSize(22.dp, 17.dp),
) {
    val (existing, created) = when (direction) {
        SplitDirection.RIGHT -> RectFraction(0f, 0f, 0.5f, 1f) to RectFraction(0.5f, 0f, 0.5f, 1f)
        SplitDirection.DOWN -> RectFraction(0f, 0f, 1f, 0.5f) to RectFraction(0f, 0.5f, 1f, 0.5f)
    }
    Canvas(modifier = modifier.size(size).clip(RoundedCornerShape(20))) {
        drawPane(existing, color.copy(alpha = 0.3f))
        drawPane(created, color)
    }
}

private fun DrawScope.drawPane(rect: RectFraction, color: Color) {
    val gap = 1.5.dp.toPx()
    // Grow canvas by one gap so seams appear only between panes.
    val w = size.width + gap
    val h = size.height + gap
    drawRect(
        color = color,
        topLeft = Offset(rect.x * w, rect.y * h),
        size = Size(rect.w * w - gap, rect.h * h - gap),
    )
}
