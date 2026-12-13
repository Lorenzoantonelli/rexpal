package com.rexpal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rexpal.core.ConnectionState
import com.rexpal.core.HostSnapshot
import com.rexpal.core.ProgramActivity
import com.rexpal.core.RexAddressResolver
import com.rexpal.core.RexHost
import com.rexpal.core.SessionInfo
import com.rexpal.core.WindowInfo
import com.rexpal.data.TailscaleDetector
import com.rexpal.data.TailscaleStatus
import com.rexpal.haptics.LocalRexHaptics
import com.rexpal.ui.theme.LocalMonoFontFamily
import com.rexpal.ui.theme.LocalRexStatusColors

private enum class HubFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    WAITING("Needs input"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HubScreen(
    snapshots: List<HostSnapshot>,
    tailscaleStatus: TailscaleStatus,
    activeTarget: ActiveTerminalTarget?,
    isCompact: Boolean,
    onOpenPane: (hostId: String, sessionId: String, windowId: String, blockId: String) -> Unit,
    onSaveHost: (existingId: String?, name: String, address: String) -> String?,
    onDeleteHost: (hostId: String) -> Unit,
    onRetryHost: (hostId: String) -> Unit,
    onCreateSession: (hostId: String, label: String?) -> Unit,
    onRenameSession: (hostId: String, sessionId: String, label: String) -> Unit,
    onDestroySession: (hostId: String, sessionId: String) -> Unit,
    onCreateWindow: (hostId: String, sessionId: String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalRexHaptics.current
    val statusColors = LocalRexStatusColors.current
    val mono = LocalMonoFontFamily.current

    var filter by rememberSaveable { mutableStateOf(HubFilter.ALL) }
    var editingHost by remember { mutableStateOf<RexHost?>(null) }
    var showHostSheet by remember { mutableStateOf(false) }
    var renameSessionState by remember { mutableStateOf<Pair<String, SessionInfo>?>(null) }

    val hasTailscaleHosts = remember(snapshots) {
        snapshots.any { it.endpoint?.isTailscale == true }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "RexPal",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(10.dp))
                        TailscalePill(
                            status = tailscaleStatus,
                            onClick = {
                                haptics.tap()
                                TailscaleDetector.openTailscaleApp(context)
                            },
                        )
                    }
                },
                actions = {
                    if (snapshots.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                editingHost = null
                                showHostSheet = true
                            },
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add host")
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.tap()
                            onOpenSettings()
                        },
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings and About")
                    }
                },
            )
        },
        floatingActionButton = {
            if (isCompact && snapshots.isNotEmpty()) {
                val firstConnected = snapshots.firstOrNull { it.connectionState is ConnectionState.Connected }
                ExtendedFloatingActionButton(
                    onClick = {
                        haptics.tap()
                        if (firstConnected != null) {
                            onCreateSession(firstConnected.host.id, null)
                        } else {
                            editingHost = null
                            showHostSheet = true
                        }
                    },
                    icon = {
                        Icon(
                            imageVector = if (firstConnected != null) Icons.Rounded.Terminal else Icons.Rounded.Add,
                            contentDescription = null,
                        )
                    },
                    text = {
                        Text(if (firstConnected != null) "New session" else "Add host")
                    },
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            AnimatedVisibility(visible = hasTailscaleHosts && !tailscaleStatus.vpnActive) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = statusColors.waitingContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VpnLock,
                            contentDescription = null,
                            tint = statusColors.waiting,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (tailscaleStatus.appInstalled) {
                                    "Tailscale VPN is disconnected"
                                } else {
                                    "Tailscale app not detected"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "RexPal connects through the external Tailscale app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                haptics.tap()
                                TailscaleDetector.openTailscaleApp(context)
                            },
                        ) {
                            Text(if (tailscaleStatus.appInstalled) "Open" else "Install")
                        }
                    }
                }
            }

            if (snapshots.isEmpty()) {
                EmptyHubOnboarding(
                    tailscaleStatus = tailscaleStatus,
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
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(HubFilter.entries) { candidate ->
                        FilterChip(
                            selected = filter == candidate,
                            onClick = {
                                haptics.tick()
                                filter = candidate
                            },
                            label = { Text(candidate.label) },
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = if (isCompact) 96.dp else 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(snapshots, key = { it.host.id }) { snapshot ->
                        HostSection(
                            snapshot = snapshot,
                            filter = filter,
                            activeTarget = activeTarget,
                            mono = mono,
                            onOpenPane = { sessionId, windowId, blockId ->
                                haptics.tap()
                                onOpenPane(snapshot.host.id, sessionId, windowId, blockId)
                            },
                            onEditHost = {
                                haptics.tap()
                                editingHost = snapshot.host
                                showHostSheet = true
                            },
                            onDeleteHost = {
                                haptics.confirm()
                                onDeleteHost(snapshot.host.id)
                            },
                            onRetry = {
                                haptics.tap()
                                onRetryHost(snapshot.host.id)
                            },
                            onNewSession = {
                                haptics.tap()
                                onCreateSession(snapshot.host.id, null)
                            },
                            onRenameSession = { session ->
                                haptics.tap()
                                renameSessionState = snapshot.host.id to session
                            },
                            onDestroySession = { session ->
                                haptics.confirm()
                                onDestroySession(snapshot.host.id, session.sessionId)
                            },
                            onNewWindow = { session ->
                                haptics.tap()
                                onCreateWindow(snapshot.host.id, session.sessionId)
                            },
                        )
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
}

@Composable
private fun TailscalePill(
    status: TailscaleStatus,
    onClick: () -> Unit,
) {
    val statusColors = LocalRexStatusColors.current
    val bg = if (status.vpnActive) statusColors.liveContainer else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (status.vpnActive) statusColors.live else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(fg),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = when {
                    status.vpnActive -> "Tailscale"
                    status.appInstalled -> "VPN off"
                    else -> "Get Tailscale"
                },
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun EmptyHubOnboarding(
    tailscaleStatus: TailscaleStatus,
    onOpenTailscale: () -> Unit,
    onAddHost: () -> Unit,
) {
    val mono = LocalMonoFontFamily.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Connect to your Rex server",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "RexPal streams live sessions directly from your own Mac or Linux host using your phone's external Tailscale VPN or trusted LAN.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(18.dp))

                OnboardingStep(
                    step = "1",
                    title = "Enable Tailscale VPN",
                    detail = if (tailscaleStatus.vpnActive) {
                        "Active on this device"
                    } else {
                        "Open the Tailscale Android app and connect to your tailnet"
                    },
                    done = tailscaleStatus.vpnActive,
                )
                Spacer(Modifier.height(12.dp))
                OnboardingStep(
                    step = "2",
                    title = "Add your host MagicDNS name",
                    detail = "e.g. macbook.tail1234.ts.net or 192.168.1.10:7297",
                    done = false,
                    monoDetail = true,
                    mono = mono,
                )

                Spacer(Modifier.height(22.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = onAddHost,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add host")
                    }
                    if (!tailscaleStatus.vpnActive) {
                        OutlinedButton(onClick = onOpenTailscale) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tailscale")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingStep(
    step: String,
    title: String,
    detail: String,
    done: Boolean,
    monoDetail: Boolean = false,
    mono: androidx.compose.ui.text.font.FontFamily = LocalMonoFontFamily.current,
) {
    val statusColors = LocalRexStatusColors.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (done) statusColors.liveContainer else MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (done) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = statusColors.live,
                    modifier = Modifier.size(16.dp),
                )
            } else {
                Text(
                    text = step,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = if (monoDetail) {
                    MaterialTheme.typography.bodySmall.copy(fontFamily = mono)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun HostSection(
    snapshot: HostSnapshot,
    filter: HubFilter,
    activeTarget: ActiveTerminalTarget?,
    mono: androidx.compose.ui.text.font.FontFamily,
    onOpenPane: (sessionId: String, windowId: String, blockId: String) -> Unit,
    onEditHost: () -> Unit,
    onDeleteHost: () -> Unit,
    onRetry: () -> Unit,
    onNewSession: () -> Unit,
    onRenameSession: (SessionInfo) -> Unit,
    onDestroySession: (SessionInfo) -> Unit,
    onNewWindow: (SessionInfo) -> Unit,
) {
    val statusColors = LocalRexStatusColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val connDotColor = when (snapshot.connectionState) {
        is ConnectionState.Connected -> statusColors.live
        is ConnectionState.Connecting, is ConnectionState.Reconnecting -> statusColors.waiting
        is ConnectionState.Error, ConnectionState.Disconnected -> statusColors.offline
    }

    val filteredSessions = remember(snapshot.sessions, filter) {
        when (filter) {
            HubFilter.ALL -> snapshot.sessions
            HubFilter.ACTIVE -> snapshot.sessions.mapNotNull { s ->
                val wins = s.windows.filter { it.highestActivity != ProgramActivity.IDLE }
                if (wins.isEmpty()) null else s.copy(windows = wins)
            }
            HubFilter.WAITING -> snapshot.sessions.mapNotNull { s ->
                val wins = s.windows.filter { it.highestActivity == ProgramActivity.WAITING }
                if (wins.isEmpty()) null else s.copy(windows = wins)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Host header strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(connDotColor),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snapshot.host.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = snapshot.endpoint?.displayAddress ?: snapshot.host.address,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (snapshot.connectionState is ConnectionState.Connected) {
                IconButton(onClick = onNewSession) {
                    Icon(Icons.Rounded.Add, contentDescription = "New session on ${snapshot.host.name}")
                }
            } else {
                IconButton(onClick = onRetry) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reconnect ${snapshot.host.name}")
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Host options")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit host") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onEditHost()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Reconnect") },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onRetry()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Remove host") },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onDeleteHost()
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Grouped surface container for sessions & windows (flat tonal list — never nested cards!)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            when (val conn = snapshot.connectionState) {
                is ConnectionState.Error -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = statusColors.offline,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = conn.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                }
                ConnectionState.Connecting, is ConnectionState.Reconnecting -> {
                    val label = if (conn is ConnectionState.Reconnecting) {
                        conn.reason ?: "Reconnecting (attempt ${conn.attempt})…"
                    } else {
                        "Connecting to Rex…"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                ConnectionState.Disconnected -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Disconnected",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) { Text("Connect") }
                    }
                }
                is ConnectionState.Connected -> {
                    if (filteredSessions.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (filter == HubFilter.ALL) "No sessions yet" else "No matching tabs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (filter == HubFilter.ALL) {
                                FilledTonalButton(onClick = onNewSession) {
                                    Text("Start session")
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            filteredSessions.forEachIndexed { sIdx, session ->
                                if (sIdx > 0) {
                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                        thickness = 0.5.dp,
                                    )
                                }
                                SessionBlock(
                                    session = session,
                                    hostId = snapshot.host.id,
                                    activeTarget = activeTarget,
                                    mono = mono,
                                    onOpenWindow = { win ->
                                        val pane = win.primaryPane
                                        if (pane != null) {
                                            onOpenPane(session.sessionId, win.windowId, pane.blockId)
                                        }
                                    },
                                    onNewWindow = { onNewWindow(session) },
                                    onRenameSession = { onRenameSession(session) },
                                    onDestroySession = { onDestroySession(session) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionBlock(
    session: SessionInfo,
    hostId: String,
    activeTarget: ActiveTerminalTarget?,
    mono: androidx.compose.ui.text.font.FontFamily,
    onOpenWindow: (WindowInfo) -> Unit,
    onNewWindow: () -> Unit,
    onRenameSession: () -> Unit,
    onDestroySession: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = session.displayTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(
                onClick = onNewWindow,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "New tab in ${session.displayTitle}",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Session options",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Rename session") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onRenameSession()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("End session") },
                        leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onDestroySession()
                        },
                    )
                }
            }
        }

        for (win in session.windows) {
            val isSelected = activeTarget?.hostId == hostId &&
                activeTarget.sessionId == session.sessionId &&
                activeTarget.windowId == win.windowId
            WindowRow(
                window = win,
                isSelected = isSelected,
                mono = mono,
                onClick = { onOpenWindow(win) },
            )
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun WindowRow(
    window: WindowInfo,
    isSelected: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
) {
    val statusColors = LocalRexStatusColors.current
    val primary = window.primaryPane
    val activity = window.highestActivity

    val rowBg = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Activity indicator dot
        val dotColor = when (activity) {
            ProgramActivity.WAITING -> statusColors.waiting
            ProgramActivity.WORKING -> statusColors.live
            ProgramActivity.ERROR -> statusColors.offline
            ProgramActivity.IDLE -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = window.displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (window.panes.size > 1) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "${window.panes.size} panes",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            val sub = primary?.status?.label
                ?: primary?.displayPwd
                ?: primary?.processName
            if (!sub.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                    color = when (activity) {
                        ProgramActivity.WAITING -> statusColors.waiting
                        ProgramActivity.ERROR -> statusColors.offline
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (initial == null) "Add Rex host" else "Edit host",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Label (optional)") },
                placeholder = { Text("MacBook Pro") },
                singleLine = true,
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
                                "Via external Tailscale VPN · ${preview.controlWsUrl}"
                            } else {
                                "Direct network · ${preview.controlWsUrl}"
                            },
                            fontFamily = mono,
                        )
                        else -> Text("Uses your external Tailscale app for *.ts.net (HTTPS) or port 7297 for LAN.")
                    }
                },
                singleLine = true,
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
                ) {
                    Text(if (initial == null) "Connect" else "Save")
                }
            }
        }
    }
}
