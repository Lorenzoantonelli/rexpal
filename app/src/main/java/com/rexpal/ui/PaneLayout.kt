package com.rexpal.ui

import com.rexpal.core.RectFraction
import kotlin.math.min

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
