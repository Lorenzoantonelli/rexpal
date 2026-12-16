package com.rexpal.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSelectionTest {
    @Test
    fun normalizesReversedSingleAndMultiLineSelections() {
        assertEquals(
            TextSelection(2, 4, 2, 10),
            TextSelection(2, 10, 2, 4).normalized(),
        )
        assertEquals(
            TextSelection(1, 8, 4, 2),
            TextSelection(4, 2, 1, 8).normalized(),
        )
    }

    @Test
    fun containsChecksCellsAcrossReversedBounds() {
        val sel = TextSelection(3, 5, 1, 3)
        assertFalse(sel.contains(0, 5))
        assertFalse(sel.contains(1, 2))
        assertTrue(sel.contains(1, 3))
        assertTrue(sel.contains(2, 0))
        assertTrue(sel.contains(3, 5))
        assertFalse(sel.contains(3, 6))
        assertFalse(sel.contains(4, 0))
    }

    @Test
    fun shiftsWithScrollAndClearsWhenOffScreen() {
        val sel = TextSelection(2, 3, 4, 8)
        assertEquals(TextSelection(5, 3, 7, 8), sel.shiftedBy(deltaRows = 3, rowCount = 24))
        assertEquals(TextSelection(0, 0, 1, 8), sel.shiftedBy(deltaRows = -3, rowCount = 24))
        assertEquals(TextSelection(22, 3, 23, Int.MAX_VALUE), sel.shiftedBy(deltaRows = 20, rowCount = 24))
        assertNull(sel.shiftedBy(deltaRows = -5, rowCount = 24))
        assertNull(sel.shiftedBy(deltaRows = 22, rowCount = 24))
    }
}
