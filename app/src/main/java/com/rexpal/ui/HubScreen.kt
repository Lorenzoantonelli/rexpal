package com.rexpal.ui

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.VpnKeyOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexpal.core.ConnectionState
import com.rexpal.core.HostSnapshot
import com.rexpal.core.PaneInfo
import com.rexpal.core.ProgramActivity
import com.rexpal.core.ProgramStatus
import com.rexpal.core.RectFraction
import com.rexpal.core.RexAddressResolver
import com.rexpal.core.RexHost
import com.rexpal.core.SessionInfo
import com.rexpal.core.WindowInfo
import com.rexpal.data.TailscaleDetector
import com.rexpal.data.TailscaleStatus
import com.rexpal.haptics.LocalRexHaptics
import com.rexpal.ui.theme.LocalAppIsDark
import com.rexpal.ui.theme.LocalMonoFontFamily
import com.rexpal.ui.theme.LocalRexStatusColors
import com.rexpal.ui.theme.RexSheetShape
import com.rexpal.ui.theme.frostedBorderColor
import com.rexpal.ui.theme.modalBackdropBlur
import com.rexpal.ui.theme.rememberFrostedBarStyle
import com.rexpal.ui.theme.sheetScrimColor
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal enum class HubFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
}

private data class WaitingTab(
    val hostId: String,
    val hostName: String,
    val session: SessionInfo,
    val window: WindowInfo,
)

internal sealed interface NewSessionFabAction {
    data object Hidden : NewSessionFabAction
    data class CreateDirectly(val hostId: String) : NewSessionFabAction
    data class PickHost(val hosts: List<HostSnapshot>) : NewSessionFabAction
}

internal fun resolveNewSessionFabAction(
    isCompact: Boolean,
    snapshots: List<HostSnapshot>,
): NewSessionFabAction {
    if (!isCompact) return NewSessionFabAction.Hidden
    val connected = snapshots.filter { it.connectionState is ConnectionState.Connected }
    return when (connected.size) {
        0 -> NewSessionFabAction.Hidden
        1 -> NewSessionFabAction.CreateDirectly(connected.first().host.id)
        else -> NewSessionFabAction.PickHost(connected)
    }
}

