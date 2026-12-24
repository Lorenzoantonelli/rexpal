package com.rexpal.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.SystemClock
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DesktopMac
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spellcheck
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rexpal.core.PaneInfo
import com.rexpal.core.ProgramActivity
import com.rexpal.core.RectFraction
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
import com.rexpal.ui.theme.RexSheetShape
import com.rexpal.ui.theme.TerminalChromeTheme
import com.rexpal.ui.theme.frostedOverlay
import com.rexpal.ui.theme.modalBackdropBlur
import com.rexpal.ui.theme.sheetScrimColor
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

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
    val mono = LocalMonoFontFamily.current
    val terminalHaze = rememberHazeState()

    val cursorState by controller.cursorState.collectAsState()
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
    var selectionSurfaceRef by remember { mutableStateOf<TerminalSurfaceView?>(null) }
    var activeSurfaceRef by remember { mutableStateOf<TerminalSurfaceView?>(null) }
    var composerEditRef by remember { mutableStateOf<EditText?>(null) }
    var pendingFocusComposer by remember { mutableStateOf(false) }
    val composerFlippedAt = remember { mutableStateMapOf<String, Boolean>() }
    val composerDrafts = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(activeBlockId) {
        selectionSurfaceRef?.clearSelection()
    }

    LaunchedEffect(pendingFocusComposer, composerEditRef) {
        if (pendingFocusComposer) {
            val edit = composerEditRef ?: return@LaunchedEffect
            pendingFocusComposer = false
            edit.focusAndShowKeyboard()
        }
    }

    fun dismissKeyboard() {
        composerEditRef?.clearFocus()
        activeSurfaceRef?.hideKeyboard()
        keyboardController?.hide()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(hostView.windowToken, 0)
    }

    var showZoomHud by remember { mutableStateOf(false) }
    var splitPreview by remember { mutableStateOf<Pair<String, SplitDirection>?>(null) }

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
    val isAgentPane = remember(activePane) { isCodingAgentPane(activePane) }
    val composerOpen = showQuickKeyBar && resolvePromptComposerEnabled(isAgentPane, composerFlippedAt[activeBlockId])
    val activeDraft = composerDrafts[activeBlockId].orEmpty()
    val canSwipeBack = swipeBackState != null && !hasOpenModal
    // Track settled zoom and the pane currently returning from zoom so sibling views stay mounted without flicker.
    var settledZoomId by remember { mutableStateOf(zoomedBlockId) }
    var unzoomingBlockId by remember { mutableStateOf<String?>(null) }
    var lastZoomedId by remember { mutableStateOf(zoomedBlockId) }
    LaunchedEffect(zoomedBlockId) {
        if (zoomedBlockId == null && lastZoomedId != null) {
            settledZoomId = null
            unzoomingBlockId = lastZoomedId
        } else if (zoomedBlockId != null) {
            unzoomingBlockId = null
        }
        lastZoomedId = zoomedBlockId
    }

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

    TerminalChromeTheme(palette) {
        val chrome = MaterialTheme.colorScheme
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
                .background(chrome.surfaceContainer)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val activeSelection = selectedText
                if (activeSelection != null) {
                    val lineCount = activeSelection.count { it == '\n' } + 1
                    val selectionLabel = if (lineCount > 1) {
                        "$lineCount lines"
                    } else {
                        "${activeSelection.length} ${if (activeSelection.length == 1) "char" else "chars"}"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(chrome.surfaceContainerHigh)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                selectionSurfaceRef?.clearSelection()
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear selection",
                                tint = chrome.onSurface,
                            )
                        }
                        Text(
                            text = selectionLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = chrome.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                        TextButton(
                            onClick = {
                                copyToClipboard(context, activeSelection)
                                haptics.confirm()
                                onCopiedToast("Copied selection")
                                selectionSurfaceRef?.clearSelection()
                            },
                            modifier = Modifier.heightIn(min = 48.dp).padding(end = 4.dp),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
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
                            .padding(horizontal = 4.dp, vertical = 2.dp),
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
                                    tint = chrome.onSurface,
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
                                    tint = chrome.onSurface,
                                )
                            }
                        } else {
                            Spacer(Modifier.width(8.dp))
                        }

                        val streamDesc = when (streamState) {
                            StreamState.Live -> "Live"
                            StreamState.Connecting, StreamState.LoadingSnapshot, is StreamState.Reconnecting -> "Connecting"
                            StreamState.PaneClosed, is StreamState.Error, StreamState.Idle -> "Disconnected"
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(onClickLabel = "Tabs and actions") {
                                    haptics.tap()
                                    showWorkspaceSheet = true
                                }
                                .padding(horizontal = 8.dp),
                        ) {
                            PaneMap(
                                panes = tiledPanes,
                                focusedBlockId = activeBlockId,
                                modifier = Modifier.semantics { contentDescription = "Stream status: $streamDesc" },
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = (if (hasSplits) activePane?.displayTitle else null) ?: window?.displayTitle ?: "Terminal",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = chrome.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val position = when {
                                    hasSplits -> "Pane ${activePaneIndex + 1} of ${tiledPanes.size}"
                                    session != null && session.windows.size > 1 -> {
                                        val tabIndex = session.windows.indexOfFirst { it.windowId == window?.windowId }
                                        if (tabIndex >= 0) "Tab ${tabIndex + 1} of ${session.windows.size}" else null
                                    }
                                    else -> null
                                }
                                val sub = listOfNotNull(position, session?.displayTitle).joinToString(" in ")
                                if (sub.isNotEmpty()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = chrome.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = chrome.onSurfaceVariant,
                                modifier = Modifier.padding(start = 2.dp).size(18.dp),
                            )
                        }

                        if (hasSplits) {
                            IconButton(
                                onClick = {
                                    haptics.switchPane()
                                    onToggleZoom(activeBlockId)
                                },
                            ) {
                                Icon(
                                    imageVector = if (isZoomed) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                    contentDescription = if (isZoomed) "Show all splits" else "Zoom pane full screen",
                                    tint = chrome.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                haptics.confirm()
                                if (isOwned) controller.releaseOwnership() else controller.takeOwnership()
                            },
                        ) {
                            Crossfade(isOwned, label = "owner") { owned ->
                                Icon(
                                    imageVector = if (owned) Icons.Outlined.Smartphone else Icons.Outlined.DesktopMac,
                                    contentDescription = if (owned) {
                                        "Terminal sized for phone. Tap to release control to desk."
                                    } else {
                                        "Terminal sized for desk. Tap to take over on phone."
                                    },
                                    tint = chrome.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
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
                                tint = chrome.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                if (uploadProgress != null) {
                    LinearProgressIndicator(
                        progress = { uploadProgress.fraction.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds(),
                ) {
                    val density = LocalDensity.current
                    val scope = rememberCoroutineScope()
                    val viewportWidthPx = constraints.maxWidth.coerceAtLeast(1)
                    val gapPx = with(density) { 2.dp.roundToPx() }
                    val imeOverlap = WindowInsets.ime.exclude(WindowInsets.navigationBars)
                    val isImeOpen by remember(imeOverlap, density) {
                        derivedStateOf { imeOverlap.getBottom(density) > 0 }
                    }
                    val rememberedFullH = remember { IntArray(1) }
                    var fullHeightPx by remember { mutableIntStateOf(0) }
                    val layoutHeightPx = if (fullHeightPx > 0) fullHeightPx else constraints.maxHeight.coerceAtLeast(1)
                    val panes = if (hasSplits) tiledPanes else listOf(PaneInfo(blockId = activeBlockId))
                    val paneLayout = remember(panes, viewportWidthPx, layoutHeightPx, density) {
                        with(density) {
                            arrangePanes(panes.map { it.rect }, viewportWidthPx.toDp().value, layoutHeightPx.toDp().value)
                        }
                    }
                    val rects = paneLayout.rects
                    val canvasWidthPx = with(density) { paneLayout.canvasWidthDp.dp.roundToPx() }.coerceAtLeast(viewportWidthPx)
                    val tabMaxScrollPx = (canvasWidthPx - viewportWidthPx).coerceAtLeast(0).toFloat()

                    val scrollIndicatorPing = remember { Channel<Unit>(Channel.CONFLATED) }
                    var preferPaneIndicator by remember(window?.windowId) { mutableStateOf(false) }
                    val tabScroll = remember(window?.windowId) {
                        HorizontalScrollState {
                            preferPaneIndicator = false
                            scrollIndicatorPing.trySend(Unit)
                        }
                    }
                    val activePaneScroll = remember(window?.windowId) {
                        HorizontalScrollState {
                            preferPaneIndicator = true
                            scrollIndicatorPing.trySend(Unit)
                        }
                    }
                    var autoRevealJob by remember(window?.windowId) { mutableStateOf<Job?>(null) }
                    SideEffect {
                        tabScroll.updateBounds(tabMaxScrollPx, viewportWidthPx.toFloat())
                    }
                    var showHorizontalIndicator by remember { mutableStateOf(false) }
                    LaunchedEffect(scrollIndicatorPing) {
                        scrollIndicatorPing.receiveAsFlow().collectLatest {
                            showHorizontalIndicator = true
                            delay(1_100L)
                            showHorizontalIndicator = false
                        }
                    }
                    val tabCanScroll = !isZoomed && tabMaxScrollPx > 0.5f
                    LaunchedEffect(window?.windowId, tabCanScroll) {
                        if (tabCanScroll) scrollIndicatorPing.trySend(Unit)
                    }
                    LaunchedEffect(activeBlockId, activeSurfaceRef) {
                        val surface = activeSurfaceRef ?: return@LaunchedEffect
                        activePaneScroll.sync(
                            scroll = surface.currentHorizontalScrollPx,
                            maxScroll = surface.maxHorizontalScrollPx,
                            viewportWidth = surface.width.toFloat(),
                            notify = false,
                        )
                    }
                    LaunchedEffect(window?.windowId, activeBlockId, rects, canvasWidthPx, viewportWidthPx, isZoomed) {
                        if (isZoomed || tabMaxScrollPx <= 0.5f) return@LaunchedEffect
                        val paneRect = rects.getOrNull(activePaneIndex) ?: return@LaunchedEffect
                        val paneLeft = paneRect.x * (canvasWidthPx + gapPx)
                        val paneRight = (paneLeft + paneRect.w * (canvasWidthPx + gapPx) - gapPx).coerceAtLeast(paneLeft)
                        val target = scrollTargetToRevealPane(
                            currentScrollPx = tabScroll.scrollPx,
                            paneLeftPx = paneLeft,
                            paneRightPx = paneRight,
                            viewportWidthPx = viewportWidthPx.toFloat(),
                            maxScrollPx = tabMaxScrollPx,
                        )
                        if (abs(target - tabScroll.scrollPx) > 1f) {
                            tabScroll.stopFling()
                            autoRevealJob?.cancel()
                            val start = tabScroll.scrollPx
                            autoRevealJob = scope.launch {
                                animate(
                                    initialValue = start,
                                    targetValue = target,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 460f,
                                    ),
                                ) { value, _ ->
                                    tabScroll.snapTo(value)
                                }
                            }
                        }
                    }

                    val focusedBounds = if (isZoomed && activeBlockId == zoomedBlockId) {
                        RectFraction.Full
                    } else {
                        rects.getOrElse(activePaneIndex) { RectFraction.Full }
                    }

                    // Debounce transient cursor hides during TUI repaints so the slide never twitches.
                    var stableCursorVisible by remember(activeBlockId) { mutableStateOf(cursorState?.cursorVisible ?: true) }
                    LaunchedEffect(activeBlockId, cursorState?.cursorVisible) {
                        val vis = cursorState?.cursorVisible ?: return@LaunchedEffect
                        if (vis) {
                            stableCursorVisible = true
                        } else {
                            delay(80L)
                            stableCursorVisible = false
                        }
                    }
                    var lastPaneAnchorY by remember(activeBlockId) { mutableStateOf<Float?>(null) }
                    val holdAnchor = cursorState?.let { it.isScrolledBack || (!it.cursorVisible && stableCursorVisible) } == true
                    val rawAnchorY = imeAnchorY(
                        fullHeightPx = layoutHeightPx.toFloat(),
                        paneBounds = focusedBounds,
                        cursorRow = cursorState?.cursorY ?: 0,
                        cursorVisible = cursorState?.cursorVisible == true,
                        rowCount = cursorState?.rows ?: 0,
                        cellHeightPx = activeSurfaceRef?.cellHeightPx ?: 0f,
                        topPaddingPx = activeSurfaceRef?.contentTopPaddingPx ?: 0f,
                        holdAnchorY = if (holdAnchor) lastPaneAnchorY else null,
                    )
                    val anchorAnim = remember { Animatable(0f) }
                    var lastAnchorFullH by remember { mutableIntStateOf(0) }
                    LaunchedEffect(activeBlockId, rawAnchorY, layoutHeightPx) {
                        if (layoutHeightPx <= 0) return@LaunchedEffect
                        if (!holdAnchor) lastPaneAnchorY = rawAnchorY
                        val heightChanged = lastAnchorFullH != layoutHeightPx
                        lastAnchorFullH = layoutHeightPx
                        if (heightChanged || !isImeOpen) {
                            anchorAnim.snapTo(rawAnchorY)
                        } else {
                            anchorAnim.animateTo(
                                targetValue = rawAnchorY,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = 420f,
                                ),
                            )
                        }
                    }

                    // Keep the terminal measured at its full non-IME height and scrollable width, sliding it in placement only.
                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val imePx = imeOverlap.getBottom(this)
                                val visibleH = constraints.maxHeight
                                val fullH = if (visibleH > 0) {
                                    (visibleH + imePx).also { rememberedFullH[0] = it }
                                } else {
                                    rememberedFullH[0].coerceAtLeast(1)
                                }
                                val slidePx = imeSlideOffsetPx(anchorAnim.value, visibleH, imePx)
                                val scrollX = tabScroll.scrollPx.coerceIn(0f, tabMaxScrollPx).roundToInt()
                                val placeable = measurable.measure(Constraints.fixed(canvasWidthPx, fullH))
                                layout(constraints.maxWidth, visibleH) {
                                    placeable.place(-scrollX, -slidePx)
                                }
                            }
                            .onSizeChanged { fullHeightPx = it.height }
                            .hazeSource(terminalHaze)
                            .background(chrome.surfaceContainer),
                    ) {
                        val previousRects = remember(window?.windowId) { mutableMapOf<String, RectFraction>() }
                        val previousSnapshot = remember(panes, rects, paneControllers.keys) { previousRects.toMap() }
                        val renderedRects = mutableMapOf<String, RectFraction>()

                        panes.forEachIndexed { index, pane ->
                            val id = pane.blockId
                            val isZoomedPane = isZoomed && id == zoomedBlockId
                            val isBackgroundUnderZoom = isZoomed && !isZoomedPane
                            val isCoveredByZoom = isBackgroundUnderZoom && settledZoomId == zoomedBlockId
                            val isElevatedPane = hasSplits && (isZoomedPane || (!isZoomed && id == unzoomingBlockId))
                            // Single pane falls back to active controller until its own is created.
                            val paneCtrl = paneControllers[id] ?: controller.takeIf { !hasSplits } ?: return@forEachIndexed
                            renderedRects[id] = rects[index]
                            val isFocusedPane = id == activeBlockId
                            val targetBounds = if (isZoomedPane) {
                                zoomedViewportBounds(tabScroll.scrollPx, viewportWidthPx, canvasWidthPx, gapPx)
                            } else {
                                rects[index]
                            }
                            val initialBounds = if (previousSnapshot.isNotEmpty() && id !in previousSnapshot) {
                                splitEntryRect(targetBounds, previousSnapshot.values)
                            } else {
                                targetBounds
                            }

                            key(id) {
                                TerminalPaneTile(
                                    controller = paneCtrl,
                                    palette = palette,
                                    fontSizeSp = fontSizeSp,
                                    cursorShape = cursorShape,
                                    isFocused = isFocusedPane,
                                    canZoom = hasSplits,
                                    canSwipeBack = canSwipeBack,
                                    showFocusChrome = hasSplits && !isZoomed,
                                    isReceded = isBackgroundUnderZoom,
                                    isHiddenUnderZoom = isCoveredByZoom,
                                    elevate = isElevatedPane,
                                    splitPreviewDir = splitPreview?.takeIf { it.first == id }?.second,
                                    onSurfaceAttached = { view ->
                                        if (isFocusedPane) activeSurfaceRef = view
                                    },
                                    onTouchInteraction = {
                                        armedCloseBlockId = null
                                        tabScroll.stopFling()
                                        autoRevealJob?.cancel()
                                    },
                                    onTapToType = {
                                        if (isFocusedPane && composerOpen) {
                                            composerEditRef?.focusAndShowKeyboard()
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                    onSwipeBackDrag = { swipeBackState?.dragTo(it) },
                                    onSwipeBackEnd = { swipeBackState?.endDrag(it) },
                                    onSwipeBackCancel = { swipeBackState?.cancelDrag() },
                                    canTabScroll = { dir -> !isZoomed && tabScroll.canScroll(dir) },
                                    onTabHorizontalScroll = { delta ->
                                        if (isZoomed) {
                                            0f
                                        } else {
                                            autoRevealJob?.cancel()
                                            tabScroll.consumeDelta(delta)
                                        }
                                    },
                                    onHorizontalFlingStart = { cancel -> tabScroll.registerFling(cancel) },
                                    onHorizontalScrollChanged = { scrollPx, maxScrollPx, paneWidthPx, fromUser ->
                                        if (isFocusedPane) {
                                            val hadMax = activePaneScroll.maxScrollPx
                                            activePaneScroll.sync(scrollPx, maxScrollPx, paneWidthPx, notify = fromUser)
                                            // Only hint horizontal pan automatically for desk-sized panes; phone-owned panes are mid-resize.
                                            if (!isOwned && hadMax <= 0.5f && maxScrollPx > 0.5f) {
                                                preferPaneIndicator = true
                                                scrollIndicatorPing.trySend(Unit)
                                            }
                                        }
                                    },
                                    onFocused = { onFocusPane(id) },
                                    onDoubleTapZoom = { onToggleZoom(id) },
                                    onSplitPreview = { dir ->
                                        splitPreview = dir?.let { id to it }
                                    },
                                    onSplitCommit = { dir ->
                                        splitPreview = null
                                        onSplitPane(dir, id)
                                    },
                                    onFontSizeChanged = { next ->
                                        showZoomHud = true
                                        onFontSizeChange(next)
                                    },
                                    onLinkLongPressed = { url -> longPressedUrl = url },
                                    onSelectionChanged = { view, txt ->
                                        if (txt != null) {
                                            if (selectionSurfaceRef != null && selectionSurfaceRef !== view) {
                                                selectionSurfaceRef?.clearSelection()
                                            }
                                            selectionSurfaceRef = view
                                            selectedText = txt
                                        } else if (selectionSurfaceRef === view || selectionSurfaceRef == null) {
                                            selectionSurfaceRef = null
                                            selectedText = null
                                        }
                                    },
                                    consumeModifiers = { consumeModifiers() },
                                    closeOverlay = {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = hasSplits && !isZoomed && isFocusedPane,
                                            enter = fadeIn(),
                                            exit = fadeOut(),
                                            modifier = Modifier.align(Alignment.TopEnd),
                                        ) {
                                            val isArmedClose = armedCloseBlockId == id
                                            SplitCloseChip(
                                                paneTitle = pane.displayTitle,
                                                isFocusedPane = isFocusedPane,
                                                isArmed = isArmedClose,
                                                onTap = {
                                                    if (isArmedClose) {
                                                        haptics.confirm()
                                                        armedCloseBlockId = null
                                                        onClosePane(id)
                                                    } else {
                                                        haptics.tick()
                                                        armedCloseBlockId = id
                                                    }
                                                },
                                            )
                                        }
                                    },
                                    bounds = targetBounds,
                                    initialBounds = initialBounds,
                                    onBoundsSettled = {
                                        if (isZoomedPane) settledZoomId = id
                                        if (unzoomingBlockId == id) unzoomingBlockId = null
                                    },
                                )
                            }
                        }
                        SideEffect {
                            previousRects.clear()
                            previousRects.putAll(renderedRects)
                        }
                    }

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
                                    baseColor = chrome.surfaceContainerHigh,
                                    isDark = palette.isDark,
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
                                    color = chrome.onSurface,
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
                                baseColor = chrome.surfaceContainerHigh,
                                isDark = palette.isDark,
                            ),
                        ) {
                            Text(
                                text = "${fontSizeSp.roundToInt()} sp, $gridLabel",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = mono),
                                color = chrome.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isScrolledBack,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { it / 2 },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .frostedOverlay(
                                    hazeState = terminalHaze,
                                    baseColor = chrome.primaryContainer,
                                    isDark = palette.isDark,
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

                    val indicatorState = if (preferPaneIndicator && activePaneScroll.maxScrollPx > 0.5f) {
                        activePaneScroll
                    } else if (tabCanScroll) {
                        tabScroll
                    } else {
                        activePaneScroll
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showHorizontalIndicator && (tabCanScroll || activePaneScroll.maxScrollPx > 0.5f),
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(260)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        val thumbColor = chrome.onSurface.copy(alpha = 0.32f)
                        Canvas(modifier = Modifier.fillMaxWidth().height(3.dp)) {
                            val maxScroll = indicatorState.maxScrollPx
                            val viewW = indicatorState.viewportWidthPx
                            if (maxScroll <= 0.5f || viewW <= 0f) return@Canvas
                            val contentW = viewW + maxScroll
                            val thumbW = (size.width * (viewW / contentW)).coerceIn(24.dp.toPx(), size.width)
                            val fraction = (indicatorState.scrollPx / maxScroll).coerceIn(0f, 1f)
                            val left = fraction * (size.width - thumbW)
                            drawRoundRect(
                                color = thumbColor,
                                topLeft = Offset(left, 0f),
                                size = Size(thumbW, size.height),
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = showCtrlChords && showQuickKeyBar) {
                    CtrlChordRow(
                        onChord = { ch ->
                            haptics.confirm()
                            controller.sendInput(TerminalKeyEncoder.encodeControlChord(ch))
                            ctrlState = ModifierState.OFF
                        },
                        onDismiss = { showCtrlChords = false },
                    )
                }

                AnimatedVisibility(visible = composerOpen) {
                    PromptComposerBar(
                        draft = activeDraft,
                        onDraftChange = { next ->
                            if (next.isEmpty()) composerDrafts.remove(activeBlockId) else composerDrafts[activeBlockId] = next
                        },
                        onSend = { submit ->
                            val text = composerDrafts[activeBlockId].orEmpty()
                            if (text.isNotBlank()) {
                                if (submit) haptics.confirm() else haptics.longPress()
                                composerDrafts.remove(activeBlockId)
                                controller.sendPaste(text, submit = submit)
                            }
                        },
                        onEditTextAttached = { edit -> composerEditRef = edit },
                    )
                }

                if (showQuickKeyBar) {
                    QuickKeyBar(
                        ctrlState = ctrlState,
                        altState = altState,
                        composerActive = composerOpen,
                        onToggleComposer = {
                            val wasKeyboardVisible = activeSurfaceRef?.isKeyboardVisible() == true
                            val nextEnabled = !composerOpen
                            haptics.tick()
                            if (composerFlippedAt[activeBlockId] == isAgentPane) {
                                composerFlippedAt.remove(activeBlockId)
                            } else {
                                composerFlippedAt[activeBlockId] = isAgentPane
                            }
                            if (nextEnabled) {
                                pendingFocusComposer = true
                            } else {
                                pendingFocusComposer = false
                                composerEditRef?.clearFocus()
                                if (wasKeyboardVisible) {
                                    activeSurfaceRef?.showKeyboard()
                                } else {
                                    activeSurfaceRef?.requestFocus()
                                }
                            }
                        },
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
    }

    if (showWorkspaceSheet && session != null) {
        WorkspaceActionSheet(
            session = session,
            activeWindowId = window?.windowId,
            activeBlockId = activeBlockId,
            hasSplits = hasSplits,
            isZoomed = isZoomed,
            isOwned = isOwned,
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

    longPressedUrl?.let { url ->
        ModalBottomSheet(
            onDismissRequest = { longPressedUrl = null },
            shape = RexSheetShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            scrimColor = sheetScrimColor(),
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
                        shape = MaterialTheme.shapes.medium,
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
                        shape = MaterialTheme.shapes.medium,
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
    isReceded: Boolean,
    isHiddenUnderZoom: Boolean,
    elevate: Boolean,
    splitPreviewDir: SplitDirection?,
    onSurfaceAttached: (TerminalSurfaceView) -> Unit,
    onTouchInteraction: () -> Unit,
    onTapToType: () -> Boolean,
    onSwipeBackDrag: (Float) -> Unit,
    onSwipeBackEnd: (Float) -> Unit,
    onSwipeBackCancel: () -> Unit,
    canTabScroll: (Int) -> Boolean,
    onTabHorizontalScroll: (Float) -> Float,
    onHorizontalFlingStart: (() -> Unit) -> Unit,
    onHorizontalScrollChanged: (scrollPx: Float, maxScrollPx: Float, viewportWidthPx: Float, fromUser: Boolean) -> Unit,
    onFocused: () -> Unit,
    onDoubleTapZoom: () -> Unit,
    onSplitPreview: (SplitDirection?) -> Unit,
    onSplitCommit: (SplitDirection) -> Unit,
    onFontSizeChanged: (Float) -> Unit,
    onLinkLongPressed: (String) -> Unit,
    onSelectionChanged: (TerminalSurfaceView, String?) -> Unit,
    consumeModifiers: () -> Pair<Boolean, Boolean>,
    bounds: RectFraction,
    initialBounds: RectFraction,
    onBoundsSettled: () -> Unit,
    closeOverlay: @Composable BoxScope.() -> Unit,
) {
    val haptics = LocalRexHaptics.current
    var surfaceView by remember { mutableStateOf<TerminalSurfaceView?>(null) }
    val primary = MaterialTheme.colorScheme.primary
    val paneSpring = remember { spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f) }
    val borderColor by animateColorAsState(
        targetValue = primary.copy(alpha = if (showFocusChrome && isFocused) 0.6f else 0f),
        label = "pane_focus",
    )
    val cornerRadius by animateDpAsState(
        targetValue = if (showFocusChrome) 6.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
        label = "pane_corner",
    )
    val elevationDp by animateDpAsState(
        targetValue = if (elevate) 14.dp else 0.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
        label = "pane_shadow",
    )
    val recededScale by animateFloatAsState(
        targetValue = if (isReceded) 0.96f else 1f,
        animationSpec = paneSpring,
        label = "pane_recede_scale",
    )
    val recededAlpha by animateFloatAsState(
        targetValue = when {
            isHiddenUnderZoom -> 0f
            isReceded -> 0.45f
            else -> 1f
        },
        animationSpec = paneSpring,
        label = "pane_recede_alpha",
    )
    var lastPreviewDir by remember { mutableStateOf(splitPreviewDir) }
    if (splitPreviewDir != null) lastPreviewDir = splitPreviewDir

    LaunchedEffect(controller, surfaceView) {
        val view = surfaceView ?: return@LaunchedEffect
        controller.frame.collect { frame ->
            view.updateFrame(frame)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = Modifier
            .animatedPaneBounds(
                target = bounds,
                initial = initialBounds,
                elevate = elevate,
                decoration = Modifier
                    .graphicsLayer {
                        scaleX = recededScale
                        scaleY = recededScale
                        alpha = recededAlpha
                    }
                    .then(if (elevationDp > 0.dp) Modifier.shadow(elevationDp, shape) else Modifier)
                    .clip(shape)
                    .background(Color(palette.background))
                    .drawWithContent {
                        drawContent()
                        val stroke = 1.5.dp.toPx()
                        val radius = (cornerRadius - 1.dp).coerceAtLeast(0.dp).toPx()
                        drawRoundRect(
                            color = borderColor,
                            topLeft = Offset(stroke / 2, stroke / 2),
                            size = Size(size.width - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(radius),
                            style = Stroke(stroke),
                        )
                    },
                onSettled = onBoundsSettled,
            ),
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
                    view.onScrollWheelMouse = { up, col, row, count ->
                        controller.deferVerticalResizeForScroll()
                        controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row).repeat(count))
                    }
                    view.onFontSizeChanged = onFontSizeChanged
                    view.onPaneFocused = onFocused
                    view.onDoubleTapZoom = onDoubleTapZoom
                    view.onSplitGesturePreview = onSplitPreview
                    view.onSplitGestureCommit = onSplitCommit
                    view.onLinkLongPressed = onLinkLongPressed
                    view.onSelectionChanged = { txt -> onSelectionChanged(view, txt) }
                    view.onTouchInteraction = onTouchInteraction
                    view.onTapToType = onTapToType
                    view.onSwipeBackDrag = onSwipeBackDrag
                    view.onSwipeBackEnd = onSwipeBackEnd
                    view.onSwipeBackCancel = onSwipeBackCancel
                    view.canTabScrollProvider = canTabScroll
                    view.onTabHorizontalScroll = onTabHorizontalScroll
                    view.onHorizontalFlingStart = onHorizontalFlingStart
                    view.onHorizontalScrollChanged = onHorizontalScrollChanged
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
                view.onScrollWheelMouse = { up, col, row, count ->
                    controller.deferVerticalResizeForScroll()
                    controller.sendInput(TerminalKeyEncoder.encodeSgrMouseWheel(up, col, row).repeat(count))
                }
                view.onFontSizeChanged = onFontSizeChanged
                view.onPaneFocused = onFocused
                view.onDoubleTapZoom = onDoubleTapZoom
                view.onSplitGesturePreview = onSplitPreview
                view.onSplitGestureCommit = onSplitCommit
                view.onLinkLongPressed = onLinkLongPressed
                view.onSelectionChanged = { txt -> onSelectionChanged(view, txt) }
                view.onTouchInteraction = onTouchInteraction
                view.onTapToType = onTapToType
                view.onSwipeBackDrag = onSwipeBackDrag
                view.onSwipeBackEnd = onSwipeBackEnd
                view.onSwipeBackCancel = onSwipeBackCancel
                view.canTabScrollProvider = canTabScroll
                view.onTabHorizontalScroll = onTabHorizontalScroll
                view.onHorizontalFlingStart = onHorizontalFlingStart
                view.onHorizontalScrollChanged = onHorizontalScrollChanged
                view.hyperlinkLookup = { col, row -> controller.hyperlinkAt(col, row) }
                view.kittyBitmapLookup = { id -> controller.getOrLoadKittyBitmap(id) }
                view.modifierConsumer = consumeModifiers
            },
            modifier = Modifier.fillMaxSize(),
        )

        closeOverlay()

        androidx.compose.animation.AnimatedVisibility(
            visible = splitPreviewDir != null,
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.96f, animationSpec = tween(140)),
            exit = fadeOut(tween(120)),
            modifier = Modifier.fillMaxSize(),
        ) {
            lastPreviewDir?.let { dir ->
                SplitGesturePreviewOverlay(
                    direction = dir,
                    accent = primary,
                )
            }
        }
    }
}

@Composable
private fun SplitCloseChip(
    paneTitle: String,
    isFocusedPane: Boolean,
    isArmed: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.86f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "split_close_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isArmed) {
            MaterialTheme.colorScheme.onError
        } else if (isFocusedPane) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "split_close_fg",
    )
    val interactionSource = remember { MutableInteractionSource() }

    // 48dp TopEnd hit area so the armed pill expands leftward without jumping.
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
            .padding(top = 6.dp, end = 6.dp),
    ) {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = containerColor,
            modifier = Modifier
                .height(26.dp)
                .widthIn(min = 26.dp)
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
                    size = Size(midX, size.height),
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
                    size = Size(size.width, midY),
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
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                SplitGlyph(direction, MaterialTheme.colorScheme.onPrimaryContainer)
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
    onChord: (Char) -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 6.dp, end = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyGroup {
            for (ch in "cdzlraew") Key("^${ch.uppercase()}", onClick = { onChord(ch) })
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Rounded.Close, contentDescription = "Close Ctrl chords", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun QuickKeyBar(
    ctrlState: ModifierState,
    altState: ModifierState,
    composerActive: Boolean,
    onToggleComposer: () -> Unit,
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
            .horizontalScroll(rememberScrollState())
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KeyGroup {
            Key("esc", onClick = { onQuickKey(QuickKey.ESC) })
            Key("tab", onClick = { onQuickKey(QuickKey.TAB) })
            Key("^C", onClick = onCtrlC)
        }
        KeyGroup {
            Key(
                label = if (composerActive) "Disable prompt composer" else "Enable prompt composer",
                icon = Icons.Rounded.Spellcheck,
                onClick = onToggleComposer,
                state = if (composerActive) ModifierState.LOCKED else ModifierState.OFF,
            )
        }
        KeyGroup {
            Key("ctrl", onClick = onTapCtrl, onLongClick = onLongPressCtrl, state = ctrlState)
            Key("alt", onClick = onTapAlt, onLongClick = onLongPressAlt, state = altState)
        }
        KeyGroup {
            Key("Left", Icons.AutoMirrored.Rounded.KeyboardArrowLeft, onClick = { onQuickKey(QuickKey.LEFT) })
            Key("Down", Icons.Rounded.KeyboardArrowDown, onClick = { onQuickKey(QuickKey.DOWN) })
            Key("Up", Icons.Rounded.KeyboardArrowUp, onClick = { onQuickKey(QuickKey.UP) })
            Key("Right", Icons.AutoMirrored.Rounded.KeyboardArrowRight, onClick = { onQuickKey(QuickKey.RIGHT) })
        }
        KeyGroup {
            for (literal in listOf("/", "-", "|", "~")) Key(literal, onClick = { onLiteral(literal) })
        }
        KeyGroup {
            Key("Paste", Icons.Outlined.ContentPaste, onClick = onPaste)
            Key("Return", Icons.AutoMirrored.Rounded.KeyboardReturn, onClick = { onLiteral("\r") })
        }
    }
}

@Composable
private fun KeyGroup(content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        modifier = Modifier.clip(MaterialTheme.shapes.medium),
        content = content,
    )
}

@Composable
private fun Key(
    label: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    state: ModifierState = ModifierState.OFF,
) {
    val colors = MaterialTheme.colorScheme
    val active = state != ModifierState.OFF
    val container by animateColorAsState(if (active) colors.primary else colors.surfaceContainerHigh, label = "key_bg")
    val content by animateColorAsState(if (active) colors.onPrimary else colors.onSurface, label = "key_fg")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 42.dp)
            .background(container)
            // Omit onDoubleClick so single taps do not wait 300ms.
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(20.dp))
        } else {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = LocalMonoFontFamily.current,
                    fontWeight = FontWeight.Normal,
                ),
                color = content,
            )
        }
        if (state == ModifierState.LOCKED) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 7.dp)
                    .size(width = 16.dp, height = 2.dp)
                    .background(content)
                    .semantics { contentDescription = "Locked" },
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
    val hasClose = session.windows.size > 1
    var showGestures by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RexSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = sheetScrimColor(),
    ) {
        if (showGestures) {
            GestureList()
            return@ModalBottomSheet
        }
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = session.displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCreateWindow, shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New tab")
                }
            }

            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                items(session.windows, key = { it.windowId }) { win ->
                    TabRow(
                        window = win,
                        isSelected = win.windowId == activeWindowId,
                        onClick = { onSelectWindow(win) },
                        modifier = Modifier.animateItem(),
                        trailing = {
                            if (hasClose) {
                                IconButton(onClick = { onCloseWindow(win.windowId) }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Close tab ${win.displayTitle}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            val ink = MaterialTheme.colorScheme.onSurface
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                SheetAction("Split right", { onSplit(SplitDirection.RIGHT) }) { SplitGlyph(SplitDirection.RIGHT, ink) }
                SheetAction("Split down", { onSplit(SplitDirection.DOWN) }) { SplitGlyph(SplitDirection.DOWN, ink) }
                if (hasSplits) {
                    SheetAction(if (isZoomed) "Show all" else "Zoom", onToggleZoom) {
                        Icon(
                            imageVector = if (isZoomed) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                SheetAction(if (isOwned) "To desk" else "To phone", onToggleOwnership) {
                    Icon(
                        imageVector = if (isOwned) Icons.Outlined.DesktopMac else Icons.Outlined.Smartphone,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
                SheetAction("Send file", onUpload) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                if (activeBlockId.isNotBlank()) {
                    TextButton(
                        onClick = onCloseActivePane,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text("Close current pane")
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { showGestures = true },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                ) {
                    Text("Gestures")
                }
            }
        }
    }
}

private val TerminalGestures = listOf(
    "Swipe right" to "Go back to your sessions (scrolls left first on wide layouts)",
    "Swipe left or right on wide layouts" to "Scroll across narrow splits or wide panes",
    "Double-tap a pane" to "Zoom it, or show every split again",
    "Swipe right or down with two fingers" to "Split the pane in that direction",
    "Pinch" to "Change the text size",
    "Long-press" to "Select text, or open a link",
    "Double-tap ctrl" to "Keep it on until you tap it again",
    "Hold ctrl" to "Pick from common shortcuts",
)

@Composable
private fun GestureList() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
    ) {
        Text("Gestures", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
        for ((gesture, effect) in TerminalGestures) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(gesture, style = MaterialTheme.typography.bodyLarge)
                Text(effect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun RowScope.SheetAction(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.height(22.dp)) { icon() }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
