package com.rexpal.terminal

import android.graphics.Bitmap
import com.rexpal.core.ConnectionState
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class TerminalCursorState(
    val cursorY: Int,
    val cursorVisible: Boolean,
    val rows: Int,
    val isScrolledBack: Boolean,
)

class TerminalController(
    private val control: RexControlClient,
    val sessionId: String,
    val blockId: String,
    initialPalette: TerminalPalette,
    initialCols: Int = 80,
    initialRows: Int = 24,
    private val onPaneClosedRemotely: ((sessionId: String, blockId: String) -> Unit)? = null,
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
    @Volatile private var hasMeasuredViewport: Boolean = false
    @Volatile private var initialClaimFinished: Boolean = false
    @Volatile private var resizeJob: Job? = null
    @Volatile private var pendingVerticalResizeOnly: Boolean = false
    @Volatile private var mouseTrackingCached: Boolean = false
    @Volatile private var lastRefreshNs: Long = 0L
    @Volatile private var refreshPending = AtomicBoolean(false)
    private val pendingScrollDelta = AtomicInteger(0)
    private val scrollDrainScheduled = AtomicBoolean(false)

    private val _frame = MutableStateFlow<TerminalFrame?>(null)
    val frame: StateFlow<TerminalFrame?> = _frame.asStateFlow()

    private val _cursorState = MutableStateFlow<TerminalCursorState?>(null)
    val cursorState: StateFlow<TerminalCursorState?> = _cursorState.asStateFlow()

    private val _isScrolledBack = MutableStateFlow(false)
    val isScrolledBack: StateFlow<Boolean> = _isScrolledBack.asStateFlow()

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

    private val remoteCloseNotified = AtomicBoolean(false)

    init {
        applyPalette(initialPalette, pushToServer = false)
        scope.launch {
            streamState.collect { st ->
                if (st is StreamState.PaneClosed && remoteCloseNotified.compareAndSet(false, true)) {
                    onPaneClosedRemotely?.invoke(sessionId, blockId)
                }
            }
        }
        scope.launch {
            // Wait for an in-flight reconnect before attaching so attach does not fail permanently.
            val state = control.connectionState.first {
                it !is ConnectionState.Connecting && it !is ConnectionState.Reconnecting
            }
            if (state is ConnectionState.Connected) {
                runCatching { control.attachSession(sessionId) }
                claimOwnershipSuspend()
                initialClaimFinished = true
            }
            stream.start()
            if (!initialClaimFinished) {
                control.connectionState.first { it is ConnectionState.Connected }
                runCatching { control.attachSession(sessionId) }
                claimOwnershipSuspend()
                initialClaimFinished = true
            }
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
            claimOwnershipSuspend()
        }
    }

    fun reconnectIfNeeded(force: Boolean = false) {
        if (closed.get()) return
        if (force || stream.state.value is StreamState.Error) {
            control.reconnectIfNeeded(probeIfConnected = false)
        }
        stream.reconnect(force = force)
    }

    private suspend fun claimOwnershipSuspend() {
        runCatching {
            val owner = control.ownBlock(sessionId, blockId, take = true)
            val myId = control.currentServerInfo()?.clientId
            val owned = owner == null || myId == null || owner == myId
            _isOwnedByUs.value = owned
            if (owned) {
                if (hasMeasuredViewport && lastCols >= 10 && lastRows >= 4) {
                    pushMeasuredSizeNow()
                }
                applyPalette(palette, pushToServer = true)
            }
        }
    }

    private suspend fun pushMeasuredSizeNow() {
        val cols = lastCols
        val rows = lastRows
        val cw = lastCellW
        val ch = lastCellH
        if (cols < 10 || rows < 4 || closed.get()) return
        val h = handle
        if (h != 0L) {
            GhosttyBridge.nativeResize(h, cols, rows, cw, ch)
            scheduleFrameRefresh()
        }
        runCatching {
            control.resizeTerminal(sessionId, blockId, cols, rows, cw, ch)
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

    fun sendPaste(text: String, submit: Boolean = false) {
        if (text.isEmpty() || closed.get()) return
        scope.launch {
            runCatching { control.sendPaste(sessionId, blockId, text) }
                .onFailure { control.enqueueWrite(sessionId, blockId, text) }
            if (submit) {
                // Brief beat so TUIs finish closing bracketed paste before Enter arrives.
                delay(50L)
                control.enqueueWrite(sessionId, blockId, "\r")
            }
        }
    }

    fun onViewportMeasured(cols: Int, rows: Int, cellWidthPx: Int, cellHeightPx: Int) {
        if (cols < 10 || rows < 4 || closed.get()) return
        val changed = !hasMeasuredViewport || cols != lastCols || rows != lastRows || cellWidthPx != lastCellW || cellHeightPx != lastCellH
        val verticalOnly = hasMeasuredViewport && cols == lastCols && cellWidthPx == lastCellW && cellHeightPx == lastCellH
        hasMeasuredViewport = true
        if (!changed) return
        lastCols = cols
        lastRows = rows
        lastCellW = cellWidthPx
        lastCellH = cellHeightPx
        _gridLabel.value = "${cols}×${rows}"

        pendingVerticalResizeOnly = verticalOnly
        // Wait past Android's IME animation on height-only changes so reflow/SIGWINCH never stalls scrolling.
        scheduleMeasuredResize(if (verticalOnly) 280L else 60L)
    }

    private fun scheduleMeasuredResize(delayMs: Long) {
        resizeJob?.cancel()
        resizeJob = scope.launch {
            delay(delayMs)
            pendingVerticalResizeOnly = false
            if (_isOwnedByUs.value) {
                pushMeasuredSizeNow()
            }
        }
    }

    fun deferVerticalResizeForScroll() {
        if (pendingVerticalResizeOnly && resizeJob?.isActive == true) {
            scheduleMeasuredResize(240L)
        }
    }

    fun scrollLines(deltaRows: Int) {
        if (handle == 0L || deltaRows == 0 || closed.get()) return
        deferVerticalResizeForScroll()
        pendingScrollDelta.addAndGet(deltaRows)
        drainPendingScroll()
    }

    private fun drainPendingScroll() {
        if (!scrollDrainScheduled.compareAndSet(false, true)) return
        scope.launch {
            try {
                while (!closed.get()) {
                    val delta = pendingScrollDelta.getAndSet(0)
                    if (delta == 0) break
                    val h = handle
                    if (h == 0L) break
                    GhosttyBridge.nativeScrollDelta(h, delta)
                    refreshFrameNow()
                }
            } finally {
                scrollDrainScheduled.set(false)
                if (pendingScrollDelta.get() != 0 && !closed.get()) {
                    drainPendingScroll()
                }
            }
        }
    }

    fun scrollToBottom() {
        if (handle == 0L || closed.get()) return
        pendingScrollDelta.set(0)
        scope.launch {
            val h = handle
            if (h == 0L || closed.get()) return@launch
            GhosttyBridge.nativeScrollToBottom(h)
            refreshFrameNow()
        }
    }

    fun isMouseTracking(): Boolean = mouseTrackingCached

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
            // READY completes the visible screen; scrollback follows and can be megabytes.
            if (reachedReady || reachedFinish) {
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
                if (initialClaimFinished && event.owner != null && myId != null) {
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
                if (_isOwnedByUs.value && hasMeasuredViewport && (event.cols != lastCols || event.rows != lastRows)) {
                    scope.launch { pushMeasuredSizeNow() }
                }
            }
            is TerminalApcEvent.Theme -> Unit
            is TerminalApcEvent.ChildExited -> {
                if (remoteCloseNotified.compareAndSet(false, true)) {
                    onPaneClosedRemotely?.invoke(sessionId, blockId)
                }
            }
        }
    }

    private fun scheduleFrameRefresh() {
        if (!refreshPending.compareAndSet(false, true)) return
        scope.launch {
            val elapsedMs = (System.nanoTime() - lastRefreshNs) / 1_000_000L
            val waitMs = (16L - elapsedMs).coerceAtLeast(0L)
            if (waitMs > 0L) delay(waitMs)
            refreshPending.set(false)
            refreshFrameNow()
        }
    }

    private fun refreshFrameNow() {
        val h = handle
        if (h == 0L || closed.get()) return
        lastRefreshNs = System.nanoTime()
        mouseTrackingCached = GhosttyBridge.nativeIsMouseTracking(h)
        val raw = GhosttyBridge.nativeReadFrame(h) ?: return
        val parsed = TerminalFrame.parse(raw) ?: return
        _frame.value = parsed
        _isScrolledBack.value = parsed.isScrolledBack
        _cursorState.value = TerminalCursorState(
            cursorY = parsed.cursorY,
            cursorVisible = parsed.cursorVisible,
            rows = parsed.rows,
            isScrolledBack = parsed.isScrolledBack,
        )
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
