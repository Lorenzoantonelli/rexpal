package com.rexpal.terminal

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.InputType
import android.util.TypedValue
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.OverScroller
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.rexpal.core.SplitDirection
import com.rexpal.data.CursorShape
import com.rexpal.haptics.RexHaptics
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

data class TextSelection(
    val startRow: Int,
    val startCol: Int,
    val endRow: Int,
    val endCol: Int,
) {
    fun normalized(): TextSelection =
        if (startRow > endRow || (startRow == endRow && startCol > endCol)) {
            TextSelection(endRow, endCol, startRow, startCol)
        } else {
            this
        }

    fun contains(row: Int, col: Int): Boolean {
        val n = normalized()
        if (row < n.startRow || row > n.endRow) return false
        if (row == n.startRow && col < n.startCol) return false
        if (row == n.endRow && col > n.endCol) return false
        return true
    }

    fun shiftedBy(deltaRows: Int, rowCount: Int): TextSelection? {
        if (deltaRows == 0) return this
        if (rowCount <= 0) return null
        val n = normalized()
        val r0 = n.startRow + deltaRows
        val r1 = n.endRow + deltaRows
        if (r1 < 0 || r0 >= rowCount) return null
        return TextSelection(
            startRow = r0.coerceIn(0, rowCount - 1),
            startCol = if (r0 < 0) 0 else n.startCol,
            endRow = r1.coerceIn(0, rowCount - 1),
            endCol = if (r1 >= rowCount) Int.MAX_VALUE else n.endCol,
        )
    }
}

internal fun maxPaneHorizontalScrollPx(
    cols: Int,
    cellWidthPx: Float,
    sidePaddingPx: Float,
    viewportWidthPx: Int,
): Float {
    if (cols <= 0 || viewportWidthPx <= 0 || cellWidthPx <= 0f) return 0f
    return (sidePaddingPx * 2f + cols * cellWidthPx - viewportWidthPx).coerceAtLeast(0f)
}

internal fun canPaneScrollHorizontally(
    currentScrollPx: Float,
    maxScrollPx: Float,
    direction: Int,
): Boolean =
    if (direction > 0) currentScrollPx < maxScrollPx - 0.5f else currentScrollPx > 0.5f

internal fun consumePaneHorizontalScroll(
    currentScrollPx: Float,
    maxScrollPx: Float,
    deltaPx: Float,
): Pair<Float, Float> {
    if (maxScrollPx <= 0.5f || deltaPx == 0f) return currentScrollPx.coerceIn(0f, maxScrollPx.coerceAtLeast(0f)) to 0f
    val clampedCur = currentScrollPx.coerceIn(0f, maxScrollPx)
    val next = (clampedCur + deltaPx).coerceIn(0f, maxScrollPx)
    return next to (next - clampedCur)
}