internal fun resolveHostHeaderSubtitle(
    snapshot: HostSnapshot,
    visibleSessionCount: Int,
    filter: HubFilter,
    isCollapsed: Boolean,
    showReconnecting: Boolean,
): String {
    val isConnected = snapshot.connectionState is ConnectionState.Connected
    val isReconnecting = snapshot.listsSessions && !isConnected
    if (isReconnecting && showReconnecting) return "Reconnecting…"
    if (!isCollapsed) {
        return snapshot.endpoint?.displayAddress ?: snapshot.host.address
    }
    if (snapshot.listsSessions) {
        return when (visibleSessionCount) {
            0 -> if (filter == HubFilter.ALL) "No sessions" else "Nothing running"
            1 -> "1 session"
            else -> "$visibleSessionCount sessions"
        }
    }
    return when (val conn = snapshot.connectionState) {
        ConnectionState.Connecting, is ConnectionState.Reconnecting -> "Connecting…"
        ConnectionState.WaitingForVpn -> "Tailscale is off"
        is ConnectionState.Error -> "Offline"
        ConnectionState.Disconnected -> "Disconnected"
        is ConnectionState.Connected -> "No sessions"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(
    snapshots: List<HostSnapshot>,
    collapsedHostIds: Set<String>,
    tailscaleStatus: TailscaleStatus,
    activeTarget: ActiveTerminalTarget?,
    isCompact: Boolean,
    onToggleHostCollapsed: (hostId: String) -> Unit,
    onOpenPane: (hostId: String, sessionId: String, windowId: String, blockId: String) -> Unit,
    onSaveHost: (existingId: String?, name: String, address: String) -> String?,
    onDeleteHost: (hostId: String) -> Unit,
    onRetryHost: (hostId: String) -> Unit,
    onRefreshAll: () -> Unit,
    onCreateSession: (hostId: String, label: String?) -> Unit,
    onRenameSession: (hostId: String, sessionId: String, label: String) -> Unit,
    onDestroySession: (hostId: String, sessionId: String) -> Unit,
    onCreateWindow: (hostId: String, sessionId: String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalRexHaptics.current
    val statusColors = LocalRexStatusColors.current
    val isDark = LocalAppIsDark.current
    val scope = rememberCoroutineScope()

    var filter by rememberSaveable { mutableStateOf(HubFilter.ALL) }
    var collapsedSessionKeys by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var editingHost by remember { mutableStateOf<RexHost?>(null) }
    var showHostSheet by remember { mutableStateOf(false) }
    var showNewSessionHostPicker by remember { mutableStateOf(false) }
    var renameSessionState by remember { mutableStateOf<Pair<String, SessionInfo>?>(null) }
    var confirmDeleteHost by remember { mutableStateOf<RexHost?>(null) }
    var confirmEndSession by remember { mutableStateOf<Pair<String, SessionInfo>?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }

    val hazeState = rememberHazeState()
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }

    val connectedHosts = remember(snapshots) {
        snapshots.filter { it.connectionState is ConnectionState.Connected }
    }
    val listedHosts = remember(snapshots) { snapshots.filter { it.listsSessions } }
    val waitingTabs = remember(listedHosts) {
        listedHosts.flatMap { host ->
            host.sessions.flatMap { session ->
                session.windows
                    .filter { it.highestActivity == ProgramActivity.WAITING }
                    .map { WaitingTab(host.host.id, host.host.name, session, it) }
            }
        }
    }
    val tabCounts = remember(listedHosts) {
        val tabs = listedHosts.flatMap { it.sessions }.flatMap { it.windows }
        mapOf(
            HubFilter.ALL to tabs.size,
            HubFilter.ACTIVE to tabs.count { it.highestActivity != ProgramActivity.IDLE },
        )
    }
    val fabAction = remember(isCompact, snapshots) {
        resolveNewSessionFabAction(isCompact = isCompact, snapshots = snapshots)
    }
    val fabVisible = fabAction !is NewSessionFabAction.Hidden

    LaunchedEffect(connectedHosts.isEmpty()) {
        if (connectedHosts.isEmpty()) showNewSessionHostPicker = false
    }

    val hostPickerOpen = showNewSessionHostPicker && connectedHosts.isNotEmpty()
    val hasOpenModal = showHostSheet || hostPickerOpen || renameSessionState != null || confirmDeleteHost != null || confirmEndSession != null
    val barStyle = rememberFrostedBarStyle(baseColor = MaterialTheme.colorScheme.background, isDark = isDark)
    val dividerColor by animateColorAsState(
        targetValue = if (isScrolled) frostedBorderColor(isDark) else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "hub_bar_divider",
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .modalBackdropBlur(active = hasOpenModal),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeBlur(input = HazeInput.Sources(hazeState), style = barStyle),
            ) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    // Aligns trailing action icon with the overflow icon column below.
                    modifier = Modifier.padding(end = 12.dp),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                    title = {
                        if (snapshots.isEmpty()) {
                            Text("RexPal")
                        } else {
                            HubFilterTabs(
                                selected = filter,
                                counts = tabCounts,
                                onSelect = {
                                    haptics.tick()
                                    filter = it
                                },
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                TailscaleDetector.openTailscaleApp(context)
                            },
                        ) {
                            val blocked = snapshots.any { it.connectionState == ConnectionState.WaitingForVpn }
                            Icon(
                                imageVector = if (tailscaleStatus.vpnActive) Icons.Outlined.VpnKey else Icons.Outlined.VpnKeyOff,
                                contentDescription = when {
                                    tailscaleStatus.vpnActive -> "Tailscale VPN active"
                                    tailscaleStatus.appInstalled -> "Tailscale VPN off. Open Tailscale"
                                    else -> "Install Tailscale"
                                },
                                tint = if (blocked) statusColors.waiting else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onOpenSettings()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                )
                HorizontalDivider(thickness = 0.75.dp, color = dividerColor)
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = fabVisible,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.92f, animationSpec = tween(180)),
                exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.92f, animationSpec = tween(140)),
            ) {
                ExtendedFloatingActionButton(
                    onClick = {
                        when (val action = fabAction) {
                            NewSessionFabAction.Hidden -> Unit
                            is NewSessionFabAction.CreateDirectly -> {
                                haptics.tap()
                                onCreateSession(action.hostId, null)
                            }
                            is NewSessionFabAction.PickHost -> {
                                haptics.tap()
                                showNewSessionHostPicker = true
                            }
                        }
                    },
                    expanded = !isScrolled,
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text("New session") },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
        ) {
            if (snapshots.isEmpty()) {
                EmptyHubOnboarding(
                    tailscaleStatus = tailscaleStatus,
                    topPadding = innerPadding.calculateTopPadding(),
                    onOpenTailscale = {
                        haptics.tap()
                        TailscaleDetector.openTailscaleApp(context)
                    },
                    onAddHost = {
                        haptics.tap()
                        editingHost = null
                        showHostSheet = true
                    },
                )
            } else {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        haptics.tick()
                        isRefreshing = true
                        onRefreshAll()
                        scope.launch {
                            delay(650)
                            isRefreshing = false
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            top = innerPadding.calculateTopPadding() + 4.dp,
                            bottom = innerPadding.calculateBottomPadding() + if (fabVisible) 88.dp else 20.dp,
                        ),
                    ) {
                        // Anchor item so LazyColumn does not scroll past WaitingBlock when it appears.
                        item(key = "top") { Spacer(Modifier.height(1.dp)) }
                        if (waitingTabs.isNotEmpty()) {
                            item(key = "waiting") {
                                WaitingBlock(
                                    tabs = waitingTabs,
                                    onOpen = { tab ->
                                        val pane = tab.window.panes.first { it.status?.activity == ProgramActivity.WAITING }
                                        haptics.tap()
                                        onOpenPane(tab.hostId, tab.session.sessionId, tab.window.windowId, pane.blockId)
                                    },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }

                        for (snapshot in snapshots) {
                            val hostId = snapshot.host.id
                            val isHostCollapsed = hostId in collapsedHostIds
                            val sessions = if (!snapshot.listsSessions) {
                                emptyList()
                            } else if (filter == HubFilter.ALL) {
                                snapshot.sessions
                            } else {
                                snapshot.sessions
                                    .map { s -> s.copy(windows = s.windows.filter { it.highestActivity != ProgramActivity.IDLE }) }
                                    .filter { it.windows.isNotEmpty() }
                            }

                            item(key = "host:$hostId") {
                                HostHeader(
                                    snapshot = snapshot,
                                    isCollapsed = isHostCollapsed,
                                    visibleSessionCount = sessions.size,
                                    filter = filter,
                                    onToggleCollapse = {
                                        haptics.tick()
                                        onToggleHostCollapsed(hostId)
                                    },
                                    onNewSession = {
                                        haptics.tap()
                                        onCreateSession(hostId, null)
                                    },
                                    onEditHost = {
                                        haptics.tap()
                                        editingHost = snapshot.host
                                        showHostSheet = true
                                    },
                                    onRetry = {
                                        haptics.tap()
                                        onRetryHost(hostId)
                                    },
                                    onRequestDeleteHost = {
                                        haptics.tap()
                                        confirmDeleteHost = snapshot.host
                                    },
                                    modifier = Modifier.animateItem(),
                                )
                            }

                            if (isHostCollapsed) continue

                            if (sessions.isEmpty()) {
                                item(key = "state:$hostId") {
                                    HostState(
                                        connection = snapshot.connectionState,
                                        filter = filter,
                                        onOpenTailscale = {
                                            haptics.tap()
                                            TailscaleDetector.openTailscaleApp(context)
                                        },
                                        onRetry = {
                                            haptics.tap()
                                            onRetryHost(hostId)
                                        },
                                        onNewSession = {
                                            haptics.tap()
                                            onCreateSession(hostId, null)
                                        },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }

                            for (session in sessions) {
                                val key = "$hostId:${session.sessionId}"
                                val isCollapsed = key in collapsedSessionKeys
                                item(key = "session:$key") {
                                    HubGroup(modifier = Modifier.animateItem()) {
                                        SessionHeader(
                                            session = session,
                                            isCollapsed = isCollapsed,
                                            onToggleCollapse = {
                                                haptics.tick()
                                                collapsedSessionKeys =
                                                    if (isCollapsed) collapsedSessionKeys - key else collapsedSessionKeys + key
                                            },
                                            onNewWindow = {
                                                haptics.tap()
                                                collapsedSessionKeys = collapsedSessionKeys - key
                                                onCreateWindow(hostId, session.sessionId)
                                            },
                                            onRenameSession = {
                                                haptics.tap()
                                                renameSessionState = hostId to session
                                            },
                                            onRequestDestroySession = {
                                                haptics.tap()
                                                confirmEndSession = hostId to session
                                            },
                                        )
                                        AnimatedVisibility(visible = !isCollapsed) {
                                            Column(modifier = Modifier.padding(bottom = 6.dp)) {
                                                for (window in session.windows) {
                                                    TabRow(
                                                        window = window,
                                                        isSelected = activeTarget?.hostId == hostId &&
                                                            activeTarget.sessionId == session.sessionId &&
                                                            activeTarget.windowId == window.windowId,
                                                        onClick = {
                                                            window.primaryPane?.let { pane ->
                                                                haptics.tap()
                                                                onOpenPane(hostId, session.sessionId, window.windowId, pane.blockId)
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "add_host") {
                            TextButton(
                                onClick = {
                                    haptics.tap()
                                    editingHost = null
                                    showHostSheet = true
                                },
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .animateItem()
                                    .padding(start = 4.dp, top = 16.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Add host")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHostSheet) {
        HostEditorSheet(
            initial = editingHost,
            onDismiss = { showHostSheet = false },
            onSave = { name, addr ->
                val error = onSaveHost(editingHost?.id, name, addr)
                if (error == null) {
                    haptics.confirm()
                    showHostSheet = false
                } else {
                    haptics.reject()
                }
                error
            },
        )
    }

    if (hostPickerOpen) {
        NewSessionHostPickerSheet(
            hosts = connectedHosts,
            onDismiss = { showNewSessionHostPicker = false },
            onSelectHost = { hostId ->
                haptics.tap()
                showNewSessionHostPicker = false
                onCreateSession(hostId, null)
            },
        )
    }

    renameSessionState?.let { (hostId, session) ->
        var draft by remember(session.sessionId) { mutableStateOf(session.label.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renameSessionState = null },
            title = { Text("Rename session") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Session name") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        onRenameSession(hostId, session.sessionId, draft)
                        renameSessionState = null
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameSessionState = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    confirmDeleteHost?.let { host ->
        AlertDialog(
            onDismissRequest = { confirmDeleteHost = null },
            title = { Text("Remove ${host.name}?") },
            text = {
                Text(
                    text = "This removes ${host.address} from RexPal on this device. Your Rex server and running sessions stay untouched.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        onDeleteHost(host.id)
                        confirmDeleteHost = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteHost = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    confirmEndSession?.let { (hostId, session) ->
        AlertDialog(
            onDismissRequest = { confirmEndSession = null },
            title = { Text("End \"${session.displayTitle}\"?") },
            text = {
                val tabWord = if (session.windows.size == 1) "tab" else "tabs"
                Text(
                    text = "This closes ${session.windows.size} $tabWord and stops any running shells or agents inside this session.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        onDestroySession(hostId, session.sessionId)
                        confirmEndSession = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("End session")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEndSession = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun HubFilterTabs(
    selected: HubFilter,
    counts: Map<HubFilter, Int>,
    onSelect: (HubFilter) -> Unit,
) {
    Row(modifier = Modifier.selectableGroup()) {
        for (filter in HubFilter.entries) {
            val count = counts.getValue(filter)
            val color by animateColorAsState(
                targetValue = MaterialTheme.colorScheme.onSurface.copy(alpha = if (filter == selected) 1f else 0.5f),
                label = "hub_filter",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .selectable(selected = filter == selected, role = Role.Tab) { onSelect(filter) }
                    .semantics { contentDescription = "${filter.label}, $count tabs" },
            ) {
                Text(
                    text = if (filter == HubFilter.ACTIVE && count > 0) "${filter.label} $count" else filter.label,
                    style = MaterialTheme.typography.headlineSmall,
                    color = color,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(20.dp))
        }
    }
}

@Composable
private fun WaitingBlock(
    tabs: List<WaitingTab>,
    onOpen: (WaitingTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val waiting = LocalRexStatusColors.current.waiting
    HubGroup(
        color = waiting.copy(alpha = 0.12f).compositeOver(MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier,
    ) {
        for (tab in tabs) {
            val pane = tab.window.panes.first { it.status?.activity == ProgramActivity.WAITING }
            HubRow(
                panes = tab.window.panes,
                title = pane.status?.label ?: tab.window.displayTitle,
                titleLines = 3,
                subtitle = "${pane.status?.program ?: "Program"} needs input in ${tab.session.displayTitle} on ${tab.hostName}",
                subtitleColor = waiting,
                modifier = Modifier.clickable { onOpen(tab) }.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun HubGroup(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = color,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    ) {
        Column(content = content)
    }
}

@Composable
private fun EmptyHubOnboarding(
    tailscaleStatus: TailscaleStatus,
    topPadding: Dp,
    onOpenTailscale: () -> Unit,
    onAddHost: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = topPadding + 32.dp, start = 16.dp, end = 16.dp, bottom = 48.dp)
            .widthIn(max = 480.dp),
    ) {
        PaneMap(panes = OnboardingPanes, size = DpSize(104.dp, 80.dp))
        Spacer(Modifier.height(32.dp))
        Text("Connect to your Rex server", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(10.dp))
        Text(
            text = "See which agents need you, read their terminals and reply, from your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        OnboardingRoute(
            title = "Over Tailscale",
            detail = if (tailscaleStatus.vpnActive) {
                "The VPN is on. Use your computer's MagicDNS name."
            } else {
                "Turn on the VPN in the Tailscale app, then use your computer's MagicDNS name."
            },
            example = "macbook.tail1234.ts.net",
        )
        Spacer(Modifier.height(22.dp))
        OnboardingRoute(
            title = "On your local network",
            detail = "Use your computer's LAN address. Rex has to be listening on port 7297.",
            example = "192.168.1.10:7297",
        )
        Spacer(Modifier.height(36.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onAddHost,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("Add host") }
            if (!tailscaleStatus.vpnActive) {
                FilledTonalButton(
                    onClick = onOpenTailscale,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(if (tailscaleStatus.appInstalled) "Open Tailscale" else "Install Tailscale") }
            }
        }
    }
}

private val OnboardingPanes = listOf(
    PaneInfo("a", rect = RectFraction(0f, 0f, 0.6f, 1f), status = ProgramStatus(ProgramActivity.WORKING)),
    PaneInfo("b", rect = RectFraction(0.6f, 0f, 0.4f, 0.5f), status = ProgramStatus(ProgramActivity.WAITING)),
    PaneInfo("c", rect = RectFraction(0.6f, 0.5f, 0.4f, 0.5f)),
)

@Composable
private fun OnboardingRoute(title: String, detail: String, example: String) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(2.dp))
    Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(6.dp))
    Text(example, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = LocalMonoFontFamily.current))
}

@Composable
private fun HostHeader(
    snapshot: HostSnapshot,
    isCollapsed: Boolean,
    visibleSessionCount: Int,
    filter: HubFilter,
    onToggleCollapse: () -> Unit,
    onNewSession: () -> Unit,
    onEditHost: () -> Unit,
    onRetry: () -> Unit,
    onRequestDeleteHost: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val isConnected = snapshot.connectionState is ConnectionState.Connected
    // Delay label so quick reconnects do not flicker.
    var showReconnecting by remember(isConnected) { mutableStateOf(false) }
    LaunchedEffect(isConnected) {
        if (isConnected) return@LaunchedEffect
        delay(700)
        showReconnecting = true
    }
    val isReconnecting = snapshot.listsSessions && !isConnected
    val chevronRotation by animateFloatAsState(
        targetValue = if (isCollapsed) -90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "host_chevron",
    )
    val subtitle = resolveHostHeaderSubtitle(
        snapshot = snapshot,
        visibleSessionCount = visibleSessionCount,
        filter = filter,
        isCollapsed = isCollapsed,
        showReconnecting = showReconnecting,
    )
    val subtitleColor = if (isCollapsed && snapshot.connectionState is ConnectionState.Error) {
        LocalRexStatusColors.current.offline
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val showSubtitle = isCollapsed || subtitle != snapshot.host.name

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(onClick = onToggleCollapse)
                .semantics {
                    val state = if (isCollapsed) "collapsed" else "expanded"
                    contentDescription = if (showSubtitle) {
                        "${snapshot.host.name}, $subtitle, $state"
                    } else {
                        "${snapshot.host.name}, $state"
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = snapshot.host.name,
                style = MaterialTheme.typography.titleLarge,
                color = if (isConnected || (isReconnecting && !showReconnecting)) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (isCollapsed || !showSubtitle) Modifier.weight(1f, fill = false) else Modifier,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(18.dp)
                    .rotate(chevronRotation),
            )
            if (showSubtitle) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .then(if (isCollapsed) Modifier else Modifier.weight(1f, fill = false)),
                )
            }
        }
        if (isConnected) {
            IconButton(onClick = onNewSession) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New session on ${snapshot.host.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Options for ${snapshot.host.name}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = MaterialTheme.shapes.medium,
            ) {
                DropdownMenuItem(
                    text = { Text("Edit host") },
                    onClick = {
                        menuExpanded = false
                        onEditHost()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Reconnect") },
                    onClick = {
                        menuExpanded = false
                        onRetry()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Remove host", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuExpanded = false
                        onRequestDeleteHost()
                    },
                )
            }
        }
    }
}

@Composable
private fun HostState(
    connection: ConnectionState,
    filter: HubFilter,
    onOpenTailscale: () -> Unit,
    onRetry: () -> Unit,
    onNewSession: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (connection == ConnectionState.Connecting || connection is ConnectionState.Reconnecting) {
        ConnectingSessionSkeleton(modifier = modifier)
        return
    }
    val isError = connection is ConnectionState.Error
    val (message, action) = when (connection) {
        ConnectionState.WaitingForVpn -> "Tailscale is off" to ("Open Tailscale" to onOpenTailscale)
        is ConnectionState.Error -> humanizeConnectionError(connection.message) to ("Retry" to onRetry)
        ConnectionState.Disconnected -> "Disconnected" to ("Connect" to onRetry)
        is ConnectionState.Connected ->
            if (filter == HubFilter.ALL) "No sessions yet" to ("Start session" to onNewSession) else "Nothing running" to null
        ConnectionState.Connecting, is ConnectionState.Reconnecting -> return
    }
    HubGroup(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) LocalRexStatusColors.current.offline else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (action != null) TextButton(onClick = action.second) { Text(action.first) }
        }
    }
}

private val SkeletonRowWidths = listOf(116.dp to 72.dp, 92.dp to 108.dp, 134.dp to 60.dp)

@Composable
private fun ConnectingSessionSkeleton(modifier: Modifier = Modifier) {
    val alpha = if (ValueAnimator.areAnimatorsEnabled()) {
        val transition = rememberInfiniteTransition(label = "hub_skeleton")
        transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "hub_skeleton_alpha",
        ).value
    } else {
        0.7f
    }
    val barColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)
    val barShape = MaterialTheme.shapes.extraSmall

    HubGroup(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "Connecting to host" },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(88.dp, 14.dp).background(barColor, barShape))
        }
        Column(modifier = Modifier.padding(bottom = 6.dp)) {
            for ((titleWidth, subtitleWidth) in SkeletonRowWidths) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(PaneMapSize).background(barColor, RoundedCornerShape(20)))
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(titleWidth, 14.dp).background(barColor, barShape))
                        Box(Modifier.size(subtitleWidth, 11.dp).background(barColor.copy(alpha = alpha * 0.7f), barShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHeader(
    session: SessionInfo,
    isCollapsed: Boolean,
    onToggleCollapse: () -> Unit,
    onNewWindow: () -> Unit,
    onRenameSession: () -> Unit,
    onRequestDestroySession: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isCollapsed) -90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "session_chevron",
    )
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp)
                .clickable(onClick = onToggleCollapse)
                .padding(start = 16.dp)
                .semantics {
                    val tabWord = if (session.windows.size == 1) "tab" else "tabs"
                    contentDescription = "${session.displayTitle}, ${session.windows.size} $tabWord, " +
                        if (isCollapsed) "collapsed" else "expanded"
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = session.displayTitle,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f, fill = false),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = muted,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .size(18.dp)
                    .rotate(chevronRotation),
            )
            if (isCollapsed) {
                for (window in session.windows.take(4)) {
                    PaneMap(
                        panes = window.panes,
                        size = DpSize(16.dp, 12.dp),
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                if (session.windows.size > 4) {
                    Text(
                        text = "+${session.windows.size - 4}",
                        style = MaterialTheme.typography.labelSmall,
                        color = muted,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Session options for ${session.displayTitle}",
                    tint = muted,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                shape = MaterialTheme.shapes.medium,
            ) {
                DropdownMenuItem(
                    text = { Text("New tab") },
                    onClick = {
                        menuOpen = false
                        onNewWindow()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Rename session") },
                    onClick = {
                        menuOpen = false
                        onRenameSession()
                    },
                )
                DropdownMenuItem(
                    text = { Text("End session", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuOpen = false
                        onRequestDestroySession()
                    },
                )
            }
        }
    }
}

@Composable
internal fun TabRow(
    window: WindowInfo,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val activity = window.highestActivity
    val lead = window.panes.firstOrNull { it.status?.activity == activity && activity != ProgramActivity.IDLE }
        ?: window.primaryPane
    val title = window.displayTitle
    val statusText = when (activity) {
        ProgramActivity.WAITING -> "Needs input"
        ProgramActivity.WORKING -> "Running"
        ProgramActivity.DONE -> "Finished"
        ProgramActivity.ERROR -> "Error"
        ProgramActivity.IDLE -> "Idle"
    }
    val message = when (activity) {
        ProgramActivity.WAITING -> statusText
        ProgramActivity.ERROR, ProgramActivity.DONE -> lead?.status?.label ?: statusText
        else -> lead?.status?.label
    }
    val location = (lead?.displayPwd ?: lead?.processName)?.takeIf { it.trim() != title.trim() }

    HubRow(
        panes = window.panes,
        title = title,
        subtitle = message ?: location,
        subtitleColor = when (activity) {
            ProgramActivity.WAITING, ProgramActivity.ERROR, ProgramActivity.DONE -> activityColor(activity)
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier
            .background(if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$title, $statusText" },
        trailing = trailing,
    )
}

@Composable
private fun HubRow(
    panes: List<PaneInfo>,
    title: String,
    subtitle: String?,
    subtitleColor: Color,
    modifier: Modifier = Modifier,
    titleLines: Int = 1,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PaneMap(panes = panes)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

private fun humanizeConnectionError(raw: String): String {
    val cleaned = raw.trim()
    val lower = cleaned.lowercase()
    return when {
        "failed to connect" in lower || "econnrefused" in lower ->
            "Host unreachable"
        "unable to resolve host" in lower || "unknownhost" in lower ->
            "Host not found"
        "timeout" in lower || "timed out" in lower ->
            "Connection timed out"
        "ssl" in lower || "certificate" in lower || "handshake" in lower ->
            "TLS handshake failed"
        else -> cleaned.replace("to /", "to ")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HostEditorSheet(
    initial: RexHost?,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String) -> String?,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val mono = LocalMonoFontFamily.current

    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var address by remember(initial) { mutableStateOf(initial?.address.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val preview = remember(address) {
        if (address.isBlank()) null else RexAddressResolver.resolve(address).getOrNull()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
            Text(
                text = if (initial == null) "Add Rex host" else "Edit host",
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(18.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Label (optional)") },
                placeholder = { Text("MacBook Pro") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = address,
                onValueChange = {
                    address = it
                    errorMsg = null
                },
                label = { Text("Tailscale hostname or LAN address") },
                placeholder = { Text("my-mac.tail1234.ts.net") },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = mono),
                isError = errorMsg != null,
                supportingText = {
                    when {
                        errorMsg != null -> Text(errorMsg!!)
                        preview != null -> Text(
                            text = if (preview.isTailscale) {
                                "Through Tailscale to ${preview.controlWsUrl}"
                            } else {
                                "Directly to ${preview.controlWsUrl}"
                            },
                            fontFamily = mono,
                        )
                        else -> Text("Uses your external Tailscale app for *.ts.net (HTTPS) or port 7297 for LAN.")
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        errorMsg = onSave(name, address)
                    },
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(if (initial == null) "Connect" else "Save")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewSessionHostPickerSheet(
    hosts: List<HostSnapshot>,
    onDismiss: () -> Unit,
    onSelectHost: (hostId: String) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RexSheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        scrimColor = sheetScrimColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = "New session on",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            for (snapshot in hosts) {
                val address = snapshot.endpoint?.displayAddress ?: snapshot.host.address
                val sessionCountLabel = when (snapshot.sessions.size) {
                    0 -> "No sessions"
                    1 -> "1 session"
                    else -> "${snapshot.sessions.size} sessions"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectHost(snapshot.host.id) }
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .semantics {
                            contentDescription = "New session on ${snapshot.host.name}, $address, $sessionCountLabel"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snapshot.host.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = address,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = LocalMonoFontFamily.current),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = sessionCountLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
