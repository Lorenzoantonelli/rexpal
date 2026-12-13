package com.rexpal.terminal

import android.view.KeyEvent

enum class QuickKey {
    ESC,
    TAB,
    UP,
    DOWN,
    LEFT,
    RIGHT,
    HOME,
    END,
    PAGE_UP,
    PAGE_DOWN,
}

object TerminalKeyEncoder {
    fun encodeQuickKey(key: QuickKey, ctrl: Boolean = false, alt: Boolean = false, shift: Boolean = false): String {
        val mod = xtermModifierParam(shift = shift, alt = alt, ctrl = ctrl)
        return when (key) {
            QuickKey.ESC -> "\u001B"
            QuickKey.TAB -> if (shift) "\u001B[Z" else "\t"
            QuickKey.UP -> csiLetter('A', mod)
            QuickKey.DOWN -> csiLetter('B', mod)
            QuickKey.RIGHT -> csiLetter('C', mod)
            QuickKey.LEFT -> csiLetter('D', mod)
            QuickKey.HOME -> csiLetter('H', mod)
            QuickKey.END -> csiLetter('F', mod)
            QuickKey.PAGE_UP -> csiTilde(5, mod)
            QuickKey.PAGE_DOWN -> csiTilde(6, mod)
        }
    }

    fun encodeControlChord(letter: Char): String {
        val upper = letter.uppercaseChar()
        return when {
            upper in 'A'..'Z' -> ((upper.code - 'A'.code + 1).toChar()).toString()
            upper == '[' -> "\u001B"
            upper == '\\' -> "\u001C"
            upper == ']' -> "\u001D"
            upper == '^' || upper == '6' -> "\u001E"
            upper == '_' || upper == '/' -> "\u001F"
            upper == ' ' || upper == '2' -> "\u0000"
            else -> letter.toString()
        }
    }

    fun applyModifiersToText(text: String, ctrl: Boolean, alt: Boolean): String {
        if (!ctrl && !alt) return text
        if (text.length == 1) {
            val ch = text[0]
            val base = if (ctrl) encodeControlChord(ch) else text
            return if (alt) "\u001B$base" else base
        }
        return if (alt) "\u001B$text" else text
    }

    fun encodeAndroidKeyEvent(
        event: KeyEvent,
        stickyCtrl: Boolean = false,
        stickyAlt: Boolean = false,
    ): String? {
        val ctrl = stickyCtrl || event.isCtrlPressed
        val alt = stickyAlt || event.isAltPressed
        val shift = event.isShiftPressed
        val mod = xtermModifierParam(shift = shift, alt = alt, ctrl = ctrl)

        return when (event.keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                when {
                    shift -> "\u001B[13;2u"
                    alt -> "\u001B\r"
                    else -> "\r"
                }
            }
            KeyEvent.KEYCODE_DEL -> if (alt) "\u001B\u007F" else "\u007F"
            KeyEvent.KEYCODE_FORWARD_DEL -> csiTilde(3, mod)
            KeyEvent.KEYCODE_TAB -> if (shift) "\u001B[Z" else "\t"
            KeyEvent.KEYCODE_ESCAPE -> "\u001B"
            KeyEvent.KEYCODE_DPAD_UP -> csiLetter('A', mod)
            KeyEvent.KEYCODE_DPAD_DOWN -> csiLetter('B', mod)
            KeyEvent.KEYCODE_DPAD_RIGHT -> csiLetter('C', mod)
            KeyEvent.KEYCODE_DPAD_LEFT -> csiLetter('D', mod)
            KeyEvent.KEYCODE_MOVE_HOME -> csiLetter('H', mod)
            KeyEvent.KEYCODE_MOVE_END -> csiLetter('F', mod)
            KeyEvent.KEYCODE_PAGE_UP -> csiTilde(5, mod)
            KeyEvent.KEYCODE_PAGE_DOWN -> csiTilde(6, mod)
            KeyEvent.KEYCODE_INSERT -> csiTilde(2, mod)
            else -> {
                val uni = event.getUnicodeChar(event.metaState and (KeyEvent.META_CTRL_MASK or KeyEvent.META_ALT_MASK).inv())
                if (uni > 0) {
                    val ch = uni.toChar()
                    applyModifiersToText(ch.toString(), ctrl = ctrl, alt = alt)
                } else {
                    null
                }
            }
        }
    }

    /** Encodes an SGR (1006) mouse wheel event at 1-based terminal cell coordinates. */
    fun encodeSgrMouseWheel(up: Boolean, colZeroBased: Int, rowZeroBased: Int): String {
        val button = if (up) 64 else 65
        val x = (colZeroBased + 1).coerceAtLeast(1)
        val y = (rowZeroBased + 1).coerceAtLeast(1)
        return "\u001B[<$button;$x;${y}M"
    }

    private fun xtermModifierParam(shift: Boolean, alt: Boolean, ctrl: Boolean): Int {
        var code = 1
        if (shift) code += 1
        if (alt) code += 2
        if (ctrl) code += 4
        return code
    }

    private fun csiLetter(letter: Char, mod: Int): String =
        if (mod == 1) "\u001B[$letter" else "\u001B[1;${mod}$letter"

    private fun csiTilde(num: Int, mod: Int): String =
        if (mod == 1) "\u001B[$num~" else "\u001B[$num;${mod}~"
}
