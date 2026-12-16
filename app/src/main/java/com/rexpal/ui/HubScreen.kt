package com.rexpal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.VpnKeyOff
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.rexpal.ui.theme.LocalAppIsDark
import com.rexpal.ui.theme.LocalMonoFontFamily
import com.rexpal.ui.theme.LocalRexStatusColors
import com.rexpal.ui.theme.frostedBorderColor
import com.rexpal.ui.theme.frostedSheetContainerColor
import com.rexpal.ui.theme.frostedSheetScrimColor
import com.rexpal.ui.theme.modalBackdropBlur
import com.rexpal.ui.theme.rememberFrostedBarStyle
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class HubFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    WAITING("Needs input"),
}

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
    val mono = LocalMonoFontFamily.current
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
    val fabAction = remember(isCompact, snapshots) {
        resolveNewSessionFabAction(isCompact = isCompact, snapshots = snapshots)
    }
    val fabVisible = fabAction !is NewSessionFabAction.Hidden

    // Close picker automatically if all hosts disconnect while it is open.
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
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeBlur(input = HazeInput.Sources(hazeState), style = barStyle),
            ) {
                TopAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                    title = {
                        Text(
                            text = "RexPal",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                    actions = {
                        if (snapshots.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    haptics.tap()
                                    editingHost = null
                                    showHostSheet = true
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "Host",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                TailscaleDetector.openTailscaleApp(context)
                            },
                        ) {
                            Icon(
                                imageVector = if (tailscaleStatus.vpnActive) Icons.Rounded.VpnKey else Icons.Rounded.VpnKeyOff,
                                contentDescription = when {
                                    tailscaleStatus.vpnActive -> "Tailscale VPN active"
                                    tailscaleStatus.appInstalled -> "Tailscale VPN off. Open Tailscale"
                                    else -> "Install Tailscale"
                                },
                                tint = if (tailscaleStatus.vpnActive) {
                                    statusColors.live
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.tap()
                                onOpenSettings()
                            },
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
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
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                        )
                    },
                    text = {
                        Text("New session")
                    },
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
                            start = 16.dp,
                            end = 16.dp,
                            top = innerPadding.calculateTopPadding() + 8.dp,
                            bottom = if (fabVisible) 104.dp else 28.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item(key = "filter_chips") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(HubFilter.entries) { candidate ->
                                    val selected = filter == candidate
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            haptics.tick()
                                            filter = candidate
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        ),
                                        label = { Text(candidate.label) },
                                    )
                                }
                            }
                        }

                        items(snapshots, key = { it.host.id }) { snapshot ->
                            HostSection(
                                snapshot = snapshot,
                                filter = filter,
                                activeTarget = activeTarget,
                                collapsedSessionKeys = collapsedSessionKeys,
                                mono = mono,
                                isDark = isDark,
                                onToggleSessionCollapse = { sessionId ->
                                    haptics.tick()
                                    val key = "${snapshot.host.id}:$sessionId"
                                    collapsedSessionKeys = if (key in collapsedSessionKeys) {
                                        collapsedSessionKeys - key
                                    } else {
                                        collapsedSessionKeys + key
                                    }
                                },
                                onOpenTailscale = {
                                    haptics.tap()
                                    TailscaleDetector.openTailscaleApp(context)
                                },
                                onOpenPane = { sessionId, windowId, blockId ->
                                    haptics.tap()
                                    onOpenPane(snapshot.host.id, sessionId, windowId, blockId)
                                },
                                onEditHost = {
                                    haptics.tap()
                                    editingHost = snapshot.host
                                    showHostSheet = true
                                },
                                onRequestDeleteHost = {
                                    haptics.tap()
                                    confirmDeleteHost = snapshot.host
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
                                onRequestDestroySession = { session ->
                                    haptics.tap()
                                    confirmEndSession = snapshot.host.id to session
                                },
                                onNewWindow = { session ->
                                    haptics.tap()
                                    val key = "${snapshot.host.id}:${session.sessionId}"
                                    if (key in collapsedSessionKeys) {
                                        collapsedSessionKeys = collapsedSessionKeys - key
                                    }
                                    onCreateWindow(snapshot.host.id, session.sessionId)
                                },
                            )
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
            shape = RoundedCornerShape(24.dp),
            title = { Text("Rename session") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = { Text("Session name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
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
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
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
private fun EmptyHubOnboarding(
    tailscaleStatus: TailscaleStatus,
    topPadding: androidx.compose.ui.unit.Dp,
    onOpenTailscale: () -> Unit,
    onAddHost: () -> Unit,
) {
    val mono = LocalMonoFontFamily.current
    val isDark = LocalAppIsDark.current
    val statusColors = LocalRexStatusColors.current
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = if (isDark) 0.10f else 0.08f),
                        Color.Transparent,
                    ),
                ),
            )
            .padding(top = topPadding)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (isDark) 0.88f else 0.94f),
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, frostedBorderColor(isDark), RoundedCornerShape(28.dp)),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(0.75.dp, primary.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "Connect to your Rex server",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Stream live Ghostty terminals and coding agents from your Mac or Linux host over your external Tailscale VPN or LAN.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))

                OnboardingItem(
                    icon = if (tailscaleStatus.vpnActive) Icons.Rounded.CheckCircle else Icons.Rounded.VpnLock,
                    iconTint = if (tailscaleStatus.vpnActive) statusColors.live else MaterialTheme.colorScheme.primary,
                    iconBg = if (tailscaleStatus.vpnActive) statusColors.liveContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = "External Tailscale VPN",
                    detail = if (tailscaleStatus.vpnActive) {
                        "Connected and ready on this device"
                    } else {
                        "Connect in the official Tailscale app, or use a local LAN address"
                    },
                )
                Spacer(Modifier.height(14.dp))
                OnboardingItem(
                    icon = Icons.Rounded.Dns,
                    iconTint = MaterialTheme.colorScheme.primary,
                    iconBg = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = "MagicDNS or LAN host",
                    detail = "macbook.tail1234.ts.net · 192.168.1.10:7297",
                    monoDetail = true,
                    mono = mono,
                )

                Spacer(Modifier.height(24.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = onAddHost,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 14.dp, horizontal = 18.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add host")
                    }
                    if (!tailscaleStatus.vpnActive) {
                        FilledTonalButton(
                            onClick = onOpenTailscale,
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(vertical = 14.dp, horizontal = 16.dp),
                        ) {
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
private fun OnboardingItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    detail: String,
    monoDetail: Boolean = false,
    mono: androidx.compose.ui.text.font.FontFamily = LocalMonoFontFamily.current,
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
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
    collapsedSessionKeys: List<String>,
    mono: androidx.compose.ui.text.font.FontFamily,
    isDark: Boolean,
    onToggleSessionCollapse: (sessionId: String) -> Unit,
    onOpenTailscale: () -> Unit,
    onOpenPane: (sessionId: String, windowId: String, blockId: String) -> Unit,
    onEditHost: () -> Unit,
    onRequestDeleteHost: () -> Unit,
    onRetry: () -> Unit,
    onNewSession: () -> Unit,
    onRenameSession: (SessionInfo) -> Unit,
    onRequestDestroySession: (SessionInfo) -> Unit,
    onNewWindow: (SessionInfo) -> Unit,
) {
    val statusColors = LocalRexStatusColors.current
    var menuExpanded by remember { mutableStateOf(false) }

    val (connDotColor, connStateLabel) = when (snapshot.connectionState) {
        is ConnectionState.Connected -> statusColors.live to "Connected"
        is ConnectionState.Connecting, is ConnectionState.Reconnecting -> statusColors.waiting to "Connecting"
        ConnectionState.WaitingForVpn -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f) to "Tailscale off"
        is ConnectionState.Error -> statusColors.offline to "Unreachable"
        ConnectionState.Disconnected -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f) to "Disconnected"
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
                .padding(start = 6.dp, end = 0.dp, top = 2.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(connDotColor)
                    .semantics { contentDescription = "${snapshot.host.name}: $connStateLabel" },
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snapshot.host.name,
                    style = MaterialTheme.typography.titleMedium,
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
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New session on ${snapshot.host.name}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options for ${snapshot.host.name}")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    if (snapshot.connectionState is ConnectionState.Connected) {
                        DropdownMenuItem(
                            text = { Text("New session") },
                            leadingIcon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onNewSession()
                            },
                        )
                    }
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
                        text = { Text("Remove host", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRequestDeleteHost()
                        },
                    )
                }
            }
        }

        // Grouped tonal container for sessions & windows with crisp hairline border
        val groupShape = RoundedCornerShape(22.dp)
        Surface(
            shape = groupShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, frostedBorderColor(isDark), groupShape),
        ) {
            when {
                snapshot.listsSessions -> {
                    if (filteredSessions.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (filter == HubFilter.ALL) "No sessions yet" else "No tabs match \"${filter.label}\"",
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
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                        thickness = 0.5.dp,
                                    )
                                }
                                val sessionKey = "${snapshot.host.id}:${session.sessionId}"
                                SessionBlock(
                                    session = session,
                                    hostId = snapshot.host.id,
                                    activeTarget = activeTarget,
                                    isCollapsed = sessionKey in collapsedSessionKeys,
                                    mono = mono,
                                    onToggleCollapse = { onToggleSessionCollapse(session.sessionId) },
                                    onOpenWindow = { win ->
                                        val pane = win.primaryPane
                                        if (pane != null) {
                                            onOpenPane(session.sessionId, win.windowId, pane.blockId)
                                        }
                                    },
                                    onNewWindow = { onNewWindow(session) },
                                    onRenameSession = { onRenameSession(session) },
                                    onRequestDestroySession = { onRequestDestroySession(session) },
                                )
                            }
                        }
                    }
                }
                snapshot.connectionState == ConnectionState.WaitingForVpn -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VpnKeyOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Tailscale is off",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onOpenTailscale) { Text("Open Tailscale") }
                    }
                }
                snapshot.connectionState is ConnectionState.Error -> {
                    val err = snapshot.connectionState as ConnectionState.Error
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Connection error",
                            tint = statusColors.offline,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = humanizeConnectionError(err.message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                }
                snapshot.connectionState == ConnectionState.Connecting || snapshot.connectionState is ConnectionState.Reconnecting -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Connecting…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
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
            }
        }
    }
}

