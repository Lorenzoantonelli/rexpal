package com.rexpal.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalResizeGateTest {
    @Test
    fun syncOutputScannerTracksMode2026AcrossChunksAndCompoundSequences() {
        val scanner = SyncOutputScanner()
        assertFalse(scanner.isSyncActive)

        // Split ESC[?2026h across two packets.
        assertFalse(scanner.feed("hello\u001B[?20".encodeToByteArray()))
        assertFalse(scanner.isSyncActive)
        assertFalse(scanner.feed("26h\u001B[2Jredraw".encodeToByteArray()))
        assertTrue(scanner.isSyncActive)

        // Unrelated DEC modes and DECRQM queries must not end sync output.
        assertFalse(scanner.feed("\u001B[?25l\u001B[?2026\$p".encodeToByteArray()))
        assertTrue(scanner.isSyncActive)

        // Compound DEC private mode reset containing 2026 ends sync output.
        assertTrue(scanner.feed("\u001B[?25;2026l".encodeToByteArray()))
        assertFalse(scanner.isSyncActive)

        // Complete begin+end in a single chunk reports syncEnded = true and leaves inactive.
        assertTrue(scanner.feed("\u001B[?2026hframe\u001B[?2026l".encodeToByteArray()))
        assertFalse(scanner.isSyncActive)

        // Back-to-back end+begin leaves sync active for the new frame, and clearSync recovers from stalled programs.
        assertFalse(scanner.feed("\u001B[?2026hf1".encodeToByteArray()))
        assertTrue(scanner.feed("\u001B[?2026l\u001B[?2026hf2".encodeToByteArray()))
        assertTrue(scanner.isSyncActive)
        scanner.clearSync()
        assertFalse(scanner.isSyncActive)
    }

    @Test
    fun computeFrameDelayHoldsAcrossResizeAndFlushesImmediatelyOnSyncEnd() {
        // Normal streaming paces at 16ms.
        assertEquals(
            10L,
            computeFrameDelayMs(
                nowMs = 1006L,
                lastRefreshMs = 1000L,
                resizeHoldDeadlineMs = 0L,
                syncOutputDeadlineMs = 0L,
                fromResizeApc = false,
                syncEnded = false,
            ),
        )

        // Resize APC holds up to RESIZE_HOLD_MAX_MS instead of painting immediately.
        assertEquals(
            RESIZE_HOLD_MAX_MS,
            computeFrameDelayMs(
                nowMs = 1000L,
                lastRefreshMs = 900L,
                resizeHoldDeadlineMs = 1000L + RESIZE_HOLD_MAX_MS,
                syncOutputDeadlineMs = 0L,
                fromResizeApc = true,
                syncEnded = false,
            ),
        )

        // Non-2026 post-resize VT burst coalesces with RESIZE_SETTLE_QUIET_MS, capped at deadline.
        assertEquals(
            RESIZE_SETTLE_QUIET_MS,
            computeFrameDelayMs(
                nowMs = 1015L,
                lastRefreshMs = 900L,
                resizeHoldDeadlineMs = 1100L,
                syncOutputDeadlineMs = 0L,
                fromResizeApc = false,
                syncEnded = false,
            ),
        )
        assertEquals(
            10L,
            computeFrameDelayMs(
                nowMs = 1150L,
                lastRefreshMs = 900L,
                resizeHoldDeadlineMs = 1160L,
                syncOutputDeadlineMs = 0L,
                fromResizeApc = false,
                syncEnded = false,
            ),
        )

        // Active DEC 2026 sync output holds until sync deadline.
        assertEquals(
            SYNC_OUTPUT_MAX_MS,
            computeFrameDelayMs(
                nowMs = 1020L,
                lastRefreshMs = 900L,
                resizeHoldDeadlineMs = 1160L,
                syncOutputDeadlineMs = 1020L + SYNC_OUTPUT_MAX_MS,
                fromResizeApc = false,
                syncEnded = false,
            ),
        )

        // Ending DEC 2026 sync output flushes immediately (0ms when past 16ms pace).
        assertEquals(
            0L,
            computeFrameDelayMs(
                nowMs = 1030L,
                lastRefreshMs = 900L,
                resizeHoldDeadlineMs = 1160L,
                syncOutputDeadlineMs = 0L,
                fromResizeApc = false,
                syncEnded = true,
            ),
        )
    }

    @Test
    fun holdsBlankAndCollapsedResizeFramesUntilFullRedrawArrives() {
        fun frameWithRows(populatedRows: Int, bg: Int = 0): TerminalFrame {
            val rows = 6
            val cols = 2
            val cells = IntArray(rows * cols * 4)
            for (r in 0 until populatedRows) {
                val base = r * cols * 4
                cells[base] = 'A'.code
                cells[base + 2] = bg
            }
            if (populatedRows == 0 && bg != 0) {
                cells[0] = 0x20
                cells[2] = bg
            }
            return TerminalFrame(
                cols = cols,
                rows = rows,
                defaultFg = 0xFFFFFFFF.toInt(),
                defaultBg = 0xFF000000.toInt(),
                cursorColor = 0xFFFFFFFF.toInt(),
                cursorVisible = true,
                cursorX = 0,
                cursorY = 0,
                cursorStyle = 0,
                scrollTotal = rows,
                scrollOffset = 0,
                scrollLen = rows,
                cells = cells,
                extraGraphemes = emptyMap(),
                placements = emptyList(),
            )
        }

        val fullScreen = frameWithRows(5)
        val oneRowPlaceholder = frameWithRows(1)
        val blank = frameWithRows(0)
        val tintedBlank = frameWithRows(0, bg = 0xFF112233.toInt())

        assertEquals(5, fullScreen.nonBlankRowCount())
        assertEquals(1, oneRowPlaceholder.nonBlankRowCount())
        assertTrue(blank.isVisuallyBlank())
        assertFalse(tintedBlank.isVisuallyBlank())

        // Right after a resize, both 0-row blank clears and 1-row placeholders (like agy's pre-redraw frame) are held.
        assertTrue(shouldHoldBlankFrame(fullScreen, oneRowPlaceholder, allowBlank = false, nowMs = 1020L, lastResizeApcMs = 1000L, blankHoldDeadlineMs = 0L))
        assertTrue(shouldHoldBlankFrame(fullScreen, blank, allowBlank = false, nowMs = 1220L, lastResizeApcMs = 1000L, blankHoldDeadlineMs = 0L))
        assertEquals(RESIZE_BLANK_HOLD_MS, blankHoldDurationMs(nowMs = 1220L, lastResizeApcMs = 1000L))
        assertEquals(BLANK_FRAME_HOLD_MS, blankHoldDurationMs(nowMs = 3000L, lastResizeApcMs = 1000L))

        // Outside a recent resize, a 1-row shell is allowed while a 0-row clear is briefly held.
        assertFalse(shouldHoldBlankFrame(fullScreen, oneRowPlaceholder, allowBlank = false, nowMs = 3000L, lastResizeApcMs = 1000L, blankHoldDeadlineMs = 0L))
        assertTrue(shouldHoldBlankFrame(fullScreen, blank, allowBlank = false, nowMs = 3000L, lastResizeApcMs = 1000L, blankHoldDeadlineMs = 0L))

        // Full redraw publishes immediately, and deadline / allowBlank still release a genuinely blank frame.
        assertFalse(shouldHoldBlankFrame(fullScreen, fullScreen, allowBlank = false, nowMs = 1300L, lastResizeApcMs = 1000L, blankHoldDeadlineMs = 1920L))
        assertFalse(shouldHoldBlankFrame(fullScreen, blank, allowBlank = false, nowMs = 1920L, lastResizeApcMs = 1000L, blankHoldDeadlineMs = 1920L))
        assertFalse(shouldHoldBlankFrame(fullScreen, blank, allowBlank = true, nowMs = 1300L, lastResizeApcMs = 1000L, blankHoldDeadlineMs = 1920L))
    }
}
