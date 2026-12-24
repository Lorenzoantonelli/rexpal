package com.rexpal.terminal

import android.graphics.Bitmap
import android.graphics.BitmapFactory

data class KittyPlacement(
    val imageId: Int,
    val viewportCol: Int,
    val viewportRow: Int,
    val offsetX: Int,
    val offsetY: Int,
    val pixelWidth: Int,
    val pixelHeight: Int,
    val srcX: Int,
    val srcY: Int,
    val srcWidth: Int,
    val srcHeight: Int,
)

class TerminalFrame(
    val cols: Int,
    val rows: Int,
    val defaultFg: Int,
    val defaultBg: Int,
    val cursorColor: Int,
    val cursorVisible: Boolean,
    val cursorX: Int,
    val cursorY: Int,
    val cursorStyle: Int,
    val scrollTotal: Int,
    val scrollOffset: Int,
    val scrollLen: Int,
    val cells: IntArray,
    val extraGraphemes: Map<Int, IntArray>,
    val placements: List<KittyPlacement>,
) {
    val isScrolledBack: Boolean
        get() = scrollTotal > scrollLen && (scrollOffset + scrollLen) < scrollTotal

    fun nonBlankRowCount(): Int {
        if (placements.isNotEmpty()) return rows
        var count = 0
        for (r in 0 until rows) {
            val rowStart = r * cols * 4
            val rowEnd = rowStart + cols * 4
            var i = rowStart
            while (i < rowEnd) {
                val cp = cells[i]
                val bg = cells[i + 2]
                if ((cp != 0 && cp != 0x20) || (bg != 0 && bg != defaultBg)) {
                    count++
                    break
                }
                i += 4
            }
        }
        return count
    }

    fun isVisuallyBlank(): Boolean = nonBlankRowCount() == 0

    fun cellCodepoint(row: Int, col: Int): Int = cells[(row * cols + col) * 4]
    fun cellFg(row: Int, col: Int): Int = cells[(row * cols + col) * 4 + 1]
    fun cellBg(row: Int, col: Int): Int = cells[(row * cols + col) * 4 + 2]
    fun cellFlags(row: Int, col: Int): Int = cells[(row * cols + col) * 4 + 3]

    fun extractRowText(row: Int): String {
        if (row !in 0 until rows) return ""
        val sb = StringBuilder(cols)
        for (c in 0 until cols) {
            val idx = row * cols + c
            val flags = cells[idx * 4 + 3]
            if ((flags and FLAG_TAIL) != 0) continue
            val cp = cells[idx * 4]
            if (cp == 0) {
                sb.append(' ')
            } else {
                sb.appendCodePoint(cp)
                extraGraphemes[idx]?.forEach { extra -> sb.appendCodePoint(extra) }
            }
        }
        return sb.toString().trimEnd()
    }

    fun extractRangeText(startRow: Int, startCol: Int, endRow: Int, endCol: Int): String {
        var r0 = startRow
        var c0 = startCol
        var r1 = endRow
        var c1 = endCol
        if (r0 > r1 || (r0 == r1 && c0 > c1)) {
            r0 = endRow; c0 = endCol; r1 = startRow; c1 = startCol
        }
        val sb = StringBuilder()
        for (r in r0.coerceIn(0, rows - 1)..r1.coerceIn(0, rows - 1)) {
            val fromC = if (r == r0) c0.coerceIn(0, cols - 1) else 0
            val toC = if (r == r1) c1.coerceIn(0, cols - 1) else cols - 1
            val line = StringBuilder()
            for (c in fromC..toC) {
                val idx = r * cols + c
                val flags = cells[idx * 4 + 3]
                if ((flags and FLAG_TAIL) != 0) continue
                val cp = cells[idx * 4]
                if (cp == 0) {
                    line.append(' ')
                } else {
                    line.appendCodePoint(cp)
                    extraGraphemes[idx]?.forEach { extra -> line.appendCodePoint(extra) }
                }
            }
            if (r > r0) sb.append('\n')
            sb.append(line.toString().trimEnd())
        }
        return sb.toString()
    }

    companion object {
        const val FLAG_BOLD = 1 shl 0
        const val FLAG_ITALIC = 1 shl 1
        const val FLAG_FAINT = 1 shl 2
        const val FLAG_INVERSE = 1 shl 4
        const val FLAG_INVISIBLE = 1 shl 5
        const val FLAG_STRIKETHROUGH = 1 shl 6
        const val FLAG_OVERLINE = 1 shl 7
        const val UNDERLINE_MASK = 0x7 shl 8
        const val FLAG_WIDE = 1 shl 16
        const val FLAG_TAIL = 1 shl 17
        const val FLAG_HYPERLINK = 1 shl 18

        fun parse(raw: IntArray): TerminalFrame? {
            if (raw.size < 14) return null
            val cols = raw[0]
            val rows = raw[1]
            if (cols <= 0 || rows <= 0) return null
            val cellsLen = cols * rows * 4
            val extraLen = raw[12]
            val placementCount = raw[13]
            if (raw.size < 14 + cellsLen + extraLen + placementCount * 11) return null

            val cells = raw.copyOfRange(14, 14 + cellsLen)
            val extraMap = if (extraLen > 0) {
                val map = HashMap<Int, IntArray>()
                var p = 14 + cellsLen
                val end = p + extraLen
                while (p + 2 <= end) {
                    val cellIndex = raw[p++]
                    val count = raw[p++]
                    if (count > 0 && p + count <= end) {
                        map[cellIndex] = raw.copyOfRange(p, p + count)
                        p += count
                    } else {
                        break
                    }
                }
                map
            } else {
                emptyMap()
            }

            val placements = if (placementCount > 0) {
                var p = 14 + cellsLen + extraLen
                List(placementCount) {
                    val item = KittyPlacement(
                        imageId = raw[p],
                        viewportCol = raw[p + 1],
                        viewportRow = raw[p + 2],
                        offsetX = raw[p + 3],
                        offsetY = raw[p + 4],
                        pixelWidth = raw[p + 5],
                        pixelHeight = raw[p + 6],
                        srcX = raw[p + 7],
                        srcY = raw[p + 8],
                        srcWidth = raw[p + 9],
                        srcHeight = raw[p + 10],
                    )
                    p += 11
                    item
                }
            } else {
                emptyList()
            }

            return TerminalFrame(
                cols = cols,
                rows = rows,
                defaultFg = raw[2],
                defaultBg = raw[3],
                cursorColor = raw[4],
                cursorVisible = raw[5] != 0,
                cursorX = raw[6],
                cursorY = raw[7],
                cursorStyle = raw[8],
                scrollTotal = raw[9],
                scrollOffset = raw[10],
                scrollLen = raw[11],
                cells = cells,
                extraGraphemes = extraMap,
                placements = placements,
            )
        }
    }
}