@Composable
private fun SessionBlock(
    session: SessionInfo,
    hostId: String,
    activeTarget: ActiveTerminalTarget?,
    isCollapsed: Boolean,
    mono: androidx.compose.ui.text.font.FontFamily,
    onToggleCollapse: () -> Unit,
    onOpenWindow: (WindowInfo) -> Unit,
    onNewWindow: () -> Unit,
    onRenameSession: () -> Unit,
    onRequestDestroySession: () -> Unit,
) {
    val statusColors = LocalRexStatusColors.current
    var menuOpen by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isCollapsed) -90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "session_chevron",
    )
    val collapsedActivity = remember(session.windows) {
        session.windows.maxOfOrNull { it.highestActivity } ?: ProgramActivity.IDLE
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (isCollapsed) 4.dp else 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleCollapse)
                    .padding(horizontal = 8.dp)
                    .semantics {
                        val tabWord = if (session.windows.size == 1) "tab" else "tabs"
                        contentDescription = "${session.displayTitle}, ${session.windows.size} $tabWord, " +
                            if (isCollapsed) "collapsed" else "expanded"
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(chevronRotation),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = session.displayTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isCollapsed) {
                    Spacer(Modifier.width(8.dp))
                    if (collapsedActivity != ProgramActivity.IDLE) {
                        val dotColor = when (collapsedActivity) {
                            ProgramActivity.WAITING -> statusColors.waiting
                            ProgramActivity.ERROR -> statusColors.offline
                            ProgramActivity.WORKING -> statusColors.live
                            ProgramActivity.DONE -> statusColors.done
                            ProgramActivity.IDLE -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = if (session.windows.size == 1) "1 tab" else "${session.windows.size} tabs",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            // Explicit labeled "+ Tab" action with >=48dp touch height
            TextButton(
                onClick = onNewWindow,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = "Tab",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Session options for ${session.displayTitle}",
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = RoundedCornerShape(16.dp),
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename session") },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onRenameSession()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("End session", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onRequestDestroySession()
                        },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = !isCollapsed,
            enter = expandVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(150)),
            exit = shrinkVertically(spring(stiffness = Spring.StiffnessMediumLow)) + fadeOut(tween(120)),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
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
            }
        }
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

    val rowBg by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            Color.Transparent
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "window_row_bg",
    )

    val (dotColor, statusText) = when (activity) {
        ProgramActivity.WAITING -> statusColors.waiting to "Needs input"
        ProgramActivity.WORKING -> statusColors.live to "Running"
        ProgramActivity.DONE -> statusColors.done to "Finished"
        ProgramActivity.ERROR -> statusColors.offline to "Error"
        ProgramActivity.IDLE -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f) to "Idle"
    }

    val titleText = window.displayTitle
    val candidateSub = primary?.status?.label
        ?: primary?.displayPwd
        ?: primary?.processName
    val sub = when {
        candidateSub.isNullOrBlank() -> null
        candidateSub.trim() == titleText.trim() -> {
            primary?.processName?.takeIf { it.isNotBlank() && it.trim() != titleText.trim() }
        }
        else -> candidateSub
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .semantics { contentDescription = "$titleText, $statusText" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
                    text = titleText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (window.panes.size > 1) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "${window.panes.size} panes",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (!sub.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                    color = when (activity) {
                        ProgramActivity.WAITING -> statusColors.waiting
                        ProgramActivity.ERROR -> statusColors.offline
                        ProgramActivity.DONE -> statusColors.done
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Non-color-only state badge for attention/error states
        if (activity == ProgramActivity.WAITING || activity == ProgramActivity.ERROR) {
            Spacer(Modifier.width(8.dp))
            val badgeBg = if (activity == ProgramActivity.WAITING) statusColors.waitingContainer else statusColors.offlineContainer
            val badgeFg = if (activity == ProgramActivity.WAITING) statusColors.waiting else statusColors.offline
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeBg,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (activity == ProgramActivity.WAITING) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.ErrorOutline
                        },
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (activity == ProgramActivity.WAITING) "Input" else "Error",
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                    )
                }
            }
        }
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
    val isDark = LocalAppIsDark.current

    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var address by remember(initial) { mutableStateOf(initial?.address.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val preview = remember(address) {
        if (address.isBlank()) null else RexAddressResolver.resolve(address).getOrNull()
    }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (initial == null) "Add Rex host" else "Edit host",
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Spacer(Modifier.height(18.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Label (optional)") },
                placeholder = { Text("MacBook Pro") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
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
                shape = RoundedCornerShape(14.dp),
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
                    shape = RoundedCornerShape(14.dp),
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val statusColors = LocalRexStatusColors.current
    val mono = LocalMonoFontFamily.current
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "New session",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "Choose a connected host",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            val groupShape = RoundedCornerShape(20.dp)
            Surface(
                shape = groupShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.75.dp, frostedBorderColor(isDark), groupShape),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    hosts.forEachIndexed { idx, snapshot ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                thickness = 0.5.dp,
                            )
                        }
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
                                .heightIn(min = 58.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .semantics {
                                    contentDescription = "New session on ${snapshot.host.name}, $address, $sessionCountLabel"
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(statusColors.live),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = snapshot.host.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = address,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = mono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = sessionCountLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
