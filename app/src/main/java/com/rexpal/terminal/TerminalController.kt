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
import kotlin.coroutines.coroutineContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal const val FRAME_PACE_MS = 16L
internal const val RESIZE_SETTLE_QUIET_MS = 48L
internal const val RESIZE_HOLD_MAX_MS = 160L
internal const val BLANK_FRAME_HOLD_MS = 180L
internal const val RESIZE_BLANK_HOLD_MS = 900L
internal const val RECENT_RESIZE_WINDOW_MS = 1_000L
internal const val SYNC_OUTPUT_MAX_MS = 250L

internal fun blankHoldDurationMs(nowMs: Long, lastResizeApcMs: Long): Long =
    if (lastResizeApcMs > 0L && nowMs - lastResizeApcMs <= RECENT_RESIZE_WINDOW_MS) {
        RESIZE_BLANK_HOLD_MS
    } else {
        BLANK_FRAME_HOLD_MS
    }

internal fun shouldHoldBlankFrame(
    previousFrame: TerminalFrame?,
    nextFrame: TerminalFrame,
    allowBlank: Boolean,
    nowMs: Long,
    lastResizeApcMs: Long,
    blankHoldDeadlineMs: Long,
): Boolean {
    if (allowBlank || previousFrame == null) return false
    val recentResize = lastResizeApcMs > 0L && nowMs - lastResizeApcMs <= RECENT_RESIZE_WINDOW_MS
    val prevRows = previousFrame.nonBlankRowCount()
    val nextRows = nextFrame.nonBlankRowCount()
    val collapsed = if (recentResize) {
        // Coding agents like agy briefly emit a 0-2 row placeholder before clearing and re-wrapping history.
        prevRows >= 4 && nextRows <= 2
    } else {
        prevRows > 0 && nextRows == 0
    }
    if (!collapsed) return false
    // Start holding when no blank hold is active yet (deadline == 0), or keep holding until the deadline passes.
    return blankHoldDeadlineMs == 0L || nowMs < blankHoldDeadlineMs
}

internal fun computeFrameDelayMs(
    nowMs: Long,
    lastRefreshMs: Long,
    resizeHoldDeadlineMs: Long,
    syncOutputDeadlineMs: Long,
    fromResizeApc: Boolean,
    syncEnded: Boolean,
): Long {
    if (syncEnded) {
        return (FRAME_PACE_MS - (nowMs - lastRefreshMs)).coerceAtLeast(0L)
    }
    if (syncOutputDeadlineMs > nowMs) {
        return (syncOutputDeadlineMs - nowMs).coerceAtLeast(1L)
    }
    if (resizeHoldDeadlineMs > nowMs) {
        val remaining = resizeHoldDeadlineMs - nowMs
        return if (fromResizeApc) remaining else minOf(RESIZE_SETTLE_QUIET_MS, remaining)
    }
    return (FRAME_PACE_MS - (nowMs - lastRefreshMs)).coerceAtLeast(0L)
}

// Tracks DEC private mode 2026 (Synchronized Output: ESC [ ? 2026 h / l) across chunk boundaries.
internal class SyncOutputScanner {
    private enum class State { NORMAL, SAW_ESC, SAW_CSI, IN_DEC_PARAMS }

    private var state = State.NORMAL
    private var currentParam = 0
    private var hasParamDigit = false
    private var saw2026 = false

    var isSyncActive: Boolean = false
        private set

