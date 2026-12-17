package com.rexpal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.rexpal.core.RectFraction
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal fun arrangePanes(
    rects: List<RectFraction>,
    width: Float,
    height: Float,
    minWidth: Float = 120f,
    minHeight: Float = 72f,
): List<RectFraction> {
    if (rects.isEmpty()) return rects
    val safeW = width.coerceAtLeast(1f)
    val safeH = height.coerceAtLeast(1f)
    if (rects.all { it.w * safeW >= minWidth && it.h * safeH >= minHeight }) return rects

    val count = rects.size
    fun rowsFor(columns: Int) = (count + columns - 1) / columns
    val columns = (1..count).maxBy { c ->
        min(safeW / c / minWidth, safeH / rowsFor(c) / minHeight)
    }
    val rows = rowsFor(columns)
    return List(count) { index ->
        val row = index / columns
        val inRow = if (row == rows - 1) count - row * columns else columns
        RectFraction(
            x = (index % columns).toFloat() / inRow,
            y = row.toFloat() / rows,
            w = 1f / inRow,
            h = 1f / rows,
        )
    }
}

internal fun imeAnchorY(
    fullHeightPx: Float,
    paneBounds: RectFraction,
    cursorRow: Int,
    cursorVisible: Boolean,
    rowCount: Int,
    cellHeightPx: Float,
    topPaddingPx: Float,
    holdAnchorY: Float? = null,
): Float {
    if (fullHeightPx <= 0f) return 0f
    val paneTop = paneBounds.y * fullHeightPx
    val paneHeight = paneBounds.h * fullHeightPx
    val paneBottom = paneTop + paneHeight
    if (holdAnchorY != null) return holdAnchorY.coerceIn(paneTop, paneBottom)
    if (!cursorVisible || rowCount <= 0) return paneBottom
    val effectiveCellH = if (cellHeightPx > 0f) cellHeightPx else paneHeight / rowCount
    val cursorBottom = paneTop + topPaddingPx + (cursorRow.coerceIn(0, rowCount - 1) + 1) * effectiveCellH
    // Leave 3 rows + bottom padding so TUI footers (agent status bars, tmux/vim) stay visible above the keyboard.
    return (cursorBottom + effectiveCellH * 3f + topPaddingPx).coerceIn(paneTop, paneBottom)
}

internal fun imeSlideOffsetPx(
    anchorYPx: Float,
    visibleHeightPx: Int,
    imeOverlapPx: Int,
): Int {
    if (imeOverlapPx <= 0) return 0
    return (anchorYPx - visibleHeightPx).roundToInt().coerceIn(0, imeOverlapPx)
}

private val RectConverter = TwoWayConverter<RectFraction, AnimationVector4D>(
    { AnimationVector4D(it.x, it.y, it.w, it.h) },
    { RectFraction(it.v1, it.v2, it.v3, it.v4) },
)

// Terminal keeps one size until the frame settles so zoom triggers one PTY resize and never stretches text.
@Composable
internal fun Modifier.animatedPaneBounds(
    target: RectFraction,
    decoration: Modifier,
    onSettled: () -> Unit,
): Modifier {
    val frame = remember { Animatable(target, RectConverter) }
    var from by remember { mutableStateOf(target) }
    val settled by rememberUpdatedState(onSettled)
    LaunchedEffect(target) {
        from = frame.value
        frame.animateTo(
            targetValue = target,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 420f,
                visibilityThreshold = RectFraction(0.001f, 0.001f, 0.001f, 0.001f),
            ),
        )
        from = target
        settled()
    }
    // Stretch parent by one gap so seams appear only between panes, with no outer margin.
    fun extent(fraction: Float, parent: Int, gap: Int) = ((fraction * (parent + gap)).roundToInt() - gap).coerceAtLeast(1)
    // Shared across the two layout passes without mutating Compose state during measure.
    val parentSize = remember { IntArray(2) }
    return this
        .zIndex(if (from != target || target == RectFraction.Full) 1f else 0f)
        .layout { measurable, constraints ->
            val gap = 2.dp.roundToPx()
            parentSize[0] = constraints.maxWidth
            parentSize[1] = constraints.maxHeight
            val now = frame.value
            val placeable = measurable.measure(
                Constraints.fixed(extent(now.w, parentSize[0], gap), extent(now.h, parentSize[1], gap)),
            )
            layout(placeable.width, placeable.height) {
                placeable.place((now.x * (parentSize[0] + gap)).roundToInt(), (now.y * (parentSize[1] + gap)).roundToInt())
            }
        }
        .then(decoration)
        .layout { measurable, constraints ->
            val gap = 2.dp.roundToPx()
            val content = measurable.measure(
                Constraints.fixed(
                    extent(max(from.w, target.w), parentSize[0], gap),
                    extent(max(from.h, target.h), parentSize[1], gap),
                ),
            )
            layout(constraints.maxWidth, constraints.maxHeight) { content.place(0, 0) }
        }
}