object GhosttyBridge {
    init {
        System.loadLibrary("rexpal_ghostty")
    }

    @JvmStatic
    external fun nativeCreate(cols: Int, rows: Int): Long

    @JvmStatic
    external fun nativeDestroy(handle: Long)

    @JvmStatic
    external fun nativeDecodeSnapshot(handle: Long, data: ByteArray): Boolean

    @JvmStatic
    external fun nativeWriteVt(handle: Long, data: ByteArray)

    @JvmStatic
    external fun nativeResize(handle: Long, cols: Int, rows: Int, cellW: Int, cellH: Int)

    @JvmStatic
    external fun nativeSetColors(handle: Long, fgRgb: Int, bgRgb: Int, cursorRgb: Int, palette16: IntArray)

    @JvmStatic
    external fun nativeScrollDelta(handle: Long, deltaRows: Int)

    @JvmStatic
    external fun nativeScrollToBottom(handle: Long)

    @JvmStatic
    external fun nativeIsMouseTracking(handle: Long): Boolean

    @JvmStatic
    external fun nativeHyperlinkAt(handle: Long, col: Int, row: Int): String?

    @JvmStatic
    external fun nativeReadKittyImage(handle: Long, imageId: Int): IntArray?

    @JvmStatic
    external fun nativeReadFrame(handle: Long): IntArray?

    /** Invoked from native libghostty-vt when a Kitty PNG image arrives. */
    @JvmStatic
    fun decodePng(bytes: ByteArray): IntArray? {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = false
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        return try {
            val w = bmp.width
            val h = bmp.height
            if (w <= 0 || h <= 0) return null
            val out = IntArray(2 + w * h)
            out[0] = w
            out[1] = h
            bmp.getPixels(out, 2, w, 0, 0, w, h)
            out
        } finally {
            bmp.recycle()
        }
    }

    fun readKittyBitmap(handle: Long, imageId: Int): Bitmap? {
        val raw = nativeReadKittyImage(handle, imageId) ?: return null
        if (raw.size < 2) return null
        val w = raw[0]
        val h = raw[1]
        if (w <= 0 || h <= 0 || raw.size < 2 + w * h) return null
        return Bitmap.createBitmap(raw, 2, w, w, h, Bitmap.Config.ARGB_8888)
    }
}
