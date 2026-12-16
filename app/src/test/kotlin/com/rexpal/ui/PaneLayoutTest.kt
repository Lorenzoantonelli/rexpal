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
}