    fun feed(bytes: ByteArray): Boolean {
        var syncEnded = false
        for (b in bytes) {
            val u = b.toInt() and 0xFF
            when (state) {
                State.NORMAL -> if (u == 0x1B) state = State.SAW_ESC
                State.SAW_ESC -> state = when (u) {
                    0x5B -> State.SAW_CSI
                    0x1B -> State.SAW_ESC
                    else -> State.NORMAL
                }
                State.SAW_CSI -> if (u == 0x3F) {
                    currentParam = 0
                    hasParamDigit = false
                    saw2026 = false
                    state = State.IN_DEC_PARAMS
                } else {
                    state = if (u == 0x1B) State.SAW_ESC else State.NORMAL
                }
                State.IN_DEC_PARAMS -> when {
                    u in 0x30..0x39 -> {
                        currentParam = (currentParam * 10 + (u - 0x30)).coerceAtMost(99_999)
                        hasParamDigit = true
                    }
                    u == 0x3B -> {
                        if (hasParamDigit && currentParam == 2026) saw2026 = true
                        currentParam = 0
                        hasParamDigit = false
                    }
                    u == 0x68 || u == 0x6C -> {
                        if (hasParamDigit && currentParam == 2026) saw2026 = true
                        if (saw2026) {
                            val active = (u == 0x68)
                            if (isSyncActive && !active) syncEnded = true
                            isSyncActive = active
                        }
                        state = State.NORMAL
                    }
                    u == 0x1B -> state = State.SAW_ESC
                    else -> state = State.NORMAL
                }
            }
        }
        return syncEnded
    }

    fun clearSync() {
        isSyncActive = false
    }

