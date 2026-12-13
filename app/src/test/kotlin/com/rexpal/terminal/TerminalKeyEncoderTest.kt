package com.rexpal.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalKeyEncoderTest {
    @Test
    fun encodesQuickKeysAndModifiers() {
        assertEquals("\u001B", TerminalKeyEncoder.encodeQuickKey(QuickKey.ESC))
        assertEquals("\t", TerminalKeyEncoder.encodeQuickKey(QuickKey.TAB))
        assertEquals("\u001B[Z", TerminalKeyEncoder.encodeQuickKey(QuickKey.TAB, shift = true))
        assertEquals("\u001B[A", TerminalKeyEncoder.encodeQuickKey(QuickKey.UP))
        assertEquals("\u001B[1;5C", TerminalKeyEncoder.encodeQuickKey(QuickKey.RIGHT, ctrl = true))
        assertEquals("\u001B[1;3D", TerminalKeyEncoder.encodeQuickKey(QuickKey.LEFT, alt = true))
    }

    @Test
    fun encodesControlChordsAndAltText() {
        assertEquals("\u0003", TerminalKeyEncoder.encodeControlChord('c'))
        assertEquals("\u0004", TerminalKeyEncoder.encodeControlChord('D'))
        assertEquals("\u001A", TerminalKeyEncoder.encodeControlChord('z'))
        assertEquals("\u001Bb", TerminalKeyEncoder.applyModifiersToText("b", ctrl = false, alt = true))
        assertEquals("\u001B\u0003", TerminalKeyEncoder.applyModifiersToText("c", ctrl = true, alt = true))
    }

    @Test
    fun encodesSgrMouseWheel() {
        assertEquals("\u001B[<64;10;5M", TerminalKeyEncoder.encodeSgrMouseWheel(up = true, colZeroBased = 9, rowZeroBased = 4))
        assertEquals("\u001B[<65;1;1M", TerminalKeyEncoder.encodeSgrMouseWheel(up = false, colZeroBased = 0, rowZeroBased = 0))
    }
}
