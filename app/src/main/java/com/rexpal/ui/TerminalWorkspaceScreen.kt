package com.rexpal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInFull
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
    paneControllers: Map<String, TerminalController>,
    session: SessionInfo?,
    window: WindowInfo?,
    activeBlockId: String,
    zoomedBlockId: String?,
    palette: TerminalPalette,
    fontSizeSp: Float,
    cursorShape: CursorShape,
    uploadProgress: UploadProgress?,
    showBackButton: Boolean,
    enablePredictiveBack: Boolean,
    isSidebarExpanded: Boolean = false,
    onToggleSidebar: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSelectPane: (windowId: String, blockId: String) -> Unit,
    onFocusPane: (blockId: String) -> Unit,
    onToggleZoom: (blockId: String?) -> Unit,
    onCreateWindow: () -> Unit,
    onCloseWindow: (windowId: String) -> Unit,
    onSplitPane: (SplitDirection, anchorBlockId: String?) -> Unit,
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

    val activeFrame by controller.frame.collectAsState()
    val streamState by controller.streamState.collectAsState()
    val isOwned by controller.isOwnedByUs.collectAsState()
    val gridLabel by controller.gridLabel.collectAsState()

    var ctrlState by remember { mutableStateOf(ModifierState.OFF) }
    var altState by remember { mutableStateOf(ModifierState.OFF) }
    var lastCtrlTapMs by remember { mutableStateOf(0L) }
    var lastAltTapMs by remember { mutableStateOf(0L) }
    var showCtrlChords by remember { mutableStateOf(false) }
    var showWorkspaceSheet by remember { mutableStateOf(false) }
    var longPressedUrl by remember { mutableStateOf<String?>(null) }
    var selectedText by remember { mutableStateOf<String?>(null) }
    var activeSurfaceRef by remember { mutableStateOf<TerminalSurfaceView?>(null) }

    // Live gesture overlays: font zoom HUD & 2-finger split preview
    var showZoomHud by remember { mutableStateOf(false) }
    var splitPreview by remember { mutableStateOf<Pair<String, SplitDirection>?>(null) }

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
    val chromeSurface = if (palette.isDark) Color(0xFF171B22) else Color(0xFFEEF1F6)
    val chromeOnSurface = if (palette.isDark) Color(0xFFE6ECF5) else Color(0xFF141922)
    val chromeMuted = if (palette.isDark) Color(0xFF9AA6B8) else Color(0xFF525E70)
    val gutterColor = if (palette.isDark) Color(0xFF0A0D12) else Color(0xFFD5DCE6)

    val tiledPanes = remember(window?.panes) {
        window?.panes?.filterNot { it.isFloating }?.take(6).orEmpty()
    }
    val hasSplits = tiledPanes.size > 1
    val isZoomed = hasSplits && zoomedBlockId != null
    val activePane = tiledPanes.firstOrNull { it.blockId == activeBlockId } ?: window?.panes?.firstOrNull { it.blockId == activeBlockId }
    val activePaneIndex = tiledPanes.indexOfFirst { it.blockId == activeBlockId }.coerceAtLeast(0)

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
                } else if (onToggleSidebar != null) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onToggleSidebar()
                        },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = if (isSidebarExpanded) {
                                Icons.AutoMirrored.Rounded.MenuOpen
                            } else {
                                Icons.Rounded.Menu
                            },
                            contentDescription = if (isSidebarExpanded) "Collapse sidebar" else "Show sidebar",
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
                                if (hasSplits) {
                                    if (isNotEmpty()) append(" · ")
                                    append("Pane ${activePaneIndex + 1}/${tiledPanes.size}")
                                } else if ((session?.windows?.size ?: 0) > 1) {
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

                // Zoom / Unzoom pill when window has split panes
                if (hasSplits) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isZoomed) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            terminalBg.copy(alpha = 0.65f)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                haptics.switchPane()
                                onToggleZoom(activeBlockId)
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = if (isZoomed) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                contentDescription = if (isZoomed) "Unzoom split" else "Zoom pane full screen",
                                tint = if (isZoomed) MaterialTheme.colorScheme.onPrimaryContainer else chromeOnSurface,
                                modifier = Modifier.size(16.dp),
                            )
                            if (isZoomed) {
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Zoom",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                }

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

            // Main terminal canvas area: single full-screen pane (or zoomed) OR live simultaneous tiled splits
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .background(if (hasSplits && !isZoomed) gutterColor else terminalBg),
            ) {
                if (!hasSplits || isZoomed) {
                    val targetId = zoomedBlockId ?: activeBlockId
                    val targetCtrl = paneControllers[targetId] ?: controller
                    key(targetId) {
                        TerminalPaneTile(
                            controller = targetCtrl,
                            palette = palette,
                            fontSizeSp = fontSizeSp,
                            cursorShape = cursorShape,
                            isFocused = true,
                            canZoom = hasSplits,
                            showFocusChrome = false,
                            splitPreviewDir = splitPreview?.takeIf { it.first == targetId }?.second,
                            onSurfaceAttached = { activeSurfaceRef = it },
                            onFocused = { onFocusPane(targetId) },
                            onDoubleTapZoom = { onToggleZoom(targetId) },
                            onSplitPreview = { dir ->
                                splitPreview = dir?.let { targetId to it }
                            },
                            onSplitCommit = { dir ->
                                splitPreview = null
                                onSplitPane(dir, targetId)
                            },
                            onFontSizeChanged = { next ->
                                showZoomHud = true
                                onFontSizeChange(next)
                            },
                            onLinkLongPressed = { url -> longPressedUrl = url },
                            onSelectionChanged = { txt -> selectedText = txt },
                            consumeModifiers = { consumeModifiers() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    val totalW = maxWidth
                    val totalH = maxHeight
                    val gap = 3.dp

                    for (pane in tiledPanes) {
                        val paneCtrl = paneControllers[pane.blockId] ?: continue
                        val isFocusedPane = pane.blockId == activeBlockId
                        val r = pane.rect
                        val x = totalW * r.x + gap / 2
                        val y = totalH * r.y + gap / 2
                        val w = (totalW * r.w - gap).coerceAtLeast(64.dp)
                        val h = (totalH * r.h - gap).coerceAtLeast(64.dp)

                        key(pane.blockId) {
                            TerminalPaneTile(
                                controller = paneCtrl,
                                palette = palette,
                                fontSizeSp = fontSizeSp,
                                cursorShape = cursorShape,
                                isFocused = isFocusedPane,
                                canZoom = true,
                                showFocusChrome = true,
                                splitPreviewDir = splitPreview?.takeIf { it.first == pane.blockId }?.second,
                                onSurfaceAttached = { view ->
                                    if (isFocusedPane) activeSurfaceRef = view
                                },
                                onFocused = { onFocusPane(pane.blockId) },
                                onDoubleTapZoom = { onToggleZoom(pane.blockId) },
                                onSplitPreview = { dir ->
                                    splitPreview = dir?.let { pane.blockId to it }
                                },
                                onSplitCommit = { dir ->
                                    splitPreview = null
                                    onSplitPane(dir, pane.blockId)
                                },
                                onFontSizeChanged = { next ->
                                    showZoomHud = true
                                    onFontSizeChange(next)
                                },
                                onLinkLongPressed = { url -> longPressedUrl = url },
                                onSelectionChanged = { txt -> selectedText = txt },
                                consumeModifiers = { consumeModifiers() },
                                modifier = Modifier
                                    .offset(x = x, y = y)
                                    .size(width = w, height = h),
                            )
                        }
                    }
                }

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
                                    activeSurfaceRef?.clearSelection()
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy")
                            }
                            IconButton(
                                onClick = {
                                    haptics.tick()
                                    activeSurfaceRef?.clearSelection()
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
                    visible = activeFrame?.isScrolledBack == true,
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

            // Ctrl quick-chord strip (shown on long-press of Ctrl; stays open for repeated chords like C-c C-c)
            AnimatedVisibility(visible = showCtrlChords && !hardwareKeyboardPresent) {
                CtrlChordRow(
                    bg = chromeSurface,
                    fg = chromeOnSurface,
                    mono = mono,
                    onChord = { ch ->
                        haptics.confirm()
                        controller.sendInput(TerminalKeyEncoder.encodeControlChord(ch))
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
                    onCtrlC = {
                        haptics.confirm()
                        ctrlState = ModifierState.OFF
                        altState = ModifierState.OFF
                        controller.sendInput(TerminalKeyEncoder.encodeControlChord('c'))
                    },
                    onLiteral = { literal ->
                        haptics.tap()
                        val (c, a) = consumeModifiers()
                        controller.sendInput(TerminalKeyEncoder.applyModifiersToText(literal, ctrl = c, alt = a))
                    },
                    onTapCtrl = {
                        val now = SystemClock.uptimeMillis()
                        val quickSecondTap = (now - lastCtrlTapMs) < 350L
                        lastCtrlTapMs = now
                        haptics.tick()
                        ctrlState = when (ctrlState) {
                            ModifierState.OFF -> ModifierState.ONE_SHOT
                            ModifierState.ONE_SHOT -> if (quickSecondTap) ModifierState.LOCKED else ModifierState.OFF
                            ModifierState.LOCKED -> ModifierState.OFF
                        }
                    },
                    onLongPressCtrl = {
                        haptics.longPress()
                        showCtrlChords = !showCtrlChords
                    },
                    onTapAlt = {
                        val now = SystemClock.uptimeMillis()
                        val quickSecondTap = (now - lastAltTapMs) < 350L
                        lastAltTapMs = now
                        haptics.tick()
                        altState = when (altState) {
                            ModifierState.OFF -> ModifierState.ONE_SHOT
                            ModifierState.ONE_SHOT -> if (quickSecondTap) ModifierState.LOCKED else ModifierState.OFF
                            ModifierState.LOCKED -> ModifierState.OFF
                        }
                    },
                    onLongPressAlt = {
                        haptics.longPress()
                        altState = if (altState == ModifierState.LOCKED) ModifierState.OFF else ModifierState.LOCKED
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
            hasSplits = hasSplits,
            isZoomed = isZoomed,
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
                onSplitPane(dir, activeBlockId)
            },
            onToggleZoom = {
                haptics.switchPane()
                showWorkspaceSheet = false
                onToggleZoom(activeBlockId)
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
private fun TerminalPaneTile(
    controller: TerminalController,
    palette: TerminalPalette,
    fontSizeSp: Float,
    cursorShape: CursorShape,
    isFocused: Boolean,
    canZoom: Boolean,
    showFocusChrome: Boolean,
    splitPreviewDir: SplitDirection?,
    onSurfaceAttached: (TerminalSurfaceView) -> Unit,
    onFocused: () -> Unit,
    onDoubleTapZoom: () -> Unit,
    onSplitPreview: (SplitDirection?) -> Unit,
    onSplitCommit: (SplitDirection) -> Unit,
    onFontSizeChanged: (Float) -> Unit,
    onLinkLongPressed: (String) -> Unit,
    onSelectionChanged: (String?) -> Unit,
    consumeModifiers: () -> Pair<Boolean, Boolean>,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalRexHaptics.current
    val frame by controller.frame.collectAsState()
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant

    val tileShape = if (showFocusChrome) RoundedCornerShape(6.dp) else RoundedCornerShape(0.dp)
    val borderMod = if (showFocusChrome) {
        Modifier
            .clip(tileShape)
            .border(
                width = if (isFocused) 1.5.dp else 0.75.dp,
                color = if (isFocused) primary else outline.copy(alpha = 0.5f),
                shape = tileShape,
            )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(borderMod)
            .clipToBounds()
            .background(Color(palette.background)),
    ) {
        AndroidView(
            factory = { ctx ->
                TerminalSurfaceView(ctx).also { view ->
                    onSurfaceAttached(view)
                    view.attachHaptics(haptics)
                    view.canZoom = canZoom
                    view.isActivePane = isFocused
                    view.updateStyle(palette, fontSizeSp, cursorShape)
                    view.onSendText = { controller.sendInput(it) }
                    view.onGridMeasured = { c, r, cw, ch -> controller.onViewportMeasured(c, r, cw, ch) }
                    view.onScrollLines = { delta -> controller.scrollLines(delta) }
                    view.isMouseTrackingProvider = { controller.isMouseTracking() }
                    view.onScrollWheelMouse = { up, col, row ->
                        controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row))
                    }
                    view.onFontSizeChanged = onFontSizeChanged
                    view.onPaneFocused = onFocused
                    view.onDoubleTapZoom = onDoubleTapZoom
                    view.onSplitGesturePreview = onSplitPreview
                    view.onSplitGestureCommit = onSplitCommit
                    view.onLinkLongPressed = onLinkLongPressed
                    view.onSelectionChanged = onSelectionChanged
                    view.hyperlinkLookup = { col, row -> controller.hyperlinkAt(col, row) }
                    view.kittyBitmapLookup = { id -> controller.getOrLoadKittyBitmap(id) }
                    view.modifierConsumer = consumeModifiers
                }
            },
            update = { view ->
                onSurfaceAttached(view)
                view.attachHaptics(haptics)
                view.canZoom = canZoom
                view.isActivePane = isFocused
                view.updateStyle(palette, fontSizeSp, cursorShape)
                view.updateFrame(frame)
                view.onSendText = { controller.sendInput(it) }
                view.onGridMeasured = { c, r, cw, ch -> controller.onViewportMeasured(c, r, cw, ch) }
                view.onScrollLines = { delta -> controller.scrollLines(delta) }
                view.isMouseTrackingProvider = { controller.isMouseTracking() }
                view.onScrollWheelMouse = { up, col, row ->
                    controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row))
                }
                view.onFontSizeChanged = onFontSizeChanged
                view.onPaneFocused = onFocused
                view.onDoubleTapZoom = onDoubleTapZoom
                view.onSplitGesturePreview = onSplitPreview
                view.onSplitGestureCommit = onSplitCommit
                view.hyperlinkLookup = { col, row -> controller.hyperlinkAt(col, row) }
                view.kittyBitmapLookup = { id -> controller.getOrLoadKittyBitmap(id) }
                view.modifierConsumer = consumeModifiers
            },
            modifier = Modifier.fillMaxSize(),
        )

        // Live translucent preview overlay while 2-finger swiping right/down to split
        if (splitPreviewDir != null) {
            SplitGesturePreviewOverlay(
                direction = splitPreviewDir,
                accent = primary,
            )
        }
    }
}

@Composable
private fun SplitGesturePreviewOverlay(
    direction: SplitDirection,
    accent: Color,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            if (direction == SplitDirection.RIGHT) {
                val midX = size.width / 2f
                drawRect(
                    color = accent.copy(alpha = 0.16f),
                    topLeft = Offset(midX, 0f),
                    size = androidx.compose.ui.geometry.Size(midX, size.height),
                )
                drawLine(
                    color = accent,
                    start = Offset(midX, 0f),
                    end = Offset(midX, size.height),
                    strokeWidth = 3.dp.toPx(),
                    pathEffect = dash,
                )
            } else {
                val midY = size.height / 2f
                drawRect(
                    color = accent.copy(alpha = 0.16f),
                    topLeft = Offset(0f, midY),
                    size = androidx.compose.ui.geometry.Size(size.width, midY),
                )
                drawLine(
                    color = accent,
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 3.dp.toPx(),
                    pathEffect = dash,
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            shadowElevation = 6.dp,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Icon(
                    imageVector = if (direction == SplitDirection.RIGHT) {
                        Icons.Rounded.VerticalSplit
                    } else {
                        Icons.Rounded.ViewAgenda
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (direction == SplitDirection.RIGHT) "Split right" else "Split down",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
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
    onCtrlC: () -> Unit,
    onLiteral: (String) -> Unit,
    onTapCtrl: () -> Unit,
    onLongPressCtrl: () -> Unit,
    onTapAlt: () -> Unit,
    onLongPressAlt: () -> Unit,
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
        KeyCap(label = "^C", fg = fg, mono = mono, onClick = onCtrlC)
        ModifierCap(
            label = if (ctrlState == ModifierState.LOCKED) "CTRL●" else "CTRL",
            state = ctrlState,
            fg = fg,
            mono = mono,
            onClick = onTapCtrl,
            onLongClick = onLongPressCtrl,
        )
        ModifierCap(
            label = if (altState == ModifierState.LOCKED) "ALT●" else "ALT",
            state = altState,
            fg = fg,
            mono = mono,
            onClick = onTapAlt,
            onLongClick = onLongPressAlt,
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
            // Omit onDoubleClick so taps activate immediately (0ms latency) instead of waiting 300ms.
            .combinedClickable(
                onClick = onClick,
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
    hasSplits: Boolean,
    isZoomed: Boolean,
    isOwned: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onDismiss: () -> Unit,
    onSelectWindow: (WindowInfo) -> Unit,
    onCreateWindow: () -> Unit,
    onCloseWindow: (windowId: String) -> Unit,
    onSplit: (SplitDirection) -> Unit,
    onToggleZoom: () -> Unit,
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
                if (hasSplits) {
                    FilledTonalButton(
                        onClick = onToggleZoom,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = if (isZoomed) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (isZoomed) "Show all splits" else "Zoom pane", maxLines = 1)
                    }
                } else {
                    FilledTonalButton(
                        onClick = onToggleOwnership,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Rounded.Splitscreen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isOwned) "Release to desk" else "Take over", maxLines = 1)
                    }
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

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Gestures: 2-finger swipe right/down to split · double-tap a pane to zoom",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(12.dp))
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