class TerminalSurfaceView(context: Context) : View(context) {
    private val typefaces = TerminalFontLoader.loadTypefaces(context)

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = typefaces.regular
        hinting = Paint.HINTING_ON
    }
    private val bgPaint = Paint()
    private val decorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val selectionPaint = Paint()
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    private var frame: TerminalFrame? = null
    private var palette: TerminalPalette = TerminalPalettes.resolve(TerminalPalettes.MATCH_APP_ID, appIsDark = true)
    private var cursorShape: CursorShape = CursorShape.BLOCK
    private var fontSizeSp: Float = 13f
    private var cellWidth: Float = 18f
    private var cellHeight: Float = 36f
    private var baselineOffset: Float = 26f
    private var topPaddingPx: Float = 0f
    private var sidePaddingPx: Float = 0f
    private var canBatchAsciiRuns: Boolean = true
    private val drawRunBuf = StringBuilder(128)

    private enum class TwoFingerMode {
        NONE,
        PINCH,
        SPLIT_SWIPE,
    }

    private enum class SingleFingerMode {
        UNDECIDED,
        TERMINAL,
        SWIPE_BACK,
        HORIZONTAL_SCROLL,
    }

    private enum class SelectionDragTarget {
        NONE,
        START,
        END,
    }

    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val minFlingVelocityPx = ViewConfiguration.get(context).scaledMinimumFlingVelocity.toFloat()
    private var selection: TextSelection? = null
    private var selectionDragTarget = SelectionDragTarget.NONE
    private var handleDragOffsetY = 0f
    private var scrollAccumY = 0f
    private var horizontalScrollPx = 0f
    private var lastReportedHorizontalScrollPx = -1f
    private var lastReportedMaxHorizontalScrollPx = -1f
    private var upwardScrollDragPx = 0f
    private var dismissedImeThisGesture = false
    private var wasScrolledBack = false
    private var twoFingerMode = TwoFingerMode.NONE
    private var singleFingerMode = SingleFingerMode.UNDECIDED
    private var hadMultiTouchThisGesture = false
    private var downRawX = 0f
    private var downRawY = 0f
    private var swipeStartRawX = 0f
    private var swipeVelocityTracker: VelocityTracker? = null
    private var lastHorizontalRawX = 0f
    private var horizontalVelocityTracker: VelocityTracker? = null
    private var twoFingerStartX = 0f
    private var twoFingerStartY = 0f
    private var twoFingerStartSpan = 0f
    private var activeSplitPreview: SplitDirection? = null
    private var lastHapticFontStep = 13

    var canZoom: Boolean = false
    var isActivePane: Boolean = true
    var canSwipeBack: Boolean = false
    val cellHeightPx: Float get() = cellHeight
    val contentTopPaddingPx: Float get() = topPaddingPx
    val currentHorizontalScrollPx: Float get() = horizontalScrollPx
    val maxHorizontalScrollPx: Float
        get() = maxPaneHorizontalScrollPx(frame?.cols ?: 0, cellWidth, sidePaddingPx, width)

    private val scroller = OverScroller(context)
    private var lastFlingY = 0
    private val horizontalScroller = OverScroller(context)
    private var lastFlingX = 0
    private var haptics: RexHaptics? = null

    var onSendText: ((String) -> Unit)? = null
    var onGridMeasured: ((cols: Int, rows: Int, cellW: Int, cellH: Int) -> Unit)? = null
    var onScrollLines: ((Int) -> Unit)? = null
    var onScrollWheelMouse: ((up: Boolean, col: Int, row: Int, count: Int) -> Unit)? = null
    var isMouseTrackingProvider: (() -> Boolean)? = null
    var onFontSizeChanged: ((Float) -> Unit)? = null
    var onPaneFocused: (() -> Unit)? = null
    var onDoubleTapZoom: (() -> Unit)? = null
    var onSplitGesturePreview: ((SplitDirection?) -> Unit)? = null
    var onSplitGestureCommit: ((SplitDirection) -> Unit)? = null
    var onLinkLongPressed: ((url: String) -> Unit)? = null
    var onSelectionChanged: ((String?) -> Unit)? = null
    var onTouchInteraction: (() -> Unit)? = null
    var onTapToType: (() -> Boolean)? = null
    var onSwipeBackDrag: ((Float) -> Unit)? = null
    var onSwipeBackEnd: ((Float) -> Unit)? = null
    var onSwipeBackCancel: (() -> Unit)? = null
    var canTabScrollProvider: ((direction: Int) -> Boolean)? = null
    var onTabHorizontalScroll: ((deltaPx: Float) -> Float)? = null
    var onHorizontalFlingStart: ((cancel: () -> Unit) -> Unit)? = null
    var onHorizontalScrollChanged: ((scrollPx: Float, maxScrollPx: Float, viewportWidthPx: Float, fromUser: Boolean) -> Unit)? = null
    var hyperlinkLookup: ((col: Int, row: Int) -> String?)? = null
    var kittyBitmapLookup: ((imageId: Int) -> android.graphics.Bitmap?)? = null
    var modifierConsumer: (() -> Pair<Boolean, Boolean>)? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        sidePaddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 6f, resources.displayMetrics)
        topPaddingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 4f, resources.displayMetrics)
        selectionPaint.color = palette.selectionBg
        handlePaint.color = palette.cursor
        measureFontMetrics()
    }

    fun attachHaptics(rexHaptics: RexHaptics) {
        haptics = rexHaptics
    }

    fun updateStyle(newPalette: TerminalPalette, newFontSizeSp: Float, newCursorShape: CursorShape) {
        var needsMeasure = false
        var changed = false
        if (abs(newFontSizeSp - fontSizeSp) > 0.05f) {
            fontSizeSp = newFontSizeSp.coerceIn(9f, 24f)
            lastHapticFontStep = fontSizeSp.roundToInt()
            measureFontMetrics()
            needsMeasure = true
            changed = true
        }
        if (palette != newPalette) {
            palette = newPalette
            changed = true
        }
        selectionPaint.color = newPalette.selectionBg
        handlePaint.color = newPalette.cursor
        if (cursorShape != newCursorShape) {
            cursorShape = newCursorShape
            changed = true
        }
        if (needsMeasure && width > 0 && height > 0) {
            reportGridSize()
            clampHorizontalScroll()
        }
        if (changed) {
            invalidate()
        }
    }

    fun updateFrame(newFrame: TerminalFrame?) {
        val prevFrame = frame
        frame = newFrame
        clampHorizontalScroll()
        val sel = selection
        if (sel != null) {
            if (newFrame == null || (prevFrame != null && (newFrame.cols != prevFrame.cols || newFrame.rows != prevFrame.rows))) {
                clearSelection()
            } else if (prevFrame != null && prevFrame.scrollOffset != newFrame.scrollOffset) {
                val shifted = sel.shiftedBy(prevFrame.scrollOffset - newFrame.scrollOffset, newFrame.rows)
                if (shifted == null) {
                    clearSelection()
                } else {
                    val maxCol = (newFrame.cols - 1).coerceAtLeast(0)
                    selection = shifted.copy(
                        startCol = shifted.startCol.coerceAtMost(maxCol),
                        endCol = shifted.endCol.coerceAtMost(maxCol),
                    )
                    notifySelectionText()
                }
            }
        }
        val nowScrolled = newFrame?.isScrolledBack == true
        if (wasScrolledBack && !nowScrolled) {
            haptics?.tick()
        }
        wasScrolledBack = nowScrolled
        invalidate()
    }

    fun clearSelection() {
        selectionDragTarget = SelectionDragTarget.NONE
        if (selection != null) {
            selection = null
            onSelectionChanged?.invoke(null)
            invalidate()
        }
    }

    fun showKeyboard() {
        requestFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    fun isKeyboardVisible(): Boolean =
        ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    fun hideKeyboard() {
        clearFocus()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(windowToken, 0)
    }

    override fun onDetachedFromWindow() {
        swipeVelocityTracker?.recycle()
        swipeVelocityTracker = null
        horizontalVelocityTracker?.recycle()
        horizontalVelocityTracker = null
        horizontalScroller.forceFinished(true)
        super.onDetachedFromWindow()
    }

    private fun clampHorizontalScroll(forceNotify: Boolean = false) {
        val maxScroll = maxHorizontalScrollPx
        val clamped = horizontalScrollPx.coerceIn(0f, maxScroll)
        val changed = abs(clamped - horizontalScrollPx) > 0.1f
        horizontalScrollPx = clamped
        if (
            forceNotify ||
            changed ||
            abs(clamped - lastReportedHorizontalScrollPx) > 0.5f ||
            abs(maxScroll - lastReportedMaxHorizontalScrollPx) > 0.5f
        ) {
            lastReportedHorizontalScrollPx = clamped
            lastReportedMaxHorizontalScrollPx = maxScroll
            onHorizontalScrollChanged?.invoke(clamped, maxScroll, width.toFloat(), false)
        }
    }

    private fun measureFontMetrics() {
        val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, fontSizeSp, resources.displayMetrics)
        textPaint.textSize = px
        textPaint.typeface = typefaces.regular
        val measuredM = textPaint.measureText("M")
        canBatchAsciiRuns = measuredM >= 8f
        cellWidth = measuredM.coerceAtLeast(8f)
        val fm = textPaint.fontMetrics
        cellHeight = ceil((fm.descent - fm.ascent + fm.leading).toDouble()).toFloat().coerceAtLeast(14f)
        baselineOffset = -fm.ascent
    }

    private fun reportGridSize() {
        val availW = (width - sidePaddingPx * 2f).coerceAtLeast(cellWidth)
        val availH = (height - topPaddingPx * 2f).coerceAtLeast(cellHeight)
        val cols = floor(availW / cellWidth).toInt().coerceAtLeast(10)
        val rows = floor(availH / cellHeight).toInt().coerceAtLeast(4)
        onGridMeasured?.invoke(cols, rows, cellWidth.roundToInt(), cellHeight.roundToInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            reportGridSize()
            clampHorizontalScroll(forceNotify = true)
        }
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                val str = text?.toString().orEmpty()
                if (str.isNotEmpty()) {
                    val (ctrl, alt) = modifierConsumer?.invoke() ?: (false to false)
                    val encoded = TerminalKeyEncoder.applyModifiersToText(str, ctrl = ctrl, alt = alt)
                    onSendText?.invoke(encoded)
                }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                if (beforeLength > 0) {
                    repeat(beforeLength) { onSendText?.invoke("\u007F") }
                }
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    val (ctrl, alt) = modifierConsumer?.invoke() ?: (false to false)
                    val encoded = TerminalKeyEncoder.encodeAndroidKeyEvent(event, stickyCtrl = ctrl, stickyAlt = alt)
                    if (encoded != null) {
                        onSendText?.invoke(encoded)
                        return true
                    }
                }
                return super.sendKeyEvent(event)
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val (ctrl, alt) = modifierConsumer?.invoke() ?: (false to false)
        val encoded = TerminalKeyEncoder.encodeAndroidKeyEvent(event, stickyCtrl = ctrl, stickyAlt = alt)
        if (encoded != null) {
            onSendText?.invoke(encoded)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (twoFingerMode == TwoFingerMode.SPLIT_SWIPE) return false
                val next = (fontSizeSp * detector.scaleFactor).coerceIn(9f, 24f)
                val step = next.roundToInt()
                if (step != lastHapticFontStep) {
                    lastHapticFontStep = step
                    haptics?.tick()
                }
                fontSizeSp = next
                measureFontMetrics()
                reportGridSize()
                clampHorizontalScroll()
                onFontSizeChanged?.invoke(next)
                invalidate()
                return true
            }
        },
    )

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                if (!scroller.isFinished) scroller.forceFinished(true)
                scrollAccumY = 0f
                upwardScrollDragPx = 0f
                dismissedImeThisGesture = false
                onTouchInteraction?.invoke()
                if (!isActivePane) {
                    haptics?.tick()
                    onPaneFocused?.invoke()
                }
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                if (!canZoom) {
                    if (selection != null) {
                        clearSelection()
                    } else if (onTapToType?.invoke() != true) {
                        showKeyboard()
                    }
                    return true
                }
                return false
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (canZoom) {
                    if (selection != null) {
                        clearSelection()
                    } else if (onTapToType?.invoke() != true) {
                        showKeyboard()
                    }
                    return true
                }
                return false
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!canZoom) return false
                clearSelection()
                haptics?.switchPane()
                onDoubleTapZoom?.invoke()
                return true
            }

            override fun onScroll(
                e1: MotionEvent?,
                e2: MotionEvent,
                distanceX: Float,
                distanceY: Float,
            ): Boolean {
                if (twoFingerMode != TwoFingerMode.NONE || scaleDetector.isInProgress || selectionDragTarget != SelectionDragTarget.NONE) return false
                // Finger dragging down (distanceY < 0) scrolls up into earlier output: dismiss keyboard like chat apps.
                if (distanceY < 0f && abs(distanceY) > abs(distanceX)) {
                    upwardScrollDragPx += -distanceY
                    if (!dismissedImeThisGesture && upwardScrollDragPx >= dp(20f) && isKeyboardVisible()) {
                        dismissedImeThisGesture = true
                        hideKeyboard()
                    }
                }
                consumeScrollPixels(distanceY, e2.x, e2.y)
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float,
            ): Boolean {
                if (twoFingerMode != TwoFingerMode.NONE || scaleDetector.isInProgress || selectionDragTarget != SelectionDragTarget.NONE) return false
                if (abs(velocityY) > abs(velocityX) * 1.2f) {
                    lastFlingY = 0
                    scroller.fling(0, 0, 0, (-velocityY).roundToInt(), 0, 0, -50_000, 50_000)
                    postInvalidateOnAnimation()
                    return true
                }
                return false
            }

            override fun onLongPress(e: MotionEvent) {
                if (twoFingerMode != TwoFingerMode.NONE) return
                val (col, row) = pixelToCell(e.x, e.y)
                haptics?.longPress()
                val link = findLinkAt(col, row)
                if (link != null) {
                    onLinkLongPressed?.invoke(link)
                    return
                }
                selectWordAt(col, row)
                selectionDragTarget = SelectionDragTarget.END
                handleDragOffsetY = 0f
            }
        },
    )

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun setSplitPreview(dir: SplitDirection?) {
        if (activeSplitPreview != dir) {
            if (dir != null) haptics?.tick()
            activeSplitPreview = dir
            onSplitGesturePreview?.invoke(dir)
        }
    }

    private fun addRawMovement(tracker: VelocityTracker, event: MotionEvent) {
        // Track screen-space coordinates so card translation never distorts swipe velocity.
        val copy = MotionEvent.obtain(event)
        copy.setLocation(event.rawX, event.rawY)
        tracker.addMovement(copy)
        copy.recycle()
    }

    private fun cancelActiveSwipeBack() {
        if (singleFingerMode == SingleFingerMode.SWIPE_BACK) {
            singleFingerMode = SingleFingerMode.TERMINAL
            swipeVelocityTracker?.recycle()
            swipeVelocityTracker = null
            onSwipeBackCancel?.invoke()
        }
    }

    private fun cancelActiveHorizontalScroll() {
        if (singleFingerMode == SingleFingerMode.HORIZONTAL_SCROLL) {
            singleFingerMode = SingleFingerMode.TERMINAL
            horizontalVelocityTracker?.recycle()
            horizontalVelocityTracker = null
        }
    }

    private fun canHorizontalScroll(direction: Int): Boolean =
        canPaneScrollHorizontally(horizontalScrollPx, maxHorizontalScrollPx, direction) ||
            (canTabScrollProvider?.invoke(direction) == true)

    private fun consumeHorizontalScrollDelta(deltaPx: Float): Float {
        if (deltaPx == 0f) return 0f
        var remaining = deltaPx
        val maxPane = maxHorizontalScrollPx
        val (nextPane, paneConsumed) = consumePaneHorizontalScroll(horizontalScrollPx, maxPane, remaining)
        if (paneConsumed != 0f) {
            horizontalScrollPx = nextPane
            remaining -= paneConsumed
            lastReportedHorizontalScrollPx = nextPane
            lastReportedMaxHorizontalScrollPx = maxPane
            onHorizontalScrollChanged?.invoke(nextPane, maxPane, width.toFloat(), true)
            invalidate()
        }
        if (remaining != 0f) {
            remaining -= onTabHorizontalScroll?.invoke(remaining) ?: 0f
        }
        return deltaPx - remaining
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // TerminalSurfaceView arbitrates horizontal scroll vs swipe-back; keep ancestor SwipeBackCardHost from stealing drags.
            parent?.requestDisallowInterceptTouchEvent(true)
            if (!horizontalScroller.isFinished) horizontalScroller.forceFinished(true)
            singleFingerMode = SingleFingerMode.UNDECIDED
            hadMultiTouchThisGesture = false
            downRawX = event.rawX
            downRawY = event.rawY
            swipeVelocityTracker?.recycle()
            swipeVelocityTracker = null
            horizontalVelocityTracker?.recycle()
            horizontalVelocityTracker = null

            val hit = hitTestSelectionHandle(event.x, event.y)
            if (hit != SelectionDragTarget.NONE) {
                val norm = selection?.normalized()
                if (norm != null) {
                    selection = norm
                    selectionDragTarget = hit
                    val targetRow = if (hit == SelectionDragTarget.START) norm.startRow else norm.endRow
                    handleDragOffsetY = (topPaddingPx + (targetRow + 0.5f) * cellHeight) - event.y
                    singleFingerMode = SingleFingerMode.TERMINAL
                    haptics?.tick()
                    return true
                }
            }
        }

        if (event.pointerCount >= 2) {
            hadMultiTouchThisGesture = true
            cancelActiveSwipeBack()
            cancelActiveHorizontalScroll()
            singleFingerMode = SingleFingerMode.TERMINAL
            val midX = (event.getX(0) + event.getX(1)) / 2f
            val midY = (event.getY(0) + event.getY(1)) / 2f
            val span = hypot(event.getX(1) - event.getX(0), event.getY(1) - event.getY(0))

            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.pointerCount == 2) {
                        twoFingerMode = TwoFingerMode.NONE
                        twoFingerStartX = midX
                        twoFingerStartY = midY
                        twoFingerStartSpan = span
                        setSplitPreview(null)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = midX - twoFingerStartX
                    val dy = midY - twoFingerStartY
                    val moveDist = hypot(dx, dy)
                    val spanDelta = abs(span - twoFingerStartSpan)

                    if (twoFingerMode == TwoFingerMode.NONE) {
                        if (spanDelta > dp(26f)) {
                            twoFingerMode = TwoFingerMode.PINCH
                        } else if (moveDist > dp(22f) && spanDelta < moveDist * 0.48f) {
                            twoFingerMode = TwoFingerMode.SPLIT_SWIPE
                        }
                    }

                    if (twoFingerMode == TwoFingerMode.SPLIT_SWIPE) {
                        val commitThreshold = dp(56f)
                        val cancelThreshold = dp(36f)
                        val nextPreview = when {
                            dx > commitThreshold && dx > abs(dy) * 1.2f -> SplitDirection.RIGHT
                            dy > commitThreshold && dy > abs(dx) * 1.2f -> SplitDirection.DOWN
                            activeSplitPreview == SplitDirection.RIGHT && dx > cancelThreshold -> SplitDirection.RIGHT
                            activeSplitPreview == SplitDirection.DOWN && dy > cancelThreshold -> SplitDirection.DOWN
                            else -> null
                        }
                        setSplitPreview(nextPreview)
                        return true
                    }
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if (twoFingerMode == TwoFingerMode.SPLIT_SWIPE) {
                        val committed = activeSplitPreview
                        setSplitPreview(null)
                        twoFingerMode = TwoFingerMode.NONE
                        if (committed != null) {
                            haptics?.confirm()
                            onSplitGestureCommit?.invoke(committed)
                        }
                        return true
                    }
                }
            }
            if (twoFingerMode != TwoFingerMode.SPLIT_SWIPE) {
                scaleDetector.onTouchEvent(event)
            }
            return true
        }

        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            if (twoFingerMode != TwoFingerMode.NONE || activeSplitPreview != null) {
                val committed = if (event.actionMasked == MotionEvent.ACTION_UP) activeSplitPreview else null
                setSplitPreview(null)
                twoFingerMode = TwoFingerMode.NONE
                if (committed != null) {
                    haptics?.confirm()
                    onSplitGestureCommit?.invoke(committed)
                }
                return true
            }
        }

        scaleDetector.onTouchEvent(event)

        if (selectionDragTarget != SelectionDragTarget.NONE) {
            singleFingerMode = SingleFingerMode.TERMINAL
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    val (col, row) = pixelToCell(event.x, event.y + handleDragOffsetY)
                    selection?.let { sel ->
                        val next = when (selectionDragTarget) {
                            SelectionDragTarget.START -> sel.copy(startRow = row, startCol = col)
                            SelectionDragTarget.END -> sel.copy(endRow = row, endCol = col)
                            SelectionDragTarget.NONE -> sel
                        }
                        if (next != sel) {
                            selection = next
                            haptics?.tick()
                            notifySelectionText()
                            invalidate()
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    selectionDragTarget = SelectionDragTarget.NONE
                    handleDragOffsetY = 0f
                    val norm = selection?.normalized()
                    val text = if (norm != null && frame != null) {
                        frame!!.extractRangeText(norm.startRow, norm.startCol, norm.endRow, norm.endCol)
                    } else {
                        ""
                    }
                    if (text.isBlank()) {
                        clearSelection()
                    } else {
                        selection = norm
                        notifySelectionText()
                        invalidate()
                    }
                    return true
                }
            }
        }

        if (!hadMultiTouchThisGesture && twoFingerMode == TwoFingerMode.NONE) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    if (singleFingerMode == SingleFingerMode.UNDECIDED) {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (hypot(dx, dy) > touchSlopPx) {
                            val scrollDir = if (dx < 0f) 1 else -1
                            if (abs(dx) > abs(dy) * 1.2f && canHorizontalScroll(scrollDir)) {
                                singleFingerMode = SingleFingerMode.HORIZONTAL_SCROLL
                                lastHorizontalRawX = event.rawX
                                horizontalVelocityTracker = VelocityTracker.obtain().also { addRawMovement(it, event) }
                                val cancelEv = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                                gestureDetector.onTouchEvent(cancelEv)
                                cancelEv.recycle()
                                onTouchInteraction?.invoke()
                                return true
                            } else if (canSwipeBack && dx > 0f && dx > abs(dy) * 1.5f) {
                                singleFingerMode = SingleFingerMode.SWIPE_BACK
                                swipeStartRawX = event.rawX
                                swipeVelocityTracker = VelocityTracker.obtain().also { addRawMovement(it, event) }
                                val cancelEv = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                                gestureDetector.onTouchEvent(cancelEv)
                                cancelEv.recycle()
                                onTouchInteraction?.invoke()
                                onSwipeBackDrag?.invoke(0f)
                                return true
                            } else {
                                singleFingerMode = SingleFingerMode.TERMINAL
                            }
                        }
                    }
                    if (singleFingerMode == SingleFingerMode.HORIZONTAL_SCROLL) {
                        horizontalVelocityTracker?.let { addRawMovement(it, event) }
                        val deltaX = lastHorizontalRawX - event.rawX
                        lastHorizontalRawX = event.rawX
                        consumeHorizontalScrollDelta(deltaX)
                        return true
                    }
                    if (singleFingerMode == SingleFingerMode.SWIPE_BACK) {
                        swipeVelocityTracker?.let { addRawMovement(it, event) }
                        onSwipeBackDrag?.invoke((event.rawX - swipeStartRawX).coerceAtLeast(0f))
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (singleFingerMode == SingleFingerMode.HORIZONTAL_SCROLL) {
                        singleFingerMode = SingleFingerMode.UNDECIDED
                        val tracker = horizontalVelocityTracker
                        horizontalVelocityTracker = null
                        if (event.actionMasked == MotionEvent.ACTION_UP) {
                            tracker?.let {
                                addRawMovement(it, event)
                                it.computeCurrentVelocity(1000)
                            }
                            val vx = tracker?.xVelocity ?: 0f
                            tracker?.recycle()
                            if (abs(vx) >= minFlingVelocityPx) {
                                lastFlingX = 0
                                horizontalScroller.fling(0, 0, (-vx).roundToInt(), 0, -50_000, 50_000, 0, 0)
                                onHorizontalFlingStart?.invoke { horizontalScroller.forceFinished(true) }
                                postInvalidateOnAnimation()
                            }
                        } else {
                            tracker?.recycle()
                        }
                        return true
                    }
                    if (singleFingerMode == SingleFingerMode.SWIPE_BACK) {
                        singleFingerMode = SingleFingerMode.UNDECIDED
                        val tracker = swipeVelocityTracker
                        swipeVelocityTracker = null
                        if (event.actionMasked == MotionEvent.ACTION_UP) {
                            tracker?.let {
                                addRawMovement(it, event)
                                it.computeCurrentVelocity(1000)
                            }
                            val vx = tracker?.xVelocity ?: 0f
                            tracker?.recycle()
                            onSwipeBackEnd?.invoke(vx)
                        } else {
                            tracker?.recycle()
                            onSwipeBackCancel?.invoke()
                        }
                        return true
                    }
                }
            }
        }

        gestureDetector.onTouchEvent(event)
        return true
    }

    override fun computeScroll() {
        var keepAnimating = false
        if (scroller.computeScrollOffset()) {
            val curY = scroller.currY
            val dy = curY - lastFlingY
            lastFlingY = curY
            consumeScrollPixels(dy.toFloat(), width / 2f, height / 2f)
            keepAnimating = true
        }
        if (horizontalScroller.computeScrollOffset()) {
            val curX = horizontalScroller.currX
            val dx = curX - lastFlingX
            lastFlingX = curX
            val consumed = consumeHorizontalScrollDelta(dx.toFloat())
            if (abs(consumed) < 0.1f && dx != 0) {
                horizontalScroller.forceFinished(true)
            } else {
                keepAnimating = true
            }
        }
        if (keepAnimating) {
            postInvalidateOnAnimation()
        }
    }

    private fun consumeScrollPixels(dyPx: Float, x: Float, y: Float) {
        val mouseTracking = isMouseTrackingProvider?.invoke() == true
        scrollAccumY += dyPx
        val steps = (scrollAccumY / cellHeight).toInt()
        if (steps != 0) {
            scrollAccumY -= steps * cellHeight
            if (mouseTracking) {
                val (col, row) = pixelToCell(x, y)
                onScrollWheelMouse?.invoke(steps < 0, col, row, abs(steps).coerceAtMost(5))
            } else {
                onScrollLines?.invoke(steps)
            }
        }
    }

    private fun pixelToCell(x: Float, y: Float): Pair<Int, Int> {
        val f = frame ?: return 0 to 0
        val col = ((x + horizontalScrollPx - sidePaddingPx) / cellWidth).toInt().coerceIn(0, (f.cols - 1).coerceAtLeast(0))
        val row = ((y - topPaddingPx) / cellHeight).toInt().coerceIn(0, (f.rows - 1).coerceAtLeast(0))
        return col to row
    }

    private fun findLinkAt(col: Int, row: Int): String? {
        hyperlinkLookup?.invoke(col, row)?.takeIf { it.isNotBlank() }?.let { return it }
        val f = frame ?: return null
        val line = f.extractRowText(row)
        if (line.isBlank()) return null
        val regex = Regex("""https?://[^\s<>"')\]}]+""")
        for (match in regex.findAll(line)) {
            if (col in match.range) {
                return match.value.trimEnd('.', ',', ';', ':')
            }
        }
        return null
    }

    private fun selectWordAt(col: Int, row: Int) {
        val f = frame ?: return
        val line = f.extractRowText(row)
        if (col !in line.indices || line[col].isWhitespace()) {
            selection = TextSelection(row, col, row, col)
            notifySelectionText()
            invalidate()
            return
        }
        var start = col
        var end = col
        while (start > 0 && !line[start - 1].isWhitespace()) start--
        while (end < line.lastIndex && !line[end + 1].isWhitespace()) end++
        selection = TextSelection(row, start, row, end)
        notifySelectionText()
        invalidate()
    }

    private fun handleKnobCenter(row: Int, col: Int, isEnd: Boolean): Pair<Float, Float> {
        val x = sidePaddingPx + (if (isEnd) col + 1 else col) * cellWidth - horizontalScrollPx
        val knobR = dp(6f)
        val top = topPaddingPx + row * cellHeight
        val bottom = top + cellHeight
        val y = if (bottom + knobR * 2f <= height) bottom + knobR else (top - knobR).coerceAtLeast(knobR)
        return x.coerceIn(knobR, (width - knobR).coerceAtLeast(knobR)) to y
    }

    private fun hitTestSelectionHandle(x: Float, y: Float): SelectionDragTarget {
        val norm = selection?.normalized() ?: return SelectionDragTarget.NONE
        val hitRadius = dp(28f)
        val (sx, sy) = handleKnobCenter(norm.startRow, norm.startCol, isEnd = false)
        val (ex, ey) = handleKnobCenter(norm.endRow, norm.endCol, isEnd = true)
        val startDist = hypot(x - sx, y - sy)
        val endDist = hypot(x - ex, y - ey)
        return when {
            startDist <= hitRadius && startDist <= endDist -> SelectionDragTarget.START
            endDist <= hitRadius -> SelectionDragTarget.END
            else -> SelectionDragTarget.NONE
        }
    }

    private fun notifySelectionText() {
        val sel = selection
        val f = frame
        if (sel == null || f == null) {
            onSelectionChanged?.invoke(null)
            return
        }
        val text = f.extractRangeText(sel.startRow, sel.startCol, sel.endRow, sel.endCol)
        onSelectionChanged?.invoke(text.takeIf { it.isNotBlank() })
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val f = frame
        val canvasBg = f?.defaultBg ?: palette.background
        bgPaint.color = canvasBg
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        if (f == null) return

        val cols = f.cols
        val rows = f.rows
        val sel = selection
        val scrollX = horizontalScrollPx.coerceIn(0f, maxHorizontalScrollPx)
        val firstVisibleCol = floor(((scrollX - sidePaddingPx) / cellWidth).toDouble()).toInt().coerceIn(0, (cols - 1).coerceAtLeast(0))
        val lastVisibleCol = ceil(((scrollX + width - sidePaddingPx) / cellWidth).toDouble()).toInt().coerceIn(firstVisibleCol, (cols - 1).coerceAtLeast(0))
        // Step back one column so wide glyphs straddling the left edge still render cleanly.
        val startCol = (firstVisibleCol - 1).coerceAtLeast(0)
        val endColExclusive = (lastVisibleCol + 1).coerceAtMost(cols)

        canvas.save()
        canvas.translate(-scrollX, 0f)

        // 1. Cell backgrounds & selection highlights (batched per row)
        val normSel = sel?.normalized()
        for (r in 0 until rows) {
            val top = topPaddingPx + r * cellHeight
            val bottom = top + cellHeight
            var bgRunStart = -1
            var bgRunColor = 0
            for (c in startCol until endColExclusive) {
                val bg = f.cellBg(r, c)
                val visibleBg = if (bg != 0 && bg != canvasBg) bg else 0
                if (visibleBg != bgRunColor) {
                    if (bgRunColor != 0 && bgRunStart >= 0) {
                        bgPaint.color = bgRunColor
                        canvas.drawRect(
                            sidePaddingPx + bgRunStart * cellWidth,
                            top,
                            sidePaddingPx + c * cellWidth + 0.5f,
                            bottom + 0.5f,
                            bgPaint,
                        )
                    }
                    bgRunStart = if (visibleBg != 0) c else -1
                    bgRunColor = visibleBg
                }
            }
            if (bgRunColor != 0 && bgRunStart >= 0) {
                bgPaint.color = bgRunColor
                canvas.drawRect(
                    sidePaddingPx + bgRunStart * cellWidth,
                    top,
                    sidePaddingPx + endColExclusive * cellWidth + 0.5f,
                    bottom + 0.5f,
                    bgPaint,
                )
            }
            if (normSel != null && r in normSel.startRow..normSel.endRow) {
                val c0 = (if (r == normSel.startRow) normSel.startCol else 0).coerceIn(0, cols - 1)
                val c1 = (if (r == normSel.endRow) normSel.endCol else cols - 1).coerceIn(c0, cols - 1)
                canvas.drawRect(
                    sidePaddingPx + c0 * cellWidth,
                    top,
                    sidePaddingPx + (c1 + 1) * cellWidth,
                    bottom,
                    selectionPaint,
                )
            }
        }

        // 2. Kitty graphics placements (below/inline with text)
        if (f.placements.isNotEmpty()) {
            val srcRect = Rect()
            val dstRect = RectF()
            for (p in f.placements) {
                val bmp = kittyBitmapLookup?.invoke(p.imageId) ?: continue
                if (bmp.isRecycled) continue
                val sx = p.srcX.coerceIn(0, bmp.width)
                val sy = p.srcY.coerceIn(0, bmp.height)
                val sw = if (p.srcWidth > 0) p.srcWidth else bmp.width - sx
                val sh = if (p.srcHeight > 0) p.srcHeight else bmp.height - sy
                srcRect.set(sx, sy, (sx + sw).coerceAtMost(bmp.width), (sy + sh).coerceAtMost(bmp.height))
                val dx = sidePaddingPx + p.viewportCol * cellWidth + p.offsetX
                val dy = topPaddingPx + p.viewportRow * cellHeight + p.offsetY
                val dw = p.pixelWidth.toFloat().coerceAtLeast(cellWidth)
                val dh = p.pixelHeight.toFloat().coerceAtLeast(cellHeight)
                dstRect.set(dx, dy, dx + dw, dy + dh)
                canvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint)
            }
        }

        // 3. Text glyphs & decorations (batch contiguous same-style ASCII runs per row)
        val sb = drawRunBuf
        fun applyTextStyle(fg: Int, styleKey: Int) {
            textPaint.typeface = when (styleKey and 3) {
                3 -> typefaces.boldItalic
                1 -> typefaces.bold
                2 -> typefaces.italic
                else -> typefaces.regular
            }
            textPaint.color = fg
            textPaint.alpha = if ((styleKey and 4) != 0) 150 else 255
        }
        for (r in 0 until rows) {
            val top = topPaddingPx + r * cellHeight
            val baseline = top + baselineOffset
            var runStartCol = -1
            var runFg = 0
            var runStyleKey = 0
            sb.setLength(0)

            fun flushRun() {
                if (runStartCol < 0) return
                var end = sb.length
                while (end > 0 && sb[end - 1] == ' ') end--
                if (end > 0) {
                    applyTextStyle(runFg, runStyleKey)
                    canvas.drawText(sb, 0, end, sidePaddingPx + runStartCol * cellWidth, baseline, textPaint)
                }
                runStartCol = -1
                sb.setLength(0)
            }

            for (c in startCol until endColExclusive) {
                val idx = r * cols + c
                val flags = f.cells[idx * 4 + 3]
                if ((flags and TerminalFrame.FLAG_TAIL) != 0 || (flags and TerminalFrame.FLAG_INVISIBLE) != 0) {
                    flushRun()
                    continue
                }

                val cp = f.cells[idx * 4]
                val fg = f.cells[idx * 4 + 1]
                val styleKey =
                    (if ((flags and TerminalFrame.FLAG_BOLD) != 0) 1 else 0) or
                    (if ((flags and TerminalFrame.FLAG_ITALIC) != 0) 2 else 0) or
                    (if ((flags and TerminalFrame.FLAG_FAINT) != 0) 4 else 0)
                val underline = (flags and TerminalFrame.UNDERLINE_MASK) != 0 || (flags and TerminalFrame.FLAG_HYPERLINK) != 0
                val strike = (flags and TerminalFrame.FLAG_STRIKETHROUGH) != 0

                if (cp == 0 || cp == 0x20) {
                    if (runStartCol >= 0) sb.append(' ')
                } else if (
                    canBatchAsciiRuns &&
                    cp in 0x21..0x7E &&
                    (flags and TerminalFrame.FLAG_WIDE) == 0 &&
                    !f.extraGraphemes.containsKey(idx)
                ) {
                    if (runStartCol >= 0 && runFg == fg && runStyleKey == styleKey) {
                        sb.append(cp.toChar())
                    } else {
                        flushRun()
                        runStartCol = c
                        runFg = fg
                        runStyleKey = styleKey
                        sb.append(cp.toChar())
                    }
                } else {
                    flushRun()
                    applyTextStyle(fg, styleKey)
                    sb.appendCodePoint(cp)
                    f.extraGraphemes[idx]?.forEach { extra -> sb.appendCodePoint(extra) }
                    canvas.drawText(sb, 0, sb.length, sidePaddingPx + c * cellWidth, baseline, textPaint)
                    sb.setLength(0)
                }

                if (underline || strike) {
                    val left = sidePaddingPx + c * cellWidth
                    val widthCells = if ((flags and TerminalFrame.FLAG_WIDE) != 0) 2 else 1
                    decorPaint.color = fg
                    decorPaint.strokeWidth = (cellHeight * 0.06f).coerceAtLeast(1.5f)
                    if (underline) {
                        decorPaint.alpha = if ((flags and TerminalFrame.FLAG_HYPERLINK) != 0) 170 else 230
                        val uy = top + cellHeight - decorPaint.strokeWidth * 1.5f
                        canvas.drawLine(left, uy, left + cellWidth * widthCells, uy, decorPaint)
                    }
                    if (strike) {
                        decorPaint.alpha = 210
                        val sy = top + cellHeight * 0.52f
                        canvas.drawLine(left, sy, left + cellWidth * widthCells, sy, decorPaint)
                    }
                }
            }
            flushRun()
        }

        // 4. Cursor
        if (f.cursorVisible && !f.isScrolledBack && f.cursorX in 0 until cols && f.cursorY in 0 until rows) {
            val cx = sidePaddingPx + f.cursorX * cellWidth
            val cy = topPaddingPx + f.cursorY * cellHeight
            cursorPaint.color = f.cursorColor
            when (cursorShape) {
                CursorShape.BLOCK -> {
                    cursorPaint.alpha = 185
                    canvas.drawRoundRect(cx, cy + 1f, cx + cellWidth, cy + cellHeight - 1f, 3f, 3f, cursorPaint)
                }
                CursorShape.BAR -> {
                    cursorPaint.alpha = 245
                    val w = (cellWidth * 0.16f).coerceAtLeast(3f)
                    canvas.drawRoundRect(cx, cy + 1f, cx + w, cy + cellHeight - 1f, 2f, 2f, cursorPaint)
                }
                CursorShape.UNDERLINE -> {
                    cursorPaint.alpha = 245
                    val h = (cellHeight * 0.12f).coerceAtLeast(3f)
                    canvas.drawRoundRect(cx, cy + cellHeight - h, cx + cellWidth, cy + cellHeight, 2f, 2f, cursorPaint)
                }
            }
        }
        canvas.restore()

        // 5. Draggable selection handles
        if (sel != null) {
            val norm = sel.normalized()
            val stemW = dp(2f)
            val knobR = dp(6f)
            fun drawHandle(row: Int, col: Int, isEnd: Boolean) {
                val x = sidePaddingPx + (if (isEnd) col + 1 else col) * cellWidth - scrollX
                val top = topPaddingPx + row * cellHeight
                val bottom = top + cellHeight
                if (x in -stemW..(width + stemW)) {
                    canvas.drawRect(x - stemW / 2f, top, x + stemW / 2f, bottom, handlePaint)
                }
                val (cx, cy) = handleKnobCenter(row, col, isEnd)
                canvas.drawCircle(cx, cy, knobR, handlePaint)
            }
            drawHandle(norm.startRow, norm.startCol, isEnd = false)
            drawHandle(norm.endRow, norm.endCol, isEnd = true)
        }
    }
}
