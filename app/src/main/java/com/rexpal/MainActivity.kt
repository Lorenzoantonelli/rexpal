package com.rexpal

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rexpal.haptics.LocalRexHaptics
import com.rexpal.haptics.ProvideRexHaptics
import com.rexpal.terminal.TerminalPalettes
import com.rexpal.ui.AboutScreen
import com.rexpal.ui.AppScreen
import com.rexpal.ui.HubScreen
import com.rexpal.ui.RexPalViewModel
import com.rexpal.ui.SettingsScreen
import com.rexpal.ui.SwipeBackCardHost
import com.rexpal.ui.TerminalWorkspaceScreen
import com.rexpal.ui.theme.RexPalTheme

class MainActivity : ComponentActivity() {
    private val viewModel: RexPalViewModel by viewModels()
    private var stoppedAt: Long? = null

    private fun hideSoftKeyboard() {
        currentFocus?.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    override fun onResume() {
        super.onResume()
        val awayMs = stoppedAt?.let { SystemClock.elapsedRealtime() - it }
        stoppedAt = null
        viewModel.onAppResumed(awayMs)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            stoppedAt = SystemClock.elapsedRealtime()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                if (!ValueAnimator.areAnimatorsEnabled()) {
                    splashView.remove()
                } else {
                    splashView.animate()
                        .alpha(0f)
                        .setDuration(160L)
                        .withEndAction { splashView.remove() }
                        .start()
                }
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsState()
            val snapshots by viewModel.hostSnapshots.collectAsState()
            val collapsedHostIds by viewModel.collapsedHostIds.collectAsState()
            val tailscaleStatus by viewModel.tailscaleStatus.collectAsState()
            val screen by viewModel.currentScreen.collectAsState()
            val activeTarget by viewModel.activeTarget.collectAsState()
            val paneControllers by viewModel.paneControllers.collectAsState()
            val activeController by viewModel.activeController.collectAsState()
            val zoomedBlockId by viewModel.zoomedBlockId.collectAsState()
            val uploadProgress by viewModel.uploadProgress.collectAsState()

            RexPalTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
            ) { isDark ->
                LaunchedEffect(isDark) {
                    viewModel.updateAppDarkFlag(isDark)
                    val style = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }

                LaunchedEffect(screen) {
                    if (screen != AppScreen.TERMINAL) {
                        hideSoftKeyboard()
                    }
                }

                DisposableEffect(settings.keepScreenOn, screen) {
                    if (settings.keepScreenOn && screen == AppScreen.TERMINAL) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    onDispose {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(Unit) {
                    viewModel.snackbar.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                val activePalette = remember(settings.paletteId, isDark) {
                    TerminalPalettes.resolve(settings.paletteId, isDark)
                }

                ProvideRexHaptics(enabled = settings.hapticsEnabled) {
                    val haptics = LocalRexHaptics.current
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            // Phones in landscape are wide (>840dp) but compact in height; keep them on the compact layout so rotation never tears down the terminal.
                            val isExpanded = maxWidth >= 840.dp && maxHeight >= 480.dp
                            var sidebarExpanded by rememberSaveable { mutableStateOf(true) }
                            val showSettingsStack = screen == AppScreen.SETTINGS || screen == AppScreen.ABOUT

                            SwipeBackCardHost(
                                showForeground = showSettingsStack,
                                isDark = isDark,
                                swipeEnabled = screen == AppScreen.SETTINGS,
                                onCommitStart = { fromGesture ->
                                    if (fromGesture) haptics.confirm()
                                    hideSoftKeyboard()
                                },
                                onDismissed = { viewModel.navigateToHub() },
                                background = {
                                    if (isExpanded) {
                                        val showSidebar = sidebarExpanded || activeController == null
                                        val sidebarWidth = if (maxWidth >= 1000.dp) 340.dp else 312.dp
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .displayCutoutPadding(),
                                        ) {
                                            AnimatedVisibility(
                                                visible = showSidebar,
                                                enter = expandHorizontally(tween(200)) + fadeIn(tween(160)),
                                                exit = shrinkHorizontally(tween(180)) + fadeOut(tween(140)),
                                            ) {
                                                Row(modifier = Modifier.fillMaxHeight()) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(sidebarWidth)
                                                            .fillMaxHeight()
                                                            .statusBarsPadding(),
                                                    ) {
                                                        HubScreen(
                                                            snapshots = snapshots,
                                                            collapsedHostIds = collapsedHostIds,
                                                            tailscaleStatus = tailscaleStatus,
                                                            activeTarget = activeTarget,
                                                            isCompact = false,
                                                            onToggleHostCollapsed = viewModel::toggleHostCollapsed,
                                                            onOpenPane = viewModel::openPane,
                                                            onSaveHost = viewModel::saveHost,
                                                            onDeleteHost = viewModel::deleteHost,
                                                            onRetryHost = viewModel::retryHost,
                                                            onRefreshAll = viewModel::refreshAllHosts,
                                                            onCreateSession = viewModel::createSessionAndOpen,
                                                            onRenameSession = viewModel::renameSession,
                                                            onDestroySession = viewModel::destroySession,
                                                            onCreateWindow = viewModel::createWindowAndOpen,
                                                            onOpenSettings = viewModel::navigateToSettings,
                                                        )
                                                    }
                                                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                            ) {
                                                val ctrl = activeController
                                                val target = activeTarget
                                                if (ctrl != null && target != null) {
                                                    val session = viewModel.findSession(target.hostId, target.sessionId)
                                                    val win = viewModel.findWindow(target.hostId, target.sessionId, target.windowId)
                                                    TerminalWorkspaceScreen(
                                                        controller = ctrl,
                                                        paneControllers = paneControllers,
                                                        session = session,
                                                        window = win,
                                                        activeBlockId = target.blockId,
                                                        zoomedBlockId = zoomedBlockId,
                                                        palette = activePalette,
                                                        fontSizeSp = settings.fontSizeSp,
                                                        cursorShape = settings.cursorShape,
                                                        uploadProgress = uploadProgress,
                                                        showBackButton = false,
                                                        enablePredictiveBack = false,
                                                        alwaysShowQuickKeys = settings.alwaysShowQuickKeys,
                                                        isSidebarExpanded = showSidebar,
                                                        onToggleSidebar = { sidebarExpanded = !sidebarExpanded },
                                                        onBack = { viewModel.navigateToHub() },
                                                        onSelectPane = { wid, bid ->
                                                            viewModel.openPane(target.hostId, target.sessionId, wid, bid)
                                                        },
                                                        onFocusPane = viewModel::focusPane,
                                                        onToggleZoom = viewModel::toggleZoom,
                                                        onCreateWindow = { viewModel.createWindowAndOpen(target.hostId, target.sessionId) },
                                                        onCloseWindow = { wid -> viewModel.closeWindow(target.hostId, target.sessionId, wid) },
                                                        onSplitPane = { dir, anchor -> viewModel.splitActivePane(dir, anchor) },
                                                        onPaneSeen = viewModel::markPaneSeen,
                                                        onClosePane = { bid -> viewModel.closePane(target.hostId, target.sessionId, target.windowId, bid) },
                                                        onFontSizeChange = viewModel::setFontSize,
                                                        onUploadUri = viewModel::uploadFileUri,
                                                        onCopiedToast = viewModel::notifyUser,
                                                    )
                                                } else {
                                                    EmptyTabletTerminalPane()
                                                }
                                            }
                                        }
                                    } else {
                                        val ctrl = activeController
                                        val target = activeTarget
                                        val showTerminal = screen == AppScreen.TERMINAL && ctrl != null && target != null
                                        SwipeBackCardHost(
                                            showForeground = showTerminal,
                                            isDark = isDark,
                                            swipeEnabled = showTerminal,
                                            onCommitStart = { fromGesture ->
                                                if (fromGesture) haptics.confirm()
                                                hideSoftKeyboard()
                                            },
                                            onDismissed = { viewModel.navigateToHub() },
                                            background = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .statusBarsPadding(),
                                                ) {
                                                    HubScreen(
                                                        snapshots = snapshots,
                                                        collapsedHostIds = collapsedHostIds,
                                                        tailscaleStatus = tailscaleStatus,
                                                        activeTarget = activeTarget,
                                                        isCompact = true,
                                                        onToggleHostCollapsed = viewModel::toggleHostCollapsed,
                                                        onOpenPane = viewModel::openPane,
                                                        onSaveHost = viewModel::saveHost,
                                                        onDeleteHost = viewModel::deleteHost,
                                                        onRetryHost = viewModel::retryHost,
                                                        onRefreshAll = viewModel::refreshAllHosts,
                                                        onCreateSession = viewModel::createSessionAndOpen,
                                                        onRenameSession = viewModel::renameSession,
                                                        onDestroySession = viewModel::destroySession,
                                                        onCreateWindow = viewModel::createWindowAndOpen,
                                                        onOpenSettings = viewModel::navigateToSettings,
                                                    )
                                                }
                                            },
                                            foreground = { terminalSwipeState ->
                                                if (ctrl != null && target != null) {
                                                    val session = viewModel.findSession(target.hostId, target.sessionId)
                                                    val win = viewModel.findWindow(target.hostId, target.sessionId, target.windowId)
                                                    TerminalWorkspaceScreen(
                                                        controller = ctrl,
                                                        paneControllers = paneControllers,
                                                        session = session,
                                                        window = win,
                                                        activeBlockId = target.blockId,
                                                        zoomedBlockId = zoomedBlockId,
                                                        palette = activePalette,
                                                        fontSizeSp = settings.fontSizeSp,
                                                        cursorShape = settings.cursorShape,
                                                        uploadProgress = uploadProgress,
                                                        showBackButton = true,
                                                        enablePredictiveBack = true,
                                                        swipeBackState = terminalSwipeState,
                                                        alwaysShowQuickKeys = settings.alwaysShowQuickKeys,
                                                        onBack = { viewModel.navigateToHub() },
                                                        onSelectPane = { wid, bid ->
                                                            viewModel.openPane(target.hostId, target.sessionId, wid, bid)
                                                        },
                                                        onFocusPane = viewModel::focusPane,
                                                        onToggleZoom = viewModel::toggleZoom,
                                                        onCreateWindow = { viewModel.createWindowAndOpen(target.hostId, target.sessionId) },
                                                        onCloseWindow = { wid -> viewModel.closeWindow(target.hostId, target.sessionId, wid) },
                                                        onSplitPane = { dir, anchor -> viewModel.splitActivePane(dir, anchor) },
                                                        onPaneSeen = viewModel::markPaneSeen,
                                                        onClosePane = { bid -> viewModel.closePane(target.hostId, target.sessionId, target.windowId, bid) },
                                                        onFontSizeChange = viewModel::setFontSize,
                                                        onUploadUri = viewModel::uploadFileUri,
                                                        onCopiedToast = viewModel::notifyUser,
                                                    )
                                                }
                                            },
                                        )
                                    }
                                },
                                foreground = { settingsSwipeState ->
                                    SwipeBackCardHost(
                                        showForeground = screen == AppScreen.ABOUT,
                                        isDark = isDark,
                                        swipeEnabled = screen == AppScreen.ABOUT,
                                        onCommitStart = { fromGesture ->
                                            if (fromGesture) haptics.confirm()
                                        },
                                        onDismissed = { viewModel.navigateToSettings() },
                                        background = {
                                            SettingsScreen(
                                                settings = settings,
                                                appIsDark = isDark,
                                                tailscaleStatus = tailscaleStatus,
                                                swipeBackState = settingsSwipeState,
                                                onBack = { viewModel.navigateToHub() },
                                                onOpenAbout = { viewModel.navigateToAbout() },
                                                onThemeMode = viewModel::setThemeMode,
                                                onDynamicColor = viewModel::setDynamicColor,
                                                onAppIcon = viewModel::setAppIcon,
                                                onPalette = viewModel::setPalette,
                                                onFontSize = viewModel::setFontSize,
                                                onCursorShape = viewModel::setCursorShape,
                                                onHaptics = viewModel::setHapticsEnabled,
                                                onKeepScreenOn = viewModel::setKeepScreenOn,
                                                onAlwaysShowQuickKeys = viewModel::setAlwaysShowQuickKeys,
                                            )
                                        },
                                        foreground = { aboutSwipeState ->
                                            AboutScreen(
                                                appIcon = settings.appIcon,
                                                swipeBackState = aboutSwipeState,
                                                onBack = { viewModel.navigateToSettings() },
                                            )
                                        },
                                    )
                                },
                            )
                        }

                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTabletTerminalPane() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Select a session tab from the sidebar to open its terminal",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
