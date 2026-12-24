package com.rexpal.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.rexpal.core.RectFraction
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

internal const val MIN_PANE_WIDTH_DP = 180f
internal const val MIN_PANE_HEIGHT_DP = 72f

internal data class PaneCanvasLayout(
    val rects: List<RectFraction>,
    val canvasWidthDp: Float,
)

internal fun arrangePanes(
    rects: List<RectFraction>,
    width: Float,
    height: Float,
    minWidth: Float = MIN_PANE_WIDTH_DP,
    minHeight: Float = MIN_PANE_HEIGHT_DP,
): PaneCanvasLayout {
    val safeW = width.coerceAtLeast(1f)
    val safeH = height.coerceAtLeast(1f)
    if (rects.isEmpty()) return PaneCanvasLayout(rects, safeW)

    val allTallEnough = rects.all { it.h * safeH >= minHeight }
    if (allTallEnough) {
        if (rects.all { it.w * safeW >= minWidth }) {
            return PaneCanvasLayout(rects, safeW)
        }
        balanceNarrowColumns(rects, safeW, minWidth)?.let { return it }
    }

    val count = rects.size
    fun rowsFor(columns: Int) = (count + columns - 1) / columns
    val maxFitRows = (safeH / minHeight).toInt().coerceAtLeast(1)
    val minColumnsForHeight = (count + maxFitRows - 1) / maxFitRows
    val columns = if (minColumnsForHeight * minWidth <= safeW) {
        (1..count).maxBy { c ->
            min(safeW / c / minWidth, safeH / rowsFor(c) / minHeight)
        }
    } else {
        minColumnsForHeight
    }
    val rows = rowsFor(columns)
    val canvasW = maxOf(safeW, columns * minWidth)
    val grid = List(count) { index ->
        val row = index / columns
        val inRow = if (row == rows - 1) count - row * columns else columns
        RectFraction(
            x = (index % columns).toFloat() / inRow,
            y = row.toFloat() / rows,
            w = 1f / inRow,
            h = 1f / rows,
        )
    }
    return PaneCanvasLayout(grid, canvasW)
}

private fun balanceNarrowColumns(
    rects: List<RectFraction>,
    viewportW: Float,
    minWidth: Float,
): PaneCanvasLayout? {
    val eps = 1e-3f
    val rawBreaks = buildList(rects.size * 2) {
        for (r in rects) {
            add(r.x.coerceIn(0f, 1f))
            add((r.x + r.w).coerceIn(0f, 1f))
        }
    }.sorted()
    val breaks = ArrayList<Float>(rawBreaks.size)
    for (b in rawBreaks) {
        if (breaks.isEmpty() || b - breaks.last() > eps) breaks.add(b)
    }
    if (breaks.size < 2) return null

    fun breakIndex(v: Float): Int {
        var best = 0
        var bestDist = Float.MAX_VALUE
        for (i in breaks.indices) {
            val d = abs(breaks[i] - v)
            if (d < bestDist) {
                bestDist = d
                best = i
            }
        }
        return best
    }

    val spans = rects.map { r -> breakIndex(r.x) to breakIndex(r.x + r.w) }
    if (spans.any { (s, e) -> e <= s }) return null

    val stripWidths = FloatArray(breaks.size - 1) { i -> (breaks[i + 1] - breaks[i]) * viewportW }
    // Grow narrower spans first; strip widths only increase so earlier panes stay >= minWidth without inflating wide columns.
    for ((s, e) in spans.sortedBy { (s, e) -> e - s }) {
        var currentW = 0f
        for (i in s until e) currentW += stripWidths[i]
        if (currentW < minWidth && currentW > 0f) {
            val scale = minWidth / currentW
            for (i in s until e) stripWidths[i] *= scale
        }
    }

    val prefix = FloatArray(breaks.size)
    for (i in stripWidths.indices) prefix[i + 1] = prefix[i] + stripWidths[i]
    val totalW = prefix.last().coerceAtLeast(viewportW)
    val balanced = rects.mapIndexed { idx, r ->
        val (s, e) = spans[idx]
        val left = prefix[s] / totalW
        val right = prefix[e] / totalW
        r.copy(x = left, w = (right - left).coerceAtLeast(1e-4f))
    }
    return PaneCanvasLayout(balanced, totalW)
}

internal fun zoomedViewportBounds(
    scrollPx: Float,
    viewportWidthPx: Int,
    canvasWidthPx: Int,
    gapPx: Int,
): RectFraction {
    if (viewportWidthPx <= 0 || canvasWidthPx <= viewportWidthPx) return RectFraction.Full
    val span = (canvasWidthPx + gapPx).toFloat()
    val clampedScroll = scrollPx.coerceIn(0f, (canvasWidthPx - viewportWidthPx).toFloat())
    return RectFraction(
        x = clampedScroll / span,
        y = 0f,
        w = (viewportWidthPx + gapPx).toFloat() / span,
        h = 1f,
    )
}

internal fun scrollTargetToRevealPane(
    currentScrollPx: Float,
    paneLeftPx: Float,
    paneRightPx: Float,
    viewportWidthPx: Float,
    maxScrollPx: Float,
): Float {
    if (maxScrollPx <= 0f || viewportWidthPx <= 0f) return 0f
    val clamped = currentScrollPx.coerceIn(0f, maxScrollPx)
    val paneWidth = paneRightPx - paneLeftPx
    val target = when {
        paneWidth >= viewportWidthPx -> paneLeftPx
        paneLeftPx < clamped -> paneLeftPx
        paneRightPx > clamped + viewportWidthPx -> paneRightPx - viewportWidthPx
        else -> clamped
    }
    return target.coerceIn(0f, maxScrollPx)
}

