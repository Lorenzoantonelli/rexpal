package com.rexpal.ui

import com.rexpal.core.RectFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaneLayoutTest {
    private fun arrange(rects: List<RectFraction>) = arrangePanes(rects, width = 411f, height = 740f)

    private fun nestedSplits(count: Int): List<RectFraction> {
        val out = mutableListOf<RectFraction>()
        var rest = RectFraction.Full
        repeat(count - 1) { i ->
            if (i % 2 == 0) {
                out += rest.copy(h = rest.h / 2)
                rest = rest.copy(y = rest.y + rest.h / 2, h = rest.h / 2)
            } else {
                out += rest.copy(w = rest.w / 2)
                rest = rest.copy(x = rest.x + rest.w / 2, w = rest.w / 2)
            }
        }
        return out + rest
    }

    private fun overlap(a: RectFraction, b: RectFraction): Boolean {
        val e = 1e-4f
        return a.x + e < b.x + b.w && b.x + e < a.x + a.w && a.y + e < b.y + b.h && b.y + e < a.y + a.h
    }

    @Test
    fun keepsRexLayoutWhileEveryPaneIsReadable() {
        val three = nestedSplits(3)
        assertEquals(three, arrange(three))
        assertEquals(listOf(RectFraction.Full), arrange(listOf(RectFraction.Full)))
    }

    @Test
    fun everyPaneStaysVisibleAndReadableWithManySplits() {
        for (count in 7..14) {
            val placed = arrange(nestedSplits(count))
            assertEquals(count, placed.size)
            assertEquals("area for $count", 1f, placed.sumOf { (it.w * it.h).toDouble() }.toFloat(), 1e-3f)
            for (r in placed) {
                assertTrue("$count: $r too narrow", r.w * 411f >= 120f)
                assertTrue("$count: $r too short", r.h * 740f >= 72f)
            }
            for (i in placed.indices) for (j in i + 1 until placed.size) {
                assertTrue("$count: pane $i overlaps $j", !overlap(placed[i], placed[j]))
            }
        }
    }

    @Test
    fun wideShortViewportDoesNotInvertGridWhenHeightIsNonPositive() {
        val placed = arrangePanes(nestedSplits(4), width = 600f, height = -20f)
        assertEquals(4, placed.size)
        // With positive width and clamped height=1, a wide strip prefers more columns than rows.
        assertTrue(placed.all { it.h == 1f })
    }

    @Test
    fun cursorNearTopDoesNotSlideWhenKeyboardOpens() {
        val anchor = imeAnchorY(
            fullHeightPx = 2000f,
            paneBounds = RectFraction.Full,
            cursorRow = 1,
            cursorVisible = true,
            rowCount = 45,
            cellHeightPx = 44f,
            topPaddingPx = 12f,
        )
        assertEquals(0, imeSlideOffsetPx(anchor, visibleHeightPx = 1200, imeOverlapPx = 800))
    }

    @Test
    fun cursorNearBottomSlidesFullImeHeightIncludingFooterRoom() {
        // Cursor 3 rows above bottom (like a coding agent prompt above a status footer) slides full IME height.
        val anchor = imeAnchorY(
            fullHeightPx = 2000f,
            paneBounds = RectFraction.Full,
            cursorRow = 41,
            cursorVisible = true,
            rowCount = 45,
            cellHeightPx = 44f,
            topPaddingPx = 12f,
        )
        assertEquals(2000f, anchor, 0.5f)
        assertEquals(800, imeSlideOffsetPx(anchor, visibleHeightPx = 1200, imeOverlapPx = 800))
    }

    @Test
    fun cursorMidScreenSlidesOnlyEnoughToClearKeyboard() {
        val anchor = imeAnchorY(
            fullHeightPx = 2000f,
            paneBounds = RectFraction.Full,
            cursorRow = 30,
            cursorVisible = true,
            rowCount = 45,
            cellHeightPx = 44f,
            topPaddingPx = 12f,
        )
        // 12 + (30 + 1 + 3) * 44 + 12 = 1520; visibleHeight = 1200 -> slide 320px.
        assertEquals(320, imeSlideOffsetPx(anchor, visibleHeightPx = 1200, imeOverlapPx = 800))
    }

    @Test
    fun hiddenCursorAnchorsToFocusedPaneBottomAndHoldPreservesAnchor() {
        val bottomHalf = RectFraction(x = 0f, y = 0.5f, w = 1f, h = 0.5f)
        val hidden = imeAnchorY(
            fullHeightPx = 2000f,
            paneBounds = bottomHalf,
            cursorRow = 0,
            cursorVisible = false,
            rowCount = 22,
            cellHeightPx = 44f,
            topPaddingPx = 12f,
        )
        assertEquals(2000f, hidden, 0.5f)
        assertEquals(800, imeSlideOffsetPx(hidden, visibleHeightPx = 1200, imeOverlapPx = 800))

        val held = imeAnchorY(
            fullHeightPx = 2000f,
            paneBounds = bottomHalf,
            cursorRow = 0,
            cursorVisible = false,
            rowCount = 22,
            cellHeightPx = 44f,
            topPaddingPx = 12f,
            holdAnchorY = 1400f,
        )
        assertEquals(1400f, held, 0.5f)
        assertEquals(200, imeSlideOffsetPx(held, visibleHeightPx = 1200, imeOverlapPx = 800))
    }

    @Test
    fun topSplitFocusedStaysPutWhileBottomSplitSlidesUp() {
        val topHalf = RectFraction(x = 0f, y = 0f, w = 1f, h = 0.5f)
        val bottomHalf = RectFraction(x = 0f, y = 0.5f, w = 1f, h = 0.5f)

        val topAnchor = imeAnchorY(
            fullHeightPx = 2000f,
            paneBounds = topHalf,
            cursorRow = 21,
            cursorVisible = true,
            rowCount = 22,
            cellHeightPx = 44f,
            topPaddingPx = 12f,
        )
        assertEquals(0, imeSlideOffsetPx(topAnchor, visibleHeightPx = 1200, imeOverlapPx = 800))

        val bottomAnchor = imeAnchorY(
            fullHeightPx = 2000f,
            paneBounds = bottomHalf,
            cursorRow = 10,
            cursorVisible = true,
            rowCount = 22,
            cellHeightPx = 44f,
            topPaddingPx = 12f,
        )
        // paneTop(1000) + 12 + (10 + 1 + 3) * 44 + 12 = 1640 -> slide 440px.
        assertEquals(440, imeSlideOffsetPx(bottomAnchor, visibleHeightPx = 1200, imeOverlapPx = 800))
        assertEquals(0, imeSlideOffsetPx(bottomAnchor, visibleHeightPx = 2000, imeOverlapPx = 0))
    }

    @Test
    fun splitEntryRectStartsCollapsedAtParentFarEdge() {
        val bottomHalf = RectFraction(x = 0f, y = 0.5f, w = 1f, h = 0.5f)
        val downEntry = splitEntryRect(bottomHalf, listOf(RectFraction.Full))
        assertEquals(0f, downEntry.x, 1e-4f)
        assertEquals(1f, downEntry.y, 1e-4f)
        assertEquals(1f, downEntry.w, 1e-4f)
        assertTrue(downEntry.h < 0.01f)

        val rightHalf = RectFraction(x = 0.5f, y = 0f, w = 0.5f, h = 1f)
        val rightEntry = splitEntryRect(rightHalf, listOf(RectFraction.Full))
        assertEquals(1f, rightEntry.x, 1e-4f)
        assertEquals(0f, rightEntry.y, 1e-4f)
        assertTrue(rightEntry.w < 0.01f)
        assertEquals(1f, rightEntry.h, 1e-4f)

        // Initial composition with no prior rects keeps target unchanged.
        assertEquals(bottomHalf, splitEntryRect(bottomHalf, emptyList()))
    }
}
