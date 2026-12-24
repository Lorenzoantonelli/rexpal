package com.rexpal.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalHorizontalScrollTest {
    @Test
    fun maxScrollIsZeroWhenGridFitsViewportAndPositiveWhenWider() {
        assertEquals(
            0f,
            maxPaneHorizontalScrollPx(cols = 50, cellWidthPx = 20f, sidePaddingPx = 12f, viewportWidthPx = 1080),
            0.01f,
        )
        assertEquals(
            1344f,
            maxPaneHorizontalScrollPx(cols = 120, cellWidthPx = 20f, sidePaddingPx = 12f, viewportWidthPx = 1080),
            0.01f,
        )
    }

    @Test
    fun paneHorizontalScrollConsumesAndStopsAtEdges() {
        val maxScroll = 400f
        assertFalse(canPaneScrollHorizontally(currentScrollPx = 0f, maxScrollPx = maxScroll, direction = -1))
        assertTrue(canPaneScrollHorizontally(currentScrollPx = 0f, maxScrollPx = maxScroll, direction = 1))

        val (afterRight, consumedRight) = consumePaneHorizontalScroll(0f, maxScroll, deltaPx = 250f)
        assertEquals(250f, afterRight, 0.01f)
        assertEquals(250f, consumedRight, 0.01f)
        assertTrue(canPaneScrollHorizontally(afterRight, maxScroll, direction = -1))

        val (atEnd, consumedEnd) = consumePaneHorizontalScroll(afterRight, maxScroll, deltaPx = 300f)
        assertEquals(400f, atEnd, 0.01f)
        assertEquals(150f, consumedEnd, 0.01f)
        assertFalse(canPaneScrollHorizontally(atEnd, maxScroll, direction = 1))

        val (backToStart, consumedLeft) = consumePaneHorizontalScroll(atEnd, maxScroll, deltaPx = -600f)
        assertEquals(0f, backToStart, 0.01f)
        assertEquals(-400f, consumedLeft, 0.01f)
        assertFalse(canPaneScrollHorizontally(backToStart, maxScroll, direction = -1))
    }
}
