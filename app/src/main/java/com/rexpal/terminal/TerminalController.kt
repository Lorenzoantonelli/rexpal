package com.rexpal.terminal

import android.graphics.Bitmap
import com.rexpal.core.RexControlClient
import com.rexpal.core.RexTerminalStream
import com.rexpal.core.StreamState
import com.rexpal.core.TerminalApcEvent
import com.rexpal.core.TerminalStreamSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class TerminalController(
    private val control: RexControlClient,
    val sessionId: String,
    val blockId: String,
    initialPalette: TerminalPalette,
    initialCols: Int = 80,
    initialRows: Int = 24,
) : TerminalStreamSink {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val closed = AtomicBoolean(false)
    private val snapshotBuffer = ByteArrayOutputStream(64 * 1024)
    private val bitmapCache = ConcurrentHashMap<Int, Bitmap>()

    @Volatile private var handle: Long = GhosttyBridge.nativeCreate(initialCols, initialRows)
    @Volatile private var palette: TerminalPalette = initialPalette
    @Volatile private var lastCols: Int = initialCols
    @Volatile private var lastRows: Int = initialRows
    @Volatile private var lastCellW: Int = 0
    @Volatile private var lastCellH: Int = 0
    @Volatile private var resizeJob: Job? = null
    @Volatile private var refreshPending = AtomicBoolean(false)

    private val _frame = MutableStateFlow<TerminalFrame?>(null)
    val frame: StateFlow<TerminalFrame?> = _frame.asStateFlow()

    private val _isOwnedByUs = MutableStateFlow(false)
    val isOwnedByUs: StateFlow<Boolean> = _isOwnedByUs.asStateFlow()

    private val _gridLabel = MutableStateFlow("${initialCols}×${initialRows}")
    val gridLabel: StateFlow<String> = _gridLabel.asStateFlow()

    private val stream = RexTerminalStream(
        control = control,
        sessionId = sessionId,
        blockId = blockId,
        sink = this,
    )
    val streamState: StateFlow<StreamState> = stream.state

    init {
        applyPalette(initialPalette, pushToServer = false)
        scope.launch {
            runCatching { control.attachSession(sessionId) }
            takeOwnership()
            stream.start()
        }
    }

    fun applyPalette(newPalette: TerminalPalette, pushToServer: Boolean = true) {
        palette = newPalette
        val h = handle
        if (h != 0L) {
            GhosttyBridge.nativeSetColors(
                handle = h,
                fgRgb = newPalette.foreground,
                bgRgb = newPalette.background,
                cursorRgb = newPalette.cursor,
                palette16 = newPalette.ansi16,
            )
            scheduleFrameRefresh()
        }
        if (pushToServer && _isOwnedByUs.value) {
            scope.launch {
                runCatching {
                    control.setTerminalTheme(
                        sessionId = sessionId,
                        blockId = blockId,
                        scheme = if (newPalette.isDark) "dark" else "light",
                        backgroundHex = newPalette.hexColor(newPalette.background),
                        foregroundHex = newPalette.hexColor(newPalette.foreground),
                        cursorHex = newPalette.hexColor(newPalette.cursor),
                        paletteHex = newPalette.ansiHexList(),
                    )
                }
            }
        }
    }

    fun takeOwnership() {
        scope.launch {
            runCatching {
                val owner = control.ownBlock(sessionId, blockId, take = true)
                val myId = control.currentServerInfo()?.clientId
                _isOwnedByUs.value = owner == null || owner == myId
                if (lastCols > 0 && lastRows > 0) {
                    control.resizeTerminal(sessionId, blockId, lastCols, lastRows, lastCellW, lastCellH)
                }
                applyPalette(palette, pushToServer = true)
            }
        }
    }

    fun releaseOwnership() {
        scope.launch {
            runCatching {
                control.disownBlock(sessionId, blockId)
                _isOwnedByUs.value = false
            }
        }
    }

    fun sendInput(text: String) {
        if (text.isEmpty() || closed.get()) return
        control.enqueueWrite(sessionId, blockId, text)
    }

    fun sendPaste(text: String) {
        if (text.isEmpty() || closed.get()) return
        scope.launch {
            runCatching { control.sendPaste(sessionId, blockId, text) }
                .onFailure { control.enqueueWrite(sessionId, blockId, text) }
        }
    }

    fun onViewportMeasured(cols: Int, rows: Int, cellWidthPx: Int, cellHeightPx: Int) {
        if (cols < 10 || rows < 4 || closed.get()) return
        val changed = cols != lastCols || rows != lastRows || cellWidthPx != lastCellW || cellHeightPx != lastCellH
        if (!changed) return
        lastCols = cols
        lastRows = rows
        lastCellW = cellWidthPx
        lastCellH = cellHeightPx
        _gridLabel.value = "${cols}×${rows}"

        resizeJob?.cancel()
        resizeJob = scope.launch {
            delay(80)
            if (_isOwnedByUs.value) {
                val h = handle
                if (h != 0L) {
                    GhosttyBridge.nativeResize(h, cols, rows, cellWidthPx, cellHeightPx)
                    scheduleFrameRefresh()
                }
                runCatching {
                    control.resizeTerminal(sessionId, blockId, cols, rows, cellWidthPx, cellHeightPx)
                }
            }
        }
    }

    fun scrollLines(deltaRows: Int) {
        val h = handle
        if (h == 0L || deltaRows == 0) return
        GhosttyBridge.nativeScrollDelta(h, deltaRows)
        refreshFrameNow()
    }

    fun scrollToBottom() {
        val h = handle
        if (h == 0L) return
        GhosttyBridge.nativeScrollToBottom(h)
        refreshFrameNow()
    }

    fun isMouseTracking(): Boolean {
        val h = handle
        return h != 0L && GhosttyBridge.nativeIsMouseTracking(h)
    }

    fun hyperlinkAt(col: Int, row: Int): String? {
        val h = handle
        if (h == 0L) return null
        return GhosttyBridge.nativeHyperlinkAt(h, col, row)
    }

    fun getOrLoadKittyBitmap(imageId: Int): Bitmap? {
        bitmapCache[imageId]?.let { return it }
        val h = handle
        if (h == 0L) return null
        val bmp = GhosttyBridge.readKittyBitmap(h, imageId) ?: return null
        bitmapCache[imageId] = bmp
        return bmp
    }

    override fun onSnapshotReset() {
        synchronized(snapshotBuffer) {
            snapshotBuffer.reset()
        }
        clearBitmaps()
    }

    override fun onSnapshotBytes(bytes: ByteArray, reachedReady: Boolean, reachedFinish: Boolean) {
        if (closed.get()) return
        val payloadToDecode: ByteArray? = synchronized(snapshotBuffer) {
            if (bytes.isNotEmpty()) snapshotBuffer.write(bytes)
            if (reachedFinish || (reachedReady && snapshotBuffer.size() > 256 * 1024)) {
                snapshotBuffer.toByteArray()
            } else {
                null
            }
        }
        if (payloadToDecode != null) {
            val h = handle
            if (h != 0L && GhosttyBridge.nativeDecodeSnapshot(h, payloadToDecode)) {
                if (reachedFinish) {
                    synchronized(snapshotBuffer) { snapshotBuffer.reset() }
                }
                clearBitmaps()
                refreshFrameNow()
            }
        }
    }

    override fun onLiveVtBytes(bytes: ByteArray) {
        val h = handle
        if (h == 0L || closed.get() || bytes.isEmpty()) return
        GhosttyBridge.nativeWriteVt(h, bytes)
        scheduleFrameRefresh()
    }

    override fun onApcEvent(event: TerminalApcEvent) {
        val h = handle
        if (h == 0L || closed.get()) return
        when (event) {
            is TerminalApcEvent.Resize -> {
                val myId = control.currentServerInfo()?.clientId
                if (event.owner != null && myId != null) {
                    _isOwnedByUs.value = event.owner == myId
                }
                GhosttyBridge.nativeResize(
                    h,
                    event.cols,
                    event.rows,
                    event.cellWidthPx.takeIf { it > 0 } ?: lastCellW.takeIf { it > 0 } ?: 16,
                    event.cellHeightPx.takeIf { it > 0 } ?: lastCellH.takeIf { it > 0 } ?: 32,
                )
                _gridLabel.value = "${event.cols}×${event.rows}"
                refreshFrameNow()
            }
            is TerminalApcEvent.Theme -> Unit
            is TerminalApcEvent.ChildExited -> Unit
        }
    }

    private fun scheduleFrameRefresh() {
        if (!refreshPending.compareAndSet(false, true)) return
        scope.launch {
            delay(16) // Coalesce bursty VT writes to ~60fps without dropping the final state
            refreshPending.set(false)
            refreshFrameNow()
        }
    }

    private fun refreshFrameNow() {
        val h = handle
        if (h == 0L || closed.get()) return
        val raw = GhosttyBridge.nativeReadFrame(h) ?: return
        val parsed = TerminalFrame.parse(raw) ?: return
        _frame.value = parsed
    }

    private fun clearBitmaps() {
        val copy = bitmapCache.values.toList()
        bitmapCache.clear()
        for (bmp in copy) {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        resizeJob?.cancel()
        stream.close()
        clearBitmaps()
        val h = handle
        handle = 0L
        if (h != 0L) {
            GhosttyBridge.nativeDestroy(h)
        }
        scope.cancel()
    }
}