    fun reset() {
        state = State.NORMAL
        currentParam = 0
        hasParamDigit = false
        saw2026 = false
        isSyncActive = false
    }
}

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
    @Volatile private var lastRefreshMs: Long = 0L
    private val refreshLock = Any()
    private var refreshJob: Job? = null
    private var lastResizeApcMs: Long = 0L
    private var resizeHoldDeadlineMs: Long = 0L
    private var blankHoldDeadlineMs: Long = 0L
    private var syncOutputDeadlineMs: Long = 0L
    private val syncScanner = SyncOutputScanner()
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
            // Don't publish the empty placeholder grid before the first server snapshot arrives.
            if (_frame.value != null) {
                scheduleFrameRefresh()
            }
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
        // Let the server's in-band resize APC resize local Ghostty at the exact PTY byte boundary.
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
                    refreshFrameNow(allowBlank = true)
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
            refreshFrameNow(allowBlank = true)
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
        synchronized(refreshLock) {
            syncScanner.reset()
            lastResizeApcMs = 0L
            resizeHoldDeadlineMs = 0L
            blankHoldDeadlineMs = 0L
            syncOutputDeadlineMs = 0L
            refreshJob?.cancel()
            refreshJob = null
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
                synchronized(refreshLock) {
                    lastResizeApcMs = 0L
                    resizeHoldDeadlineMs = 0L
                    blankHoldDeadlineMs = 0L
                    syncOutputDeadlineMs = 0L
                    refreshJob?.cancel()
                    refreshJob = null
                }
                clearBitmaps()
                refreshFrameNow(allowBlank = true)
            }
        }
    }

    override fun onLiveVtBytes(bytes: ByteArray) {
        val h = handle
        if (h == 0L || closed.get() || bytes.isEmpty()) return
        GhosttyBridge.nativeWriteVt(h, bytes)
        val nowMs = System.nanoTime() / 1_000_000L
        var syncEnded = false
        var shouldReschedule = false
        synchronized(refreshLock) {
            syncEnded = syncScanner.feed(bytes)
            if (syncScanner.isSyncActive) {
                if (syncOutputDeadlineMs <= nowMs) {
                    syncOutputDeadlineMs = nowMs + SYNC_OUTPUT_MAX_MS
                    shouldReschedule = true
                }
            } else if (syncEnded) {
                syncOutputDeadlineMs = 0L
                resizeHoldDeadlineMs = 0L
                shouldReschedule = true
            } else {
                syncOutputDeadlineMs = 0L
                // If a delayed post-resize clear is being held, coalesce the incoming redraw burst into one frame.
                if (blankHoldDeadlineMs > nowMs && lastResizeApcMs > 0L && nowMs - lastResizeApcMs <= RECENT_RESIZE_WINDOW_MS) {
                    if (resizeHoldDeadlineMs <= nowMs) {
                        resizeHoldDeadlineMs = nowMs + RESIZE_HOLD_MAX_MS
                    }
                    shouldReschedule = true
                } else if (resizeHoldDeadlineMs > nowMs) {
                    shouldReschedule = true
                }
            }
        }
        scheduleFrameRefresh(
            fromResizeApc = false,
            syncEnded = syncEnded && !syncScanner.isSyncActive,
            reschedule = shouldReschedule,
        )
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
                val nowMs = System.nanoTime() / 1_000_000L
                val prevFrame = _frame.value
                val dimsChanged = prevFrame != null && (prevFrame.cols != event.cols || prevFrame.rows != event.rows)
                if (dimsChanged) {
                    // Hold the last clean frame briefly so the program's post-SIGWINCH redraw lands in one frame.
                    synchronized(refreshLock) {
                        lastResizeApcMs = nowMs
                        resizeHoldDeadlineMs = nowMs + RESIZE_HOLD_MAX_MS
                    }
                    scheduleFrameRefresh(fromResizeApc = true, syncEnded = false, reschedule = true)
                } else if (prevFrame == null) {
                    refreshFrameNow(allowBlank = true)
                }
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

    private fun scheduleFrameRefresh(
        fromResizeApc: Boolean = false,
        syncEnded: Boolean = false,
        reschedule: Boolean = false,
    ) {
        if (closed.get()) return
        synchronized(refreshLock) {
            if (!reschedule && refreshJob?.isActive == true) return
            refreshJob?.cancel()
            val nowMs = System.nanoTime() / 1_000_000L
            val waitMs = computeFrameDelayMs(
                nowMs = nowMs,
                lastRefreshMs = lastRefreshMs,
                resizeHoldDeadlineMs = resizeHoldDeadlineMs,
                syncOutputDeadlineMs = syncOutputDeadlineMs,
                fromResizeApc = fromResizeApc,
                syncEnded = syncEnded,
            )
            refreshJob = scope.launch {
                if (waitMs > 0L) delay(waitMs)
                val self = coroutineContext[Job]
                synchronized(refreshLock) {
                    if (refreshJob !== self) return@launch
                    val doneMs = System.nanoTime() / 1_000_000L
                    if (doneMs >= resizeHoldDeadlineMs) resizeHoldDeadlineMs = 0L
                    if (syncOutputDeadlineMs > 0L && doneMs >= syncOutputDeadlineMs) {
                        syncOutputDeadlineMs = 0L
                        syncScanner.clearSync()
                    }
                    refreshJob = null
                }
                refreshFrameNow()
            }
        }
    }

    private fun scheduleBlankFallback(waitMs: Long) {
        if (closed.get()) return
        synchronized(refreshLock) {
            if (refreshJob?.isActive == true) return
            refreshJob = scope.launch {
                delay(waitMs)
                val self = coroutineContext[Job]
                synchronized(refreshLock) {
                    if (refreshJob !== self) return@launch
                    blankHoldDeadlineMs = 0L
                    refreshJob = null
                }
                refreshFrameNow(allowBlank = true)
            }
        }
    }

    private fun refreshFrameNow(allowBlank: Boolean = false) {
        val h = handle
        if (h == 0L || closed.get()) return
        val nowMs = System.nanoTime() / 1_000_000L
        mouseTrackingCached = GhosttyBridge.nativeIsMouseTracking(h)
        val raw = GhosttyBridge.nativeReadFrame(h) ?: return
        val parsed = TerminalFrame.parse(raw) ?: return
        var holdWaitMs = 0L
        synchronized(refreshLock) {
            if (shouldHoldBlankFrame(_frame.value, parsed, allowBlank, nowMs, lastResizeApcMs, blankHoldDeadlineMs)) {
                if (blankHoldDeadlineMs == 0L) {
                    blankHoldDeadlineMs = nowMs + blankHoldDurationMs(nowMs, lastResizeApcMs)
                }
                holdWaitMs = (blankHoldDeadlineMs - nowMs).coerceAtLeast(16L)
            } else {
                blankHoldDeadlineMs = 0L
            }
        }
        if (holdWaitMs > 0L) {
            scheduleBlankFallback(holdWaitMs)
            return
        }
        lastRefreshMs = nowMs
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
        synchronized(refreshLock) {
            refreshJob?.cancel()
            refreshJob = null
        }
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