@Stable
internal class HorizontalScrollState(
    private val onScrollActivity: () -> Unit = {},
) {
    var scrollPx by mutableFloatStateOf(0f)
        private set
    var maxScrollPx by mutableFloatStateOf(0f)
        private set
    var viewportWidthPx by mutableFloatStateOf(0f)
        private set
    private var activeFlingCancel: (() -> Unit)? = null

    fun updateBounds(maxScroll: Float, viewportWidth: Float) {
        maxScrollPx = maxScroll.coerceAtLeast(0f)
        viewportWidthPx = viewportWidth.coerceAtLeast(0f)
        scrollPx = scrollPx.coerceIn(0f, maxScrollPx)
    }

    fun sync(scroll: Float, maxScroll: Float, viewportWidth: Float, notify: Boolean) {
        val prev = scrollPx
        updateBounds(maxScroll, viewportWidth)
        scrollPx = scroll.coerceIn(0f, maxScrollPx)
        if (notify && scrollPx != prev) {
            onScrollActivity()
        }
    }

    fun snapTo(targetPx: Float) {
        val next = targetPx.coerceIn(0f, maxScrollPx)
        if (next != scrollPx) {
            scrollPx = next
            onScrollActivity()
        }
    }

    fun registerFling(cancel: () -> Unit) {
        if (activeFlingCancel !== cancel) {
            activeFlingCancel?.invoke()
            activeFlingCancel = cancel
        }
    }

    fun stopFling() {
        activeFlingCancel?.invoke()
        activeFlingCancel = null
    }

    fun canScroll(direction: Int): Boolean =
        if (direction > 0) scrollPx < maxScrollPx - 0.5f else scrollPx > 0.5f

    fun consumeDelta(deltaPx: Float): Float {
        if (maxScrollPx <= 0.5f || deltaPx == 0f) return 0f
        val next = (scrollPx + deltaPx).coerceIn(0f, maxScrollPx)
        val consumed = next - scrollPx
        if (consumed != 0f) {
            scrollPx = next
            onScrollActivity()
        }
        return consumed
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

private val PaneMotionSpring = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 460f,
    // Sub-pixel threshold on 2400px displays so the final frame never snaps.
    visibilityThreshold = RectFraction(0.0004f, 0.0004f, 0.0004f, 0.0004f),
)

// Start a newly created split collapsed at the parent pane's far edge so the seam glides 1:1 with the shrinking pane.
internal fun splitEntryRect(target: RectFraction, previousRects: Collection<RectFraction>): RectFraction {
    val eps = 0.01f
    val parent = previousRects.firstOrNull { prev ->
        target.x >= prev.x - eps &&
            target.y >= prev.y - eps &&
            target.x + target.w <= prev.x + prev.w + eps &&
            target.y + target.h <= prev.y + prev.h + eps &&
            (target.w < prev.w - eps || target.h < prev.h - eps)
    } ?: return target
    return when {
        target.h < parent.h - eps && target.y > parent.y + eps ->
            RectFraction(target.x, parent.y + parent.h, target.w, 0.001f)
        target.w < parent.w - eps && target.x > parent.x + eps ->
            RectFraction(parent.x + parent.w, target.y, 0.001f, target.h)
        target.h < parent.h - eps ->
            RectFraction(target.x, parent.y, target.w, 0.001f)
        else ->
            RectFraction(parent.x, target.y, 0.001f, target.h)
    }
}

// Terminal keeps its settled size while animating so zoom/split triggers one PTY resize at the end and never stretches text.
@Composable
internal fun Modifier.animatedPaneBounds(
    target: RectFraction,
    initial: RectFraction = target,
    elevate: Boolean = false,
    decoration: Modifier,
    onSettled: () -> Unit,
): Modifier {
    val isNewSplit = remember { initial != target }
    val frame = remember { Animatable(if (ValueAnimator.areAnimatorsEnabled()) initial else target, RectConverter) }
    val entryAlpha = remember { Animatable(if (isNewSplit && ValueAnimator.areAnimatorsEnabled()) 0f else 1f) }
    var settledSize by remember { mutableStateOf(target) }
    var animating by remember { mutableStateOf(isNewSplit) }
    val settled by rememberUpdatedState(onSettled)

    LaunchedEffect(Unit) {
        if (entryAlpha.value < 1f) {
            entryAlpha.animateTo(1f, animationSpec = tween(durationMillis = 150))
        }
    }

    LaunchedEffect(target) {
        if (frame.value != target) {
            animating = true
            if (ValueAnimator.areAnimatorsEnabled()) {
                frame.animateTo(targetValue = target, animationSpec = PaneMotionSpring)
            } else {
                frame.snapTo(target)
            }
        }
        settledSize = target
        animating = false
        settled()
    }

    // Stretch parent by one gap so seams appear only between panes, with no outer margin.
    fun extent(fraction: Float, parent: Int, gap: Int) = ((fraction * (parent + gap)).roundToInt() - gap).coerceAtLeast(1)
    // Shared across the two layout passes without mutating Compose state during measure.
    val parentSize = remember { IntArray(2) }
    val z = when {
        elevate -> 2f
        animating -> 1f
        else -> 0f
    }
    return this
        .zIndex(z)
        .graphicsLayer { alpha = entryAlpha.value }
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
                    extent(settledSize.w, parentSize[0], gap),
                    extent(settledSize.h, parentSize[1], gap),
                ),
            )
            layout(constraints.maxWidth, constraints.maxHeight) { content.place(0, 0) }
        }
}
