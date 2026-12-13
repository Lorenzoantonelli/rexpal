package com.rexpal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.rexpal.core.PaneInfo
import com.rexpal.core.ProgramActivity
import com.rexpal.core.SessionInfo
import com.rexpal.core.SplitDirection
import com.rexpal.core.StreamState
import com.rexpal.core.WindowInfo
import com.rexpal.data.CursorShape
import com.rexpal.haptics.LocalRexHaptics
import com.rexpal.terminal.QuickKey
import com.rexpal.terminal.TerminalController
import com.rexpal.terminal.TerminalKeyEncoder
import com.rexpal.terminal.TerminalPalette
import com.rexpal.terminal.TerminalSurfaceView
import com.rexpal.ui.theme.LocalMonoFontFamily
import com.rexpal.ui.theme.LocalRexStatusColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

private enum class ModifierState {
    OFF,
    ONE_SHOT,
    LOCKED,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalWorkspaceScreen(
    controller: TerminalController,
    session: SessionInfo?,
    window: WindowInfo?,
    activeBlockId: String,
    palette: TerminalPalette,
    fontSizeSp: Float,
    cursorShape: CursorShape,
    uploadProgress: UploadProgress?,
    showBackButton: Boolean,
    enablePredictiveBack: Boolean,
    onBack: () -> Unit,
    onSelectPane: (windowId: String, blockId: String) -> Unit,
    onSwipePane: (delta: Int) -> Boolean,
    onCreateWindow: () -> Unit,
    onCloseWindow: (windowId: String) -> Unit,
    onSplitPane: (SplitDirection) -> Unit,
    onClosePane: (blockId: String) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onUploadUri: (Uri) -> Unit,
    onCopiedToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val haptics = LocalRexHaptics.current
    val statusColors = LocalRexStatusColors.current
    val mono = LocalMonoFontFamily.current

    val frame by controller.frame.collectAsState()
    val streamState by controller.streamState.collectAsState()
    val isOwned by controller.isOwnedByUs.collectAsState()
    val gridLabel by controller.gridLabel.collectAsState()

    var ctrlState by remember { mutableStateOf(ModifierState.OFF) }
    var altState by remember { mutableStateOf(ModifierState.OFF) }
    var showCtrlChords by remember { mutableStateOf(false) }
    var showWorkspaceSheet by remember { mutableStateOf(false) }
    var longPressedUrl by remember { mutableStateOf<String?>(null) }
    var selectedText by remember { mutableStateOf<String?>(null) }
    var surfaceRef by remember { mutableStateOf<TerminalSurfaceView?>(null) }

    // Transient overlays: font zoom HUD & split layout mini-map
    var showZoomHud by remember { mutableStateOf(false) }
    var showMiniMap by remember { mutableStateOf(false) }

    // Predictive back gesture state (continuous scale & edge shift)
    var backProgress by remember { mutableFloatStateOf(0f) }
    var backFromLeft by remember { mutableStateOf(true) }

    if (enablePredictiveBack) {
        PredictiveBackHandler(enabled = true) { progressFlow: Flow<BackEventCompat> ->
            try {
                progressFlow.collect { ev ->
                    backProgress = ev.progress
                    backFromLeft = ev.swipeEdge == BackEventCompat.EDGE_LEFT
                }
                haptics.confirm()
                backProgress = 0f
                onBack()
            } catch (_: CancellationException) {
                backProgress = 0f
            }
        }
    }

    LaunchedEffect(activeBlockId) {
        if ((window?.panes?.size ?: 0) > 1) {
            showMiniMap = true
            delay(1_400)
            showMiniMap = false
        }
    }

    LaunchedEffect(fontSizeSp) {
        if (showZoomHud) {
            delay(1_200)
            showZoomHud = false
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            haptics.confirm()
            onUploadUri(uri)
        }
    }

    val hardwareKeyboardPresent = config.keyboard == Configuration.KEYBOARD_QWERTY &&
        config.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO

    val terminalBg = Color(palette.background)
    val terminalFg = Color(palette.foreground)
    val chromeSurface = if (palette.isDark) {
        Color(0xFF171B22)
    } else {
        Color(0xFFEEF1F6)
    }
    val chromeOnSurface = if (palette.isDark) Color(0xFFE6ECF5) else Color(0xFF141922)
    val chromeMuted = if (palette.isDark) Color(0xFF9AA6B8) else Color(0xFF525E70)

    val panes = window?.panes.orEmpty()
    val activePane = panes.firstOrNull { it.blockId == activeBlockId }

    fun consumeModifiers(): Pair<Boolean, Boolean> {
        val c = ctrlState != ModifierState.OFF
        val a = altState != ModifierState.OFF
        if (ctrlState == ModifierState.ONE_SHOT) ctrlState = ModifierState.OFF
        if (altState == ModifierState.ONE_SHOT) altState = ModifierState.OFF
        return c to a
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = backProgress.coerceIn(0f, 1f)
                val scale = 1f - (p * 0.08f)
                scaleX = scale
                scaleY = scale
                translationX = (if (backFromLeft) 1f else -1f) * p * 56.dp.toPx()
                shape = RoundedCornerShape((p * 28f).dp)
                clip = p > 0.005f
            }
            .background(terminalBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact top workspace header — pull down or tap pill for tabs & split actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(chromeSurface)
                    .pointerInput(Unit) {
                        var dragY = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dragY = 0f },
                            onVerticalDrag = { _, dy ->
                                dragY += dy
                                if (dragY > 44f) {
                                    dragY = 0f
                                    haptics.switchPane()
                                    showWorkspaceSheet = true
                                }
                            },
                        )
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onBack()
                        },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Hub",
                            tint = chromeOnSurface,
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }

                // Tappable context pill (session / window title)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = terminalBg.copy(alpha = 0.65f),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tap()
                            showWorkspaceSheet = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val dotColor = when (streamState) {
                            StreamState.Live -> statusColors.live
                            StreamState.Connecting, StreamState.LoadingSnapshot, is StreamState.Reconnecting -> statusColors.waiting
                            StreamState.PaneClosed, is StreamState.Error, StreamState.Idle -> statusColors.offline
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activePane?.displayTitle ?: window?.displayTitle ?: "Terminal",
                                style = MaterialTheme.typography.labelLarge,
                                color = chromeOnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = buildString {
                                session?.displayTitle?.let { append(it) }
                                if ((session?.windows?.size ?: 0) > 1) {
                                    if (isNotEmpty()) append(" · ")
                                    val idx = session?.windows?.indexOfFirst { it.windowId == window?.windowId } ?: 0
                                    append("Tab ${idx + 1}/${session?.windows?.size}")
                                }
                            }
                            if (sub.isNotEmpty()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = chromeMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Tabs and actions",
                            tint = chromeMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))

                // PTY Ownership pill (tap to Release or Take over)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isOwned) statusColors.liveContainer else statusColors.waitingContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            haptics.confirm()
                            if (isOwned) controller.releaseOwnership() else controller.takeOwnership()
                        },
                ) {
                    Text(
                        text = if (isOwned) "Phone" else "Desk",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOwned) statusColors.live else statusColors.waiting,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }

                IconButton(
                    onClick = {
                        haptics.tap()
                        filePicker.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "Upload file or image",
                        tint = chromeOnSurface,
                    )
                }
            }

            if (uploadProgress != null) {
                LinearProgressIndicator(
                    progress = { uploadProgress.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            }

            // Main terminal canvas area + subtle overlays
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .background(terminalBg),
            ) {
                AndroidView(
                    factory = { ctx ->
                        TerminalSurfaceView(ctx).also { view ->
                            surfaceRef = view
                            view.attachHaptics(haptics)
                            view.updateStyle(palette, fontSizeSp, cursorShape)
                            view.onSendText = { controller.sendInput(it) }
                            view.onGridMeasured = { c, r, cw, ch -> controller.onViewportMeasured(c, r, cw, ch) }
                            view.onScrollLines = { delta -> controller.scrollLines(delta) }
                            view.isMouseTrackingProvider = { controller.isMouseTracking() }
                            view.onScrollWheelMouse = { up, col, row ->
                                controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row))
                            }
                            view.onFontSizeChanged = { next ->
                                showZoomHud = true
                                onFontSizeChange(next)
                            }
                            view.onSwipePane = { delta ->
                                if (onSwipePane(delta)) {
                                    showMiniMap = true
                                }
                            }
                            view.onLinkLongPressed = { url -> longPressedUrl = url }
                            view.onSelectionChanged = { txt -> selectedText = txt }
                            view.hyperlinkLookup = { col, row -> controller.hyperlinkAt(col, row) }
                            view.kittyBitmapLookup = { id -> controller.getOrLoadKittyBitmap(id) }
                            view.modifierConsumer = { consumeModifiers() }
                        }
                    },
                    update = { view ->
                        surfaceRef = view
                        view.attachHaptics(haptics)
                        view.updateStyle(palette, fontSizeSp, cursorShape)
                        view.updateFrame(frame)
                        view.onSendText = { controller.sendInput(it) }
                        view.onGridMeasured = { c, r, cw, ch -> controller.onViewportMeasured(c, r, cw, ch) }
                        view.onScrollLines = { delta -> controller.scrollLines(delta) }
                        view.isMouseTrackingProvider = { controller.isMouseTracking() }
                        view.onScrollWheelMouse = { up, col, row ->
                            controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row))
                        }
                        view.onSwipePane = { delta ->
                            if (onSwipePane(delta)) {
                                showMiniMap = true
                            }
                        }
                        view.hyperlinkLookup = { col, row -> controller.hyperlinkAt(col, row) }
                        view.kittyBitmapLookup = { id -> controller.getOrLoadKittyBitmap(id) }
                        view.modifierConsumer = { consumeModifiers() }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Connection / stream state banner if reconnecting or closed
                val statusBanner = when (val st = streamState) {
                    StreamState.Connecting -> "Opening terminal stream…"
                    StreamState.LoadingSnapshot -> "Restoring Ghostty snapshot…"
                    is StreamState.Reconnecting -> "Reconnecting stream (${st.attempt})…"
                    StreamState.PaneClosed -> "This pane has closed."
                    is StreamState.Error -> st.message
                    StreamState.Live, StreamState.Idle -> null
                }
                if (statusBanner != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = chromeSurface.copy(alpha = 0.92f),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp),
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.labelMedium,
                            color = chromeOnSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }

                // Pinch-to-zoom live HUD
                androidx.compose.animation.AnimatedVisibility(
                    visible = showZoomHud,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = chromeSurface.copy(alpha = 0.94f),
                    ) {
                        Text(
                            text = "${fontSizeSp.roundToInt()}sp · $gridLabel",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                            color = chromeOnSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }

                // Proportional Split Layout Mini-Map on pane switch
                androidx.compose.animation.AnimatedVisibility(
                    visible = showMiniMap && panes.size > 1,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                ) {
                    PaneLayoutMiniMap(
                        panes = panes,
                        activeBlockId = activeBlockId,
                        accent = MaterialTheme.colorScheme.primary,
                        bg = chromeSurface.copy(alpha = 0.9f),
                        border = chromeMuted.copy(alpha = 0.55f),
                    )
                }

                // Text selection floating copy bar
                androidx.compose.animation.AnimatedVisibility(
                    visible = selectedText != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shadowElevation = 4.dp,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            TextButton(
                                onClick = {
                                    val txt = selectedText.orEmpty()
                                    if (txt.isNotEmpty()) {
                                        copyToClipboard(context, txt)
                                        haptics.confirm()
                                        onCopiedToast("Copied selection")
                                    }
                                    surfaceRef?.clearSelection()
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy")
                            }
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    surfaceRef?.clearSelection()
                                },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selection", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Scrollback "Jump to live" pill
                androidx.compose.animation.AnimatedVisibility(
                    visible = frame?.isScrolledBack == true,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            haptics.confirm()
                            controller.scrollToBottom()
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Live")
                    }
                }
            }

            // Gesture-swipeable split pane strip (visible only when window has multiple panes)
            if (panes.size > 1 && window != null) {
                SplitPaneBar(
                    panes = panes,
                    activeBlockId = activeBlockId,
                    bg = chromeSurface,
                    fg = chromeOnSurface,
                    muted = chromeMuted,
                    onSelect = { blockId ->
                        haptics.switchPane()
                        onSelectPane(window.windowId, blockId)
                        showMiniMap = true
                    },
                    onSwipeDelta = { delta ->
                        if (onSwipePane(delta)) {
                            haptics.switchPane()
                            showMiniMap = true
                        }
                    },
                    onQuickSplit = {
                        haptics.tap()
                        onSplitPane(SplitDirection.RIGHT)
                    },
                )
            }

            // Ctrl quick-chord strip (shown on long-press of Ctrl)
            AnimatedVisibility(visible = showCtrlChords && !hardwareKeyboardPresent) {
                CtrlChordRow(
                    bg = chromeSurface,
                    fg = chromeOnSurface,
                    mono = mono,
                    onChord = { ch ->
                        haptics.confirm()
                        controller.sendInput(TerminalKeyEncoder.encodeControlChord(ch))
                        showCtrlChords = false
                        ctrlState = ModifierState.OFF
                    },
                    onDismiss = { showCtrlChords = false },
                )
            }

            // IME-docked tactile quick-key bar (hidden automatically when a hardware keyboard is attached)
            if (!hardwareKeyboardPresent) {
                QuickKeyBar(
                    bg = chromeSurface,
                    fg = chromeOnSurface,
                    ctrlState = ctrlState,
                    altState = altState,
                    mono = mono,
                    onQuickKey = { key ->
                        haptics.tap()
                        val (c, a) = consumeModifiers()
                        controller.sendInput(TerminalKeyEncoder.encodeQuickKey(key, ctrl = c, alt = a))
                    },
                    onLiteral = { literal ->
                        haptics.tap()
                        val (c, a) = consumeModifiers()
                        controller.sendInput(TerminalKeyEncoder.applyModifiersToText(literal, ctrl = c, alt = a))
                    },
                    onToggleCtrl = { lock ->
                        haptics.tick()
                        ctrlState = when {
                            lock -> ModifierState.LOCKED
                            ctrlState == ModifierState.OFF -> ModifierState.ONE_SHOT
                            else -> ModifierState.OFF
                        }
                    },
                    onLongPressCtrl = {
                        haptics.longPress()
                        showCtrlChords = !showCtrlChords
                    },
                    onToggleAlt = { lock ->
                        haptics.tick()
                        altState = when {
                            lock -> ModifierState.LOCKED
                            altState == ModifierState.OFF -> ModifierState.ONE_SHOT
                            else -> ModifierState.OFF
                        }
                    },
                    onPaste = {
                        val pasted = readClipboardText(context)
                        if (!pasted.isNullOrEmpty()) {
                            haptics.confirm()
                            controller.sendPaste(pasted)
                        } else {
                            haptics.reject()
                        }
                    },
                )
            }
        }
    }

    // Tabs & Split Actions BottomSheet
    if (showWorkspaceSheet && session != null) {
        WorkspaceActionSheet(
            session = session,
            activeWindowId = window?.windowId,
            activeBlockId = activeBlockId,
            isOwned = isOwned,
            mono = mono,
            onDismiss = { showWorkspaceSheet = false },
            onSelectWindow = { win ->
                val pane = win.primaryPane
                if (pane != null) {
                    haptics.tap()
                    onSelectPane(win.windowId, pane.blockId)
                    showWorkspaceSheet = false
                }
            },
            onCreateWindow = {
                haptics.confirm()
                showWorkspaceSheet = false
                onCreateWindow()
            },
            onCloseWindow = { winId ->
                haptics.confirm()
                onCloseWindow(winId)
            },
            onSplit = { dir ->
                haptics.confirm()
                showWorkspaceSheet = false
                onSplitPane(dir)
            },
            onCloseActivePane = {
                haptics.confirm()
                showWorkspaceSheet = false
                onClosePane(activeBlockId)
            },
            onToggleOwnership = {
                haptics.confirm()
                if (isOwned) controller.releaseOwnership() else controller.takeOwnership()
                showWorkspaceSheet = false
            },
            onUpload = {
                haptics.tap()
                showWorkspaceSheet = false
                filePicker.launch(arrayOf("*/*"))
            },
        )
    }

    // Long-pressed hyperlink BottomSheet
    longPressedUrl?.let { url ->
        ModalBottomSheet(onDismissRequest = { longPressedUrl = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = url,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = mono),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                            longPressedUrl = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open")
                    }
                    FilledTonalButton(
                        onClick = {
                            copyToClipboard(context, url)
                            haptics.confirm()
                            onCopiedToast("Link copied")
                            longPressedUrl = null
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, url)
                            }
                            runCatching { context.startActivity(Intent.createChooser(share, "Share link")) }
                            longPressedUrl = null
                        },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share link")
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneLayoutMiniMap(
    panes: List<PaneInfo>,
    activeBlockId: String,
    accent: Color,
    bg: Color,
    border: Color,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        shadowElevation = 4.dp,
    ) {
        Canvas(
            modifier = Modifier
                .padding(8.dp)
                .size(width = 68.dp, height = 46.dp),
        ) {
            val gap = 2.dp.toPx()
            for (pane in panes) {
                val r = pane.rect
                val x = r.x * size.width + gap / 2f
                val y = r.y * size.height + gap / 2f
                val w = (r.w * size.width - gap).coerceAtLeast(4f)
                val h = (r.h * size.height - gap).coerceAtLeast(4f)
                val isCurrent = pane.blockId == activeBlockId
                drawRoundRect(
                    color = if (isCurrent) accent else border.copy(alpha = 0.25f),
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun SplitPaneBar(
    panes: List<PaneInfo>,
    activeBlockId: String,
    bg: Color,
    fg: Color,
    muted: Color,
    onSelect: (String) -> Unit,
    onSwipeDelta: (Int) -> Unit,
    onQuickSplit: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .pointerInput(panes) {
                var accumX = 0f
                detectHorizontalDragGestures(
                    onDragStart = { accumX = 0f },
                    onHorizontalDrag = { _, dx ->
                        accumX += dx
                        if (accumX > 64f) {
                            accumX = 0f
                            onSwipeDelta(-1)
                        } else if (accumX < -64f) {
                            accumX = 0f
                            onSwipeDelta(1)
                        }
                    },
                )
            }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            panes.forEachIndexed { idx, pane ->
                val selected = pane.blockId == activeBlockId
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) primary.copy(alpha = 0.22f) else Color.Transparent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(
                            width = 1.dp,
                            color = if (selected) primary else muted.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelect(pane.blockId) },
                ) {
                    Text(
                        text = "${idx + 1} · ${pane.displayTitle}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) fg else muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
        IconButton(
            onClick = onQuickSplit,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Split pane right",
                tint = muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CtrlChordRow(
    bg: Color,
    fg: Color,
    mono: androidx.compose.ui.text.font.FontFamily,
    onChord: (Char) -> Unit,
    onDismiss: () -> Unit,
) {
    val chords = listOf('c' to "C-c", 'd' to "C-d", 'z' to "C-z", 'l' to "C-l", 'r' to "C-r", 'a' to "C-a", 'e' to "C-e", 'w' to "C-w")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((ch, label) in chords) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onChord(ch) },
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "Close Ctrl chords", tint = fg, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun QuickKeyBar(
    bg: Color,
    fg: Color,
    ctrlState: ModifierState,
    altState: ModifierState,
    mono: androidx.compose.ui.text.font.FontFamily,
    onQuickKey: (QuickKey) -> Unit,
    onLiteral: (String) -> Unit,
    onToggleCtrl: (lock: Boolean) -> Unit,
    onLongPressCtrl: () -> Unit,
    onToggleAlt: (lock: Boolean) -> Unit,
    onPaste: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyCap(label = "ESC", fg = fg, mono = mono, onClick = { onQuickKey(QuickKey.ESC) })
        KeyCap(label = "TAB", fg = fg, mono = mono, onClick = { onQuickKey(QuickKey.TAB) })
        ModifierCap(
            label = if (ctrlState == ModifierState.LOCKED) "CTRL●" else "CTRL",
            state = ctrlState,
            fg = fg,
            mono = mono,
            onClick = { onToggleCtrl(false) },
            onDoubleClick = { onToggleCtrl(true) },
            onLongClick = onLongPressCtrl,
        )
        ModifierCap(
            label = if (altState == ModifierState.LOCKED) "ALT●" else "ALT",
            state = altState,
            fg = fg,
            mono = mono,
            onClick = { onToggleAlt(false) },
            onDoubleClick = { onToggleAlt(true) },
            onLongClick = { onToggleAlt(true) },
        )
        IconKeyCap(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left", fg) { onQuickKey(QuickKey.LEFT) }
        IconKeyCap(Icons.Rounded.KeyboardArrowDown, "Down", fg) { onQuickKey(QuickKey.DOWN) }
        IconKeyCap(Icons.Rounded.KeyboardArrowUp, "Up", fg) { onQuickKey(QuickKey.UP) }
        IconKeyCap(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right", fg) { onQuickKey(QuickKey.RIGHT) }
        KeyCap(label = "/", fg = fg, mono = mono, onClick = { onLiteral("/") })
        KeyCap(label = "-", fg = fg, mono = mono, onClick = { onLiteral("-") })
        KeyCap(label = "|", fg = fg, mono = mono, onClick = { onLiteral("|") })
        KeyCap(label = "~", fg = fg, mono = mono, onClick = { onLiteral("~") })
        IconKeyCap(Icons.Rounded.ContentPaste, "Paste", fg, onPaste)
        IconKeyCap(Icons.AutoMirrored.Rounded.KeyboardReturn, "Return", fg) { onLiteral("\r") }
    }
}

@Composable
private fun KeyCap(
    label: String,
    fg: Color,
    mono: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = fg.copy(alpha = 0.08f),
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 11.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.Medium),
                color = fg,
            )
        }
    }
}

@Composable
private fun IconKeyCap(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    fg: Color,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = fg.copy(alpha = 0.08f),
        modifier = Modifier
            .size(width = 38.dp, height = 38.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = fg, modifier = Modifier.size(19.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ModifierCap(
    label: String,
    state: ModifierState,
    fg: Color,
    mono: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
    onDoubleClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val active = state != ModifierState.OFF
    val container = if (active) MaterialTheme.colorScheme.primary else fg.copy(alpha = 0.08f)
    val content = if (active) MaterialTheme.colorScheme.onPrimary else fg

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = container,
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                onClick = onClick,
                onDoubleClick = onDoubleClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 11.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono, fontWeight = FontWeight.SemiBold),
                color = content,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkspaceActionSheet(
    session: SessionInfo,
    activeWindowId: String?,
    activeBlockId: String,
    isOwned: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onDismiss: () -> Unit,
    onSelectWindow: (WindowInfo) -> Unit,
    onCreateWindow: () -> Unit,
    onCloseWindow: (windowId: String) -> Unit,
    onSplit: (SplitDirection) -> Unit,
    onCloseActivePane: () -> Unit,
    onToggleOwnership: () -> Unit,
    onUpload: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusColors = LocalRexStatusColors.current

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session.displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = if (session.windows.size == 1) "1 tab" else "${session.windows.size} tabs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(onClick = onCreateWindow) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New tab")
                }
            }

            Spacer(Modifier.height(14.dp))

            // Quick pane actions row
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = { onSplit(SplitDirection.RIGHT) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.VerticalSplit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Split right", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { onSplit(SplitDirection.DOWN) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.ViewAgenda, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Split down", maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = onToggleOwnership,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.Splitscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isOwned) "Release to desk" else "Take over", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onUpload,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send file", maxLines = 1)
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(session.windows, key = { it.windowId }) { win ->
                    val current = win.windowId == activeWindowId
                    val act = win.highestActivity
                    val dotColor = when (act) {
                        ProgramActivity.WAITING -> statusColors.waiting
                        ProgramActivity.WORKING -> statusColors.live
                        ProgramActivity.ERROR -> statusColors.offline
                        ProgramActivity.IDLE -> MaterialTheme.colorScheme.outline
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (current) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectWindow(win) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = win.displayTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = win.primaryPane?.displayPwd ?: "${win.panes.size} pane(s)"
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (session.windows.size > 1) {
                                IconButton(
                                    onClick = { onCloseWindow(win.windowId) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close tab",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (activeBlockId.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = onCloseActivePane,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Close current pane", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("RexPal", text))
}

private fun readClipboardText(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}
