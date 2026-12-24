package com.rexpal.ui

import com.rexpal.core.RectFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(PaneCanvasLayout(three, 411f), arrange(three))
        assertEquals(PaneCanvasLayout(listOf(RectFraction.Full), 411f), arrange(listOf(RectFraction.Full)))
    }

    @Test
    fun wideSideBySideSplitsExpandCanvasHorizontallyWithoutDestroyingLayout() {
        val threeCols = List(3) { i -> RectFraction(x = i / 3f, y = 0f, w = 1f / 3f, h = 1f) }
        val placed3 = arrange(threeCols)
        assertEquals(540f, placed3.canvasWidthDp, 0.5f)
        threeCols.zip(placed3.rects).forEach { (expected, actual) ->
            assertEquals(expected.x, actual.x, 1e-4f)
            assertEquals(expected.y, actual.y, 1e-4f)
            assertEquals(expected.w, actual.w, 1e-4f)
            assertEquals(expected.h, actual.h, 1e-4f)
            assertTrue(actual.w * placed3.canvasWidthDp >= MIN_PANE_WIDTH_DP - 0.1f)
        }

        val fourCols = List(4) { i -> RectFraction(x = i / 4f, y = 0f, w = 0.25f, h = 1f) }
        val placed4 = arrange(fourCols)
        assertEquals(fourCols, placed4.rects)
        assertEquals(720f, placed4.canvasWidthDp, 0.5f)
    }

    @Test
    fun asymmetricSplitsGrowOnlyNarrowColumnsWithoutBallooningWidePanes() {
        // Two default 50/50 horizontal splits produce 50% / 25% / 25%.
        val twoRightSplits = listOf(
            RectFraction(0f, 0f, 0.5f, 1f),
            RectFraction(0.5f, 0f, 0.25f, 1f),
            RectFraction(0.75f, 0f, 0.25f, 1f),
        )
        val placed = arrange(twoRightSplits)
        assertEquals(565.5f, placed.canvasWidthDp, 0.5f)
        assertEquals(205.5f, placed.rects[0].w * placed.canvasWidthDp, 0.5f)
        assertEquals(180f, placed.rects[1].w * placed.canvasWidthDp, 0.5f)
        assertEquals(180f, placed.rects[2].w * placed.canvasWidthDp, 0.5f)
        assertEquals(1f, placed.rects.sumOf { (it.w * it.h).toDouble() }.toFloat(), 1e-3f)

        // Three default 50/50 horizontal splits produce 50% / 25% / 12.5% / 12.5%.
        val threeRightSplits = listOf(
            RectFraction(0f, 0f, 0.5f, 1f),
            RectFraction(0.5f, 0f, 0.25f, 1f),
            RectFraction(0.75f, 0f, 0.125f, 1f),
            RectFraction(0.875f, 0f, 0.125f, 1f),
        )
        val placed4 = arrange(threeRightSplits)
        assertEquals(745.5f, placed4.canvasWidthDp, 0.5f)
        assertEquals(205.5f, placed4.rects[0].w * placed4.canvasWidthDp, 0.5f)
        for (i in 1..3) {
            assertEquals(180f, placed4.rects[i].w * placed4.canvasWidthDp, 0.5f)
        }

        // Mixed vertical + horizontal split keeps top full-width pane aligned with bottom seams.
        val mixed = listOf(
            RectFraction(0f, 0f, 1f, 0.5f),
            RectFraction(0f, 0.5f, 0.5f, 0.5f),
            RectFraction(0.5f, 0.5f, 0.25f, 0.5f),
            RectFraction(0.75f, 0.5f, 0.25f, 0.5f),
        )
        val placedMixed = arrange(mixed)
        assertEquals(565.5f, placedMixed.canvasWidthDp, 0.5f)
        assertEquals(0f, placedMixed.rects[0].x, 1e-4f)
        assertEquals(1f, placedMixed.rects[0].w, 1e-4f)
        for (i in placedMixed.rects.indices) for (j in i + 1 until placedMixed.rects.size) {
            assertTrue("pane $i overlaps $j", !overlap(placedMixed.rects[i], placedMixed.rects[j]))
        }
    }

    @Test
    fun everyPaneStaysVisibleAndReadableWithManySplits() {
        for (count in 7..14) {
            val layout = arrange(nestedSplits(count))
            val placed = layout.rects
            assertEquals(count, placed.size)
            assertEquals("area for $count", 1f, placed.sumOf { (it.w * it.h).toDouble() }.toFloat(), 1e-3f)
            for (r in placed) {
                assertTrue("$count: $r too narrow", r.w * layout.canvasWidthDp >= MIN_PANE_WIDTH_DP - 0.1f)
                assertTrue("$count: $r too short", r.h * 740f >= MIN_PANE_HEIGHT_DP - 0.1f)
            }
            for (i in placed.indices) for (j in i + 1 until placed.size) {
                assertTrue("$count: pane $i overlaps $j", !overlap(placed[i], placed[j]))
            }
        }
    }

    @Test
    fun shortLandscapeManySplitsScrollsGridHorizontallyToPreserveHeight() {
        val layout = arrangePanes(nestedSplits(12), width = 600f, height = 200f)
        assertEquals(12, layout.rects.size)
        assertTrue("expected horizontal expansion", layout.canvasWidthDp > 600f)
        for (r in layout.rects) {
            assertTrue(r.w * layout.canvasWidthDp >= MIN_PANE_WIDTH_DP - 0.1f)
            assertTrue(r.h * 200f >= MIN_PANE_HEIGHT_DP - 0.1f)
        }
    }

    @Test
    fun wideShortViewportDoesNotInvertGridWhenHeightIsNonPositive() {
        val placed = arrangePanes(nestedSplits(4), width = 600f, height = -20f)
        assertEquals(4, placed.rects.size)
        // With positive width and clamped height=1, a wide strip prefers more columns than rows.
        assertTrue(placed.rects.all { it.h == 1f })
    }

    @Test
    fun zoomedViewportBoundsMatchesVisibleWindowOnScrolledCanvas() {
        assertEquals(RectFraction.Full, zoomedViewportBounds(0f, viewportWidthPx = 1000, canvasWidthPx = 1000, gapPx = 6))

        val gap = 6
        val canvas = 2000
        val viewport = 1000
        val bounds = zoomedViewportBounds(scrollPx = 400f, viewportWidthPx = viewport, canvasWidthPx = canvas, gapPx = gap)
        val placedX = (bounds.x * (canvas + gap))
        val placedW = (bounds.w * (canvas + gap)) - gap
        assertEquals(400f, placedX, 0.5f)
        assertEquals(1000f, placedW, 0.5f)
        assertEquals(0f, bounds.y, 1e-4f)
        assertEquals(1f, bounds.h, 1e-4f)
    }

    @Test
    fun scrollTargetToRevealPaneOnlyScrollsWhenClipped() {
        assertEquals(200f, scrollTargetToRevealPane(200f, paneLeftPx = 300f, paneRightPx = 700f, viewportWidthPx = 1000f, maxScrollPx = 1000f), 0.1f)
        assertEquals(400f, scrollTargetToRevealPane(0f, paneLeftPx = 800f, paneRightPx = 1400f, viewportWidthPx = 1000f, maxScrollPx = 1000f), 0.1f)
        assertEquals(100f, scrollTargetToRevealPane(500f, paneLeftPx = 100f, paneRightPx = 600f, viewportWidthPx = 1000f, maxScrollPx = 1000f), 0.1f)
    }

    @Test
    fun horizontalScrollStateClampsAndReportsEdgesForSwipeBack() {
        val state = HorizontalScrollState()
        state.updateBounds(maxScroll = 500f, viewportWidth = 1000f)
        assertFalse(state.canScroll(-1))
        assertTrue(state.canScroll(1))

        assertEquals(200f, state.consumeDelta(200f), 0.01f)
        assertTrue(state.canScroll(-1))
        assertTrue(state.canScroll(1))

        assertEquals(300f, state.consumeDelta(450f), 0.01f)
        assertEquals(500f, state.scrollPx, 0.01f)
        assertFalse(state.canScroll(1))

        assertEquals(-500f, state.consumeDelta(-700f), 0.01f)
        assertEquals(0f, state.scrollPx, 0.01f)
        assertFalse(state.canScroll(-1))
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
