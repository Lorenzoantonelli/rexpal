package com.rexpal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import android.view.inputmethod.InputMethodManager
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material.icons.rounded.DesktopMac
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.rexpal.ui.theme.LocalAppIsDark
import com.rexpal.ui.theme.LocalMonoFontFamily
import com.rexpal.ui.theme.LocalRexStatusColors
import com.rexpal.ui.theme.frostedBorderColor
import com.rexpal.ui.theme.frostedOverlay
import com.rexpal.ui.theme.frostedSheetContainerColor
import com.rexpal.ui.theme.frostedSheetScrimColor
import com.rexpal.ui.theme.modalBackdropBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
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
    swipeBackState: SwipeBackState? = null,
    alwaysShowQuickKeys: Boolean = false,
    isSidebarExpanded: Boolean = false,
    onToggleSidebar: (() -> Unit)? = null,
    onBack: () -> Unit,
    onSelectPane: (windowId: String, blockId: String) -> Unit,
    onFocusPane: (blockId: String) -> Unit,
    onToggleZoom: (blockId: String?) -> Unit,
    onCreateWindow: () -> Unit,
    onCloseWindow: (windowId: String) -> Unit,
    onSplitPane: (SplitDirection, anchorBlockId: String?) -> Unit,
    onPaneSeen: (blockId: String) -> Unit,
    onClosePane: (blockId: String) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onUploadUri: (Uri) -> Unit,
    onCopiedToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val hostView = LocalView.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val config = LocalConfiguration.current
    val haptics = LocalRexHaptics.current
    val statusColors = LocalRexStatusColors.current
    val mono = LocalMonoFontFamily.current
    val appIsDark = LocalAppIsDark.current
    val terminalHaze = rememberHazeState()

    val isScrolledBack by controller.isScrolledBack.collectAsState()
    val streamState by controller.streamState.collectAsState()
    val isOwned by controller.isOwnedByUs.collectAsState()
    val gridLabel by controller.gridLabel.collectAsState()

    var ctrlState by remember { mutableStateOf(ModifierState.OFF) }
    var altState by remember { mutableStateOf(ModifierState.OFF) }
    var lastCtrlTapMs by remember { mutableStateOf(0L) }
    var lastAltTapMs by remember { mutableStateOf(0L) }
    var showCtrlChords by remember { mutableStateOf(false) }
    var showWorkspaceSheet by remember { mutableStateOf(false) }
    var confirmClosePane by remember { mutableStateOf(false) }
    var armedCloseBlockId by remember { mutableStateOf<String?>(null) }
    var longPressedUrl by remember { mutableStateOf<String?>(null) }
    var selectedText by remember { mutableStateOf<String?>(null) }
    var activeSurfaceRef by remember { mutableStateOf<TerminalSurfaceView?>(null) }

    fun dismissKeyboard() {
        activeSurfaceRef?.hideKeyboard()
        keyboardController?.hide()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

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
                    swipeBackState?.predictiveBackProgress = ev.progress
                }
                dismissKeyboard()
                haptics.confirm()
                backProgress = 0f
                swipeBackState?.predictiveBackProgress = 0f
                onBack()
            } catch (_: CancellationException) {
                backProgress = 0f
                swipeBackState?.predictiveBackProgress = 0f
            }
        }
    }

    LaunchedEffect(armedCloseBlockId) {
        if (armedCloseBlockId != null) {
            delay(3_000)
            armedCloseBlockId = null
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
    val showQuickKeyBar = alwaysShowQuickKeys || !hardwareKeyboardPresent
    val hasOpenModal = showWorkspaceSheet || longPressedUrl != null || confirmClosePane

    val terminalBg = Color(palette.background)
    val chromeSurface = if (palette.isDark) Color(0xFF171B22) else Color(0xFFEEF1F6)
    val chromeOnSurface = if (palette.isDark) Color(0xFFE6ECF5) else Color(0xFF141922)
    val chromeMuted = if (palette.isDark) Color(0xFF9AA6B8) else Color(0xFF525E70)
    val chromeHairline = chromeOnSurface.copy(alpha = if (palette.isDark) 0.10f else 0.09f)
    val gutterColor = if (palette.isDark) Color(0xFF0A0D12) else Color(0xFFD5DCE6)

    val tiledPanes = remember(window?.panes) {
        window?.panes?.filterNot { it.isFloating }.orEmpty()
    }
    val hasSplits = tiledPanes.size > 1
    val isZoomed = hasSplits && zoomedBlockId != null

    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val onScreen = lifecycle == Lifecycle.State.RESUMED
    LaunchedEffect(tiledPanes, zoomedBlockId, onScreen) {
        if (!onScreen) return@LaunchedEffect
        tiledPanes
            .filter { it.status?.activity == ProgramActivity.DONE && (!isZoomed || it.blockId == zoomedBlockId) }
            .forEach { onPaneSeen(it.blockId) }
    }
    val activePane = tiledPanes.firstOrNull { it.blockId == activeBlockId } ?: window?.panes?.firstOrNull { it.blockId == activeBlockId }
    val activePaneIndex = tiledPanes.indexOfFirst { it.blockId == activeBlockId }.coerceAtLeast(0)
    val canSwipeBack = swipeBackState != null && !hasOpenModal

    LaunchedEffect(hasSplits, isZoomed) {
        if (!hasSplits || isZoomed) armedCloseBlockId = null
    }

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
            .modalBackdropBlur(active = hasOpenModal)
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
                            dismissKeyboard()
                            haptics.tap()
                            if (swipeBackState != null) {
                                swipeBackState.dismiss()
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.size(48.dp),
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
                        modifier = Modifier.size(48.dp),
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
                val contextPillShape = RoundedCornerShape(16.dp)
                Surface(
                    shape = contextPillShape,
                    color = terminalBg.copy(alpha = if (palette.isDark) 0.72f else 0.80f),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(contextPillShape)
                        .border(0.75.dp, chromeHairline, contextPillShape)
                        .clickable {
                            haptics.tap()
                            showWorkspaceSheet = true
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val (dotColor, streamDesc) = when (streamState) {
                            StreamState.Live -> statusColors.live to "Live"
                            StreamState.Connecting, StreamState.LoadingSnapshot, is StreamState.Reconnecting -> statusColors.waiting to "Connecting"
                            StreamState.PaneClosed, is StreamState.Error, StreamState.Idle -> statusColors.offline to "Disconnected"
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .semantics { contentDescription = "Stream status: $streamDesc" },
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
                    val zoomPillShape = RoundedCornerShape(12.dp)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(zoomPillShape)
                            .clickable {
                                haptics.switchPane()
                                onToggleZoom(activeBlockId)
                            },
                    ) {
                        Surface(
                            shape = zoomPillShape,
                            color = if (isZoomed) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                terminalBg.copy(alpha = 0.72f)
                            },
                            modifier = Modifier.border(0.75.dp, chromeHairline, zoomPillShape),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                    }
                    Spacer(Modifier.width(4.dp))
                }

                // PTY Ownership pill (tap to Release to desk or Take over on phone)
                val ownerShape = RoundedCornerShape(12.dp)
                val ownerFg = if (isOwned) statusColors.live else statusColors.waiting
                val ownerBg = if (isOwned) statusColors.liveContainer else statusColors.waitingContainer
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(ownerShape)
                        .clickable {
                            haptics.confirm()
                            if (isOwned) controller.releaseOwnership() else controller.takeOwnership()
                        }
                        .semantics {
                            contentDescription = if (isOwned) {
                                "Terminal sized for phone. Tap to release control to desk."
                            } else {
                                "Terminal sized for desk. Tap to take over on phone."
                            }
                        },
                ) {
                    Surface(
                        shape = ownerShape,
                        color = ownerBg.copy(alpha = 0.9f),
                        modifier = Modifier.border(0.75.dp, ownerFg.copy(alpha = 0.25f), ownerShape),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = if (isOwned) Icons.Rounded.Smartphone else Icons.Rounded.DesktopMac,
                                contentDescription = null,
                                tint = ownerFg,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (isOwned) "Phone" else "Desk",
                                style = MaterialTheme.typography.labelMedium,
                                color = ownerFg,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        haptics.tap()
                        filePicker.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = "Upload file or image",
                        tint = chromeOnSurface,
                    )
                }
            }
            HorizontalDivider(thickness = 0.75.dp, color = chromeHairline)

            if (uploadProgress != null) {
                LinearProgressIndicator(
                    progress = { uploadProgress.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            }

            // Main terminal canvas area: single full-screen pane (or zoomed) OR live simultaneous tiled splits
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds(),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(terminalHaze)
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
                            canSwipeBack = canSwipeBack,
                            showFocusChrome = false,
                            splitPreviewDir = splitPreview?.takeIf { it.first == targetId }?.second,
                            onSurfaceAttached = { activeSurfaceRef = it },
                            onTouchInteraction = { armedCloseBlockId = null },
                            onSwipeBackDrag = { swipeBackState?.dragTo(it) },
                            onSwipeBackEnd = { swipeBackState?.endDrag(it) },
                            onSwipeBackCancel = { swipeBackState?.cancelDrag() },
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
                    val rects = arrangePanes(tiledPanes.map { it.rect }, totalW.value, totalH.value)

                    tiledPanes.forEachIndexed { index, pane ->
                        val paneCtrl = paneControllers[pane.blockId] ?: return@forEachIndexed
                        val isFocusedPane = pane.blockId == activeBlockId
                        val r = rects[index]
                        val x = totalW * r.x + gap / 2
                        val y = totalH * r.y + gap / 2
                        val w = (totalW * r.w - gap).coerceAtLeast(64.dp)
                        val h = (totalH * r.h - gap).coerceAtLeast(64.dp)

                        key(pane.blockId) {
                            val isArmedClose = armedCloseBlockId == pane.blockId
                            TerminalPaneTile(
                                controller = paneCtrl,
                                palette = palette,
                                fontSizeSp = fontSizeSp,
                                cursorShape = cursorShape,
                                isFocused = isFocusedPane,
                                canZoom = true,
                                canSwipeBack = canSwipeBack,
                                showFocusChrome = true,
                                splitPreviewDir = splitPreview?.takeIf { it.first == pane.blockId }?.second,
                                onSurfaceAttached = { view ->
                                    if (isFocusedPane) activeSurfaceRef = view
                                },
                                onTouchInteraction = { armedCloseBlockId = null },
                                onSwipeBackDrag = { swipeBackState?.dragTo(it) },
                                onSwipeBackEnd = { swipeBackState?.endDrag(it) },
                                onSwipeBackCancel = { swipeBackState?.cancelDrag() },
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
                                closeOverlay = {
                                    SplitCloseChip(
                                        paneTitle = pane.displayTitle,
                                        isFocusedPane = isFocusedPane,
                                        isArmed = isArmedClose,
                                        chromeSurface = chromeSurface,
                                        chromeOnSurface = chromeOnSurface,
                                        chromeMuted = chromeMuted,
                                        chromeHairline = chromeHairline,
                                        onTap = {
                                            if (isArmedClose) {
                                                haptics.confirm()
                                                armedCloseBlockId = null
                                                onClosePane(pane.blockId)
                                            } else {
                                                haptics.tick()
                                                armedCloseBlockId = pane.blockId
                                            }
                                        },
                                        modifier = Modifier.align(Alignment.TopEnd),
                                    )
                                },
                                modifier = Modifier
                                    .offset(x = x, y = y)
                                    .size(width = w, height = h),
                            )
                        }
                    }
                }
                }

                // Connection / stream state banner (frosted backdrop blur over live terminal)
                val statusBanner = when (val st = streamState) {
                    StreamState.Connecting -> "Opening terminal stream…"
                    StreamState.LoadingSnapshot -> "Restoring Ghostty snapshot…"
                    is StreamState.Reconnecting -> "Reconnecting stream…"
                    StreamState.PaneClosed -> "This pane has closed."
                    is StreamState.Error -> st.message
                    StreamState.Live, StreamState.Idle -> null
                }
                if (statusBanner != null) {
                    val isError = streamState is StreamState.Error
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                            .frostedOverlay(
                                hazeState = terminalHaze,
                                baseColor = chromeSurface,
                                isDark = palette.isDark,
                                shape = RoundedCornerShape(999.dp),
                            )
                            .then(
                                if (isError) {
                                    Modifier.clickable {
                                        haptics.tap()
                                        controller.reconnectIfNeeded(force = true)
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = statusBanner,
                                style = MaterialTheme.typography.labelMedium,
                                color = chromeOnSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isError) {
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Retry",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }

                // Pinch-to-zoom live frosted HUD
                androidx.compose.animation.AnimatedVisibility(
                    visible = showZoomHud,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                ) {
                    Box(
                        modifier = Modifier.frostedOverlay(
                            hazeState = terminalHaze,
                            baseColor = chromeSurface,
                            isDark = palette.isDark,
                            shape = RoundedCornerShape(999.dp),
                        ),
                    ) {
                        Text(
                            text = "${fontSizeSp.roundToInt()}sp · $gridLabel",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                            color = chromeOnSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                // Text selection floating frosted copy bar
                androidx.compose.animation.AnimatedVisibility(
                    visible = selectedText != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                ) {
                    Box(
                        modifier = Modifier.frostedOverlay(
                            hazeState = terminalHaze,
                            baseColor = MaterialTheme.colorScheme.primaryContainer,
                            isDark = appIsDark,
                            shape = RoundedCornerShape(999.dp),
                        ),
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
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selection", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Scrollback "Jump to live" frosted pill
                androidx.compose.animation.AnimatedVisibility(
                    visible = isScrolledBack,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .frostedOverlay(
                                hazeState = terminalHaze,
                                baseColor = MaterialTheme.colorScheme.primaryContainer,
                                isDark = appIsDark,
                                shape = RoundedCornerShape(999.dp),
                            )
                            .clickable {
                                haptics.confirm()
                                controller.scrollToBottom()
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Live",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            // Ctrl quick-chord strip (shown on long-press of Ctrl; stays open for repeated chords like C-c C-c)
            AnimatedVisibility(visible = showCtrlChords && showQuickKeyBar) {
                CtrlChordRow(
                    bg = chromeSurface,
                    fg = chromeOnSurface,
                    hairline = chromeHairline,
                    mono = mono,
                    onChord = { ch ->
                        haptics.confirm()
                        controller.sendInput(TerminalKeyEncoder.encodeControlChord(ch))
                        ctrlState = ModifierState.OFF
                    },
                    onDismiss = { showCtrlChords = false },
                )
            }

            // IME-docked tactile quick-key bar (hidden automatically when a hardware keyboard is attached unless forced)
            if (showQuickKeyBar) {
                QuickKeyBar(
                    bg = chromeSurface,
                    fg = chromeOnSurface,
                    hairline = chromeHairline,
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
                haptics.tap()
                showWorkspaceSheet = false
                confirmClosePane = true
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

    if (confirmClosePane) {
        val paneTitle = activePane?.displayTitle ?: "current pane"
        AlertDialog(
            onDismissRequest = { confirmClosePane = false },
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text("Close \"$paneTitle\"?") },
            text = {
                Text(
                    text = "Any running shell or agent inside this pane will be terminated.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        confirmClosePane = false
                        onClosePane(activeBlockId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Close pane")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClosePane = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    // Long-pressed hyperlink BottomSheet
    longPressedUrl?.let { url ->
        ModalBottomSheet(
            onDismissRequest = { longPressedUrl = null },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = frostedSheetContainerColor(appIsDark),
            contentColor = MaterialTheme.colorScheme.onSurface,
            scrimColor = frostedSheetScrimColor(appIsDark),
        ) {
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
    canSwipeBack: Boolean,
    showFocusChrome: Boolean,
    splitPreviewDir: SplitDirection?,
    onSurfaceAttached: (TerminalSurfaceView) -> Unit,
    onTouchInteraction: () -> Unit,
    onSwipeBackDrag: (Float) -> Unit,
    onSwipeBackEnd: (Float) -> Unit,
    onSwipeBackCancel: () -> Unit,
    onFocused: () -> Unit,
    onDoubleTapZoom: () -> Unit,
    onSplitPreview: (SplitDirection?) -> Unit,
    onSplitCommit: (SplitDirection) -> Unit,
    onFontSizeChanged: (Float) -> Unit,
    onLinkLongPressed: (String) -> Unit,
    onSelectionChanged: (String?) -> Unit,
    consumeModifiers: () -> Pair<Boolean, Boolean>,
    modifier: Modifier = Modifier,
    closeOverlay: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
) {
    val haptics = LocalRexHaptics.current
    var surfaceView by remember { mutableStateOf<TerminalSurfaceView?>(null) }
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant

    LaunchedEffect(controller, surfaceView) {
        val view = surfaceView ?: return@LaunchedEffect
        controller.frame.collect { frame ->
            view.updateFrame(frame)
        }
    }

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
                    surfaceView = view
                    onSurfaceAttached(view)
                    view.attachHaptics(haptics)
                    view.canZoom = canZoom
                    view.isActivePane = isFocused
                    view.canSwipeBack = canSwipeBack
                    view.updateStyle(palette, fontSizeSp, cursorShape)
                    view.updateFrame(controller.frame.value)
                    view.onSendText = { controller.sendInput(it) }
                    view.onGridMeasured = { c, r, cw, ch -> controller.onViewportMeasured(c, r, cw, ch) }
                    view.onScrollLines = { delta -> controller.scrollLines(delta) }
                    view.isMouseTrackingProvider = { controller.isMouseTracking() }
                    view.onScrollWheelMouse = { up, col, row ->
                        controller.deferVerticalResizeForScroll()
                        controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row))
                    }
                    view.onFontSizeChanged = onFontSizeChanged
                    view.onPaneFocused = onFocused
                    view.onDoubleTapZoom = onDoubleTapZoom
                    view.onSplitGesturePreview = onSplitPreview
                    view.onSplitGestureCommit = onSplitCommit
                    view.onLinkLongPressed = onLinkLongPressed
                    view.onSelectionChanged = onSelectionChanged
                    view.onTouchInteraction = onTouchInteraction
                    view.onSwipeBackDrag = onSwipeBackDrag
                    view.onSwipeBackEnd = onSwipeBackEnd
                    view.onSwipeBackCancel = onSwipeBackCancel
                    view.hyperlinkLookup = { col, row -> controller.hyperlinkAt(col, row) }
                    view.kittyBitmapLookup = { id -> controller.getOrLoadKittyBitmap(id) }
                    view.modifierConsumer = consumeModifiers
                }
            },
            update = { view ->
                surfaceView = view
                onSurfaceAttached(view)
                view.attachHaptics(haptics)
                view.canZoom = canZoom
                view.isActivePane = isFocused
                view.canSwipeBack = canSwipeBack
                view.updateStyle(palette, fontSizeSp, cursorShape)
                view.onSendText = { controller.sendInput(it) }
                view.onGridMeasured = { c, r, cw, ch -> controller.onViewportMeasured(c, r, cw, ch) }
                view.onScrollLines = { delta -> controller.scrollLines(delta) }
                view.isMouseTrackingProvider = { controller.isMouseTracking() }
                view.onScrollWheelMouse = { up, col, row ->
                    controller.deferVerticalResizeForScroll()
                    controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row))
                }
                view.onFontSizeChanged = onFontSizeChanged
                view.onPaneFocused = onFocused
                view.onDoubleTapZoom = onDoubleTapZoom
                view.onSplitGesturePreview = onSplitPreview
                view.onSplitGestureCommit = onSplitCommit
                view.onTouchInteraction = onTouchInteraction
                view.onSwipeBackDrag = onSwipeBackDrag
                view.onSwipeBackEnd = onSwipeBackEnd
                view.onSwipeBackCancel = onSwipeBackCancel
                view.hyperlinkLookup = { col, row -> controller.hyperlinkAt(col, row) }
                view.kittyBitmapLookup = { id -> controller.getOrLoadKittyBitmap(id) }
                view.modifierConsumer = consumeModifiers
            },
            modifier = Modifier.fillMaxSize(),
        )

        closeOverlay?.invoke(this)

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
private fun SplitCloseChip(
    paneTitle: String,
    isFocusedPane: Boolean,
    isArmed: Boolean,
    chromeSurface: Color,
    chromeOnSurface: Color,
    chromeMuted: Color,
    chromeHairline: Color,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.error
        } else {
            chromeSurface.copy(alpha = if (isFocusedPane) 0.84f else 0.72f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "split_close_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.onError
        } else if (isFocusedPane) {
            chromeOnSurface
        } else {
            chromeMuted
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "split_close_fg",
    )
    val borderColor = if (isArmed) Color.Transparent else chromeHairline
    val pillShape = RoundedCornerShape(999.dp)
    val interactionSource = remember { MutableInteractionSource() }

    // 48dp TopEnd-anchored hit area so the pill expands strictly leftward with zero jump when armed.
    Box(
        contentAlignment = Alignment.TopEnd,
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
            )
            .semantics {
                contentDescription = if (isArmed) {
                    "Confirm close split $paneTitle"
                } else {
                    "Close split $paneTitle"
                }
            }
            .padding(top = 8.dp, end = 8.dp),
    ) {
        Surface(
            shape = pillShape,
            color = containerColor,
            shadowElevation = if (isArmed) 4.dp else 0.dp,
            modifier = Modifier
                .height(26.dp)
                .widthIn(min = 26.dp)
                .border(0.75.dp, borderColor, pillShape)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = if (isArmed) 9.dp else 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp),
                )
                if (isArmed) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Close",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = contentColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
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
                        Icons.Rounded.ViewColumn
                    } else {
                        Icons.Rounded.TableRows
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
    hairline: Color,
    mono: androidx.compose.ui.text.font.FontFamily,
    onChord: (Char) -> Unit,
    onDismiss: () -> Unit,
) {
    val chords = listOf('c' to "C-c", 'd' to "C-d", 'z' to "C-z", 'l' to "C-l", 'r' to "C-r", 'a' to "C-a", 'e' to "C-e", 'w' to "C-w")
    Column(modifier = Modifier.fillMaxWidth().background(bg)) {
        HorizontalDivider(thickness = 0.75.dp, color = hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for ((ch, label) in chords) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .clickable { onChord(ch) },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Ctrl chords", tint = fg, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun QuickKeyBar(
    bg: Color,
    fg: Color,
    hairline: Color,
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
    Column(modifier = Modifier.fillMaxWidth().background(bg)) {
        HorizontalDivider(thickness = 0.75.dp, color = hairline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            KeyCap(label = "ESC", fg = fg, hairline = hairline, mono = mono, onClick = { onQuickKey(QuickKey.ESC) })
            KeyCap(label = "TAB", fg = fg, hairline = hairline, mono = mono, onClick = { onQuickKey(QuickKey.TAB) })
            KeyCap(label = "^C", fg = fg, hairline = hairline, mono = mono, onClick = onCtrlC)
            ModifierCap(
                label = if (ctrlState == ModifierState.LOCKED) "CTRL●" else "CTRL",
                state = ctrlState,
                fg = fg,
                hairline = hairline,
                mono = mono,
                onClick = onTapCtrl,
                onLongClick = onLongPressCtrl,
            )
            ModifierCap(
                label = if (altState == ModifierState.LOCKED) "ALT●" else "ALT",
                state = altState,
                fg = fg,
                hairline = hairline,
                mono = mono,
                onClick = onTapAlt,
                onLongClick = onLongPressAlt,
            )
            IconKeyCap(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Left", fg, hairline) { onQuickKey(QuickKey.LEFT) }
            IconKeyCap(Icons.Rounded.KeyboardArrowDown, "Down", fg, hairline) { onQuickKey(QuickKey.DOWN) }
            IconKeyCap(Icons.Rounded.KeyboardArrowUp, "Up", fg, hairline) { onQuickKey(QuickKey.UP) }
            IconKeyCap(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Right", fg, hairline) { onQuickKey(QuickKey.RIGHT) }
            KeyCap(label = "/", fg = fg, hairline = hairline, mono = mono, onClick = { onLiteral("/") })
            KeyCap(label = "-", fg = fg, hairline = hairline, mono = mono, onClick = { onLiteral("-") })
            KeyCap(label = "|", fg = fg, hairline = hairline, mono = mono, onClick = { onLiteral("|") })
            KeyCap(label = "~", fg = fg, hairline = hairline, mono = mono, onClick = { onLiteral("~") })
            IconKeyCap(Icons.Rounded.ContentPaste, "Paste", fg, hairline, onPaste)
            IconKeyCap(Icons.AutoMirrored.Rounded.KeyboardReturn, "Return", fg, hairline) { onLiteral("\r") }
        }
    }
}

@Composable
private fun KeyCap(
    label: String,
    fg: Color,
    hairline: Color,
    mono: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    Surface(
        shape = shape,
        color = fg.copy(alpha = 0.08f),
        modifier = Modifier
            .height(42.dp)
            .clip(shape)
            .border(0.6.dp, hairline, shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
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
    hairline: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    Surface(
        shape = shape,
        color = fg.copy(alpha = 0.08f),
        modifier = Modifier
            .size(width = 42.dp, height = 42.dp)
            .clip(shape)
            .border(0.6.dp, hairline, shape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = fg, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ModifierCap(
    label: String,
    state: ModifierState,
    fg: Color,
    hairline: Color,
    mono: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val active = state != ModifierState.OFF
    val container by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else fg.copy(alpha = 0.08f),
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mod_cap_bg",
    )
    val content by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.onPrimary else fg,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "mod_cap_fg",
    )
    val shape = RoundedCornerShape(11.dp)

    Surface(
        shape = shape,
        color = container,
        modifier = Modifier
            .height(42.dp)
            .clip(shape)
            .border(0.6.dp, if (active) Color.Transparent else hairline, shape)
            // Omit onDoubleClick so taps activate immediately (0ms latency) instead of waiting 300ms.
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp),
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
    val isDark = LocalAppIsDark.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = frostedSheetContainerColor(isDark),
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = frostedSheetScrimColor(isDark),
    ) {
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
                FilledTonalButton(
                    onClick = onCreateWindow,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New tab")
                }
            }

            Spacer(Modifier.height(16.dp))

            // Quick pane actions (Row 1: Split right & Split down with clear layout icons)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = { onSplit(SplitDirection.RIGHT) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.ViewColumn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Split right", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = { onSplit(SplitDirection.DOWN) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.TableRows, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Split down", maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))

            // Row 2: Ownership toggle ALWAYS accessible + Zoom (in splits) or Send file (single pane)
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = onToggleOwnership,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                ) {
                    Icon(
                        imageVector = if (isOwned) Icons.Rounded.DesktopMac else Icons.Rounded.Smartphone,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isOwned) "Release to desk" else "Take over", maxLines = 1)
                }
                if (hasSplits) {
                    FilledTonalButton(
                        onClick = onToggleZoom,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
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
                        onClick = onUpload,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    ) {
                        Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send file", maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            Spacer(Modifier.height(12.dp))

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
                        ProgramActivity.DONE -> statusColors.done
                        ProgramActivity.ERROR -> statusColors.offline
                        ProgramActivity.IDLE -> MaterialTheme.colorScheme.outline
                    }
                    val rowShape = RoundedCornerShape(14.dp)
                    Surface(
                        shape = rowShape,
                        color = if (current) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                        },
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .clickable { onSelectWindow(win) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = win.primaryPane?.displayPwd?.takeIf { it != win.displayTitle }
                                    ?: if (win.panes.size > 1) "${win.panes.size} panes" else null
                                if (!sub.isNullOrBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (session.windows.size > 1) {
                                IconButton(
                                    onClick = { onCloseWindow(win.windowId) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close tab ${win.displayTitle}",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            } else {
                                Spacer(Modifier.width(10.dp))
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
