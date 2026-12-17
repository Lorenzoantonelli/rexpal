package com.rexpal.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rexpal.BuildConfig
import com.rexpal.core.ConnectionState
import com.rexpal.core.HostSnapshot
import com.rexpal.core.PaneInfo
import com.rexpal.core.RexAddressResolver
import com.rexpal.core.RexControlClient
import com.rexpal.core.RexFileUploader
import com.rexpal.core.RexHost
import com.rexpal.core.SessionInfo
import com.rexpal.core.SplitDirection
import com.rexpal.core.WindowInfo
import com.rexpal.data.AppIcon
import com.rexpal.data.AppPreferences
import com.rexpal.data.AppSettings
import com.rexpal.data.CursorShape
import com.rexpal.data.SavedTerminalState
import com.rexpal.data.TailscaleDetector
import com.rexpal.data.TailscaleStatus
import com.rexpal.data.ThemeMode
import com.rexpal.data.applyAppIcon
import com.rexpal.terminal.TerminalController
import com.rexpal.terminal.TerminalPalettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class ActiveTerminalTarget(
    val hostId: String,
    val sessionId: String,
    val windowId: String,
    val blockId: String,
)

data class UploadProgress(
    val fileName: String,
    val fraction: Float,
)

enum class AppScreen {
    HUB,
    TERMINAL,
    SETTINGS,
    ABOUT,
}

class RexPalViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = AppPreferences(application)
    private val sharedHttpClient = RexControlClient.defaultHttpClient()

    val settings: StateFlow<AppSettings> = prefs.settings
    val hosts: StateFlow<List<RexHost>> = prefs.hosts
    val collapsedHostIds: StateFlow<Set<String>> = prefs.collapsedHostIds

    private val manualTailscaleRefresh = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    val tailscaleStatus: StateFlow<TailscaleStatus> = kotlinx.coroutines.flow.merge(
        TailscaleDetector.observeStatus(application),
        manualTailscaleRefresh.let { trigger ->
            kotlinx.coroutines.flow.flow {
                trigger.collect { emit(TailscaleDetector.currentStatus(application)) }
            }
        },
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = TailscaleDetector.currentStatus(application),
    )

    private fun isTailscalePaused(status: TailscaleStatus): Boolean =
        status.appInstalled && !status.vpnActive

    fun refreshTailscaleStatus(): TailscaleStatus {
        val current = TailscaleDetector.currentStatus(getApplication())
        manualTailscaleRefresh.tryEmit(Unit)
        return current
    }

    fun onAppResumed(awayMs: Long?) {
        refreshTailscaleStatus()
        if (awayMs != null) checkConnections()
        // Short absences leave healthy streams alone; dead ones follow their host's reconnect.
        _paneControllers.value.values.forEach { it.reconnectIfNeeded(force = awayMs != null && awayMs > 30_000L) }
    }

    private fun checkConnections() {
        val paused = isTailscalePaused(TailscaleDetector.currentStatus(getApplication()))
        for (client in clients.values) {
            if (client.isTailscale && paused) {
                client.pauseForVpn()
            } else {
                client.reconnectIfNeeded(probeIfConnected = true)
            }
        }
    }

    fun markPaneSeen(blockId: String) {
        val target = _activeTarget.value ?: return
        clients[target.hostId]?.markSeen(target.sessionId, blockId)
    }

    private val clients = ConcurrentHashMap<String, RexControlClient>()
    private val clientJobs = ConcurrentHashMap<String, Job>()
    private val hostSnapshotsMap = MutableStateFlow<Map<String, HostSnapshot>>(emptyMap())

    val hostSnapshots: StateFlow<List<HostSnapshot>> = combine(hosts, hostSnapshotsMap) { saved, live ->
        saved.map { host ->
            live[host.id] ?: HostSnapshot(
                host = host,
                endpoint = RexAddressResolver.resolve(host.address).getOrNull(),
                connectionState = ConnectionState.Disconnected,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _currentScreen = MutableStateFlow(AppScreen.HUB)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _activeTarget = MutableStateFlow<ActiveTerminalTarget?>(null)
    val activeTarget: StateFlow<ActiveTerminalTarget?> = _activeTarget.asStateFlow()

    private val _paneControllers = MutableStateFlow<Map<String, TerminalController>>(emptyMap())
    val paneControllers: StateFlow<Map<String, TerminalController>> = _paneControllers.asStateFlow()

    private val _activeController = MutableStateFlow<TerminalController?>(null)
    val activeController: StateFlow<TerminalController?> = _activeController.asStateFlow()

    private val _zoomedBlockId = MutableStateFlow<String?>(null)
    val zoomedBlockId: StateFlow<String?> = _zoomedBlockId.asStateFlow()

    private val _uploadProgress = MutableStateFlow<UploadProgress?>(null)
    val uploadProgress: StateFlow<UploadProgress?> = _uploadProgress.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private var appIsDark = true

    init {
        // Connect saved hosts and restore the active terminal synchronously so Frame 1 never flashes Hub.
        syncClients(hosts.value)
        restoreSavedTerminal()
        viewModelScope.launch {
            hosts.drop(1).collect { syncClients(it) }
        }
        viewModelScope.launch {
            TailscaleDetector.observeNetworkChanges(application).collect { checkConnections() }
        }
        viewModelScope.launch {
            tailscaleStatus.collect { status ->
                val paused = isTailscalePaused(status)
                for (client in clients.values) {
                    if (client.isTailscale && paused) {
                        client.pauseForVpn()
                    } else if (!paused) {
                        val st = client.connectionState.value
                        if (st is ConnectionState.WaitingForVpn || (status.vpnActive && st is ConnectionState.Error && !st.isAuthDenied)) {
                            client.retryNow()
                        }
                    }
                }
                if (status.vpnActive) {
                    _paneControllers.value.values.forEach { it.reconnectIfNeeded(force = false) }
                }
            }
        }
        viewModelScope.launch {
            combine(hostSnapshots, _activeTarget, _zoomedBlockId) { _, target, zoomed ->
                target to zoomed
            }.collect { (target, zoomed) ->
                if (target != null) {
                    syncActiveWindowControllers(target, zoomed)
                }
            }
        }
        viewModelScope.launch {
            combine(_currentScreen, _activeTarget, _zoomedBlockId) { screen, target, zoomed ->
                Triple(screen, target, zoomed)
            }.drop(1).collect { (screen, target, zoomed) ->
                when (screen) {
                    AppScreen.TERMINAL -> prefs.saveTerminalState(
                        target?.let {
                            SavedTerminalState(
                                hostId = it.hostId,
                                sessionId = it.sessionId,
                                windowId = it.windowId,
                                blockId = it.blockId,
                                zoomedBlockId = zoomed,
                            )
                        },
                    )
                    AppScreen.HUB -> prefs.saveTerminalState(null)
                    AppScreen.SETTINGS, AppScreen.ABOUT -> Unit
                }
            }
        }
    }

    private fun restoreSavedTerminal() {
        val saved = prefs.loadTerminalState() ?: return
        if (!clients.containsKey(saved.hostId)) {
            prefs.saveTerminalState(null)
            return
        }
        val target = ActiveTerminalTarget(
            hostId = saved.hostId,
            sessionId = saved.sessionId,
            windowId = saved.windowId,
            blockId = saved.blockId,
        )
        _zoomedBlockId.value = saved.zoomedBlockId
        _activeTarget.value = target
        syncActiveWindowControllers(target, saved.zoomedBlockId)
        _currentScreen.value = AppScreen.TERMINAL
    }

    fun updateAppDarkFlag(isDark: Boolean) {
        if (appIsDark != isDark) {
            appIsDark = isDark
            val pal = TerminalPalettes.resolve(settings.value.paletteId, appIsDark)
            _paneControllers.value.values.forEach { it.applyPalette(pal, pushToServer = true) }
        }
    }

    private fun syncClients(savedHosts: List<RexHost>) {
        val validIds = savedHosts.map { it.id }.toSet()

        for (id in clients.keys.toList()) {
            if (id !in validIds) {
                clientJobs.remove(id)?.cancel()
                clients.remove(id)?.disconnect()
                hostSnapshotsMap.value = hostSnapshotsMap.value - id
                if (_activeTarget.value?.hostId == id) {
                    closeActiveTerminal()
                }
            }
        }

        for (host in savedHosts) {
            val existing = clients[host.id]
            if (existing != null && existing.host == host) continue
            if (existing != null) {
                clientJobs.remove(host.id)?.cancel()
                existing.disconnect()
            }
            val resolved = RexAddressResolver.resolve(host.address)
            if (resolved.isFailure) {
                val err = resolved.exceptionOrNull()?.message ?: "Invalid address"
                hostSnapshotsMap.value = hostSnapshotsMap.value + (
                    host.id to HostSnapshot(
                        host = host,
                        endpoint = null,
                        connectionState = ConnectionState.Error(err),
                    )
                )
                continue
            }
            val endpoint = resolved.getOrThrow()
            val client = RexControlClient(
                host = host,
                endpoint = endpoint,
                httpClient = sharedHttpClient,
                appVersion = BuildConfig.VERSION_NAME,
                canAutoConnect = { !endpoint.isTailscale || !isTailscalePaused(tailscaleStatus.value) },
            )
            clients[host.id] = client
            clientJobs[host.id] = viewModelScope.launch {
                combine(client.connectionState, client.sessions, client.sessionsSynced) { conn, sessions, synced ->
                    HostSnapshot(host, endpoint, conn, sessions, sessionsSynced = synced)
                }.collect { snap ->
                    hostSnapshotsMap.value = hostSnapshotsMap.value + (host.id to snap)
                }
            }
            client.connect()
        }
    }

    fun saveHost(existingId: String?, name: String, address: String): String? {
        val trimmedAddr = address.trim()
        val validation = RexAddressResolver.resolve(trimmedAddr)
        if (validation.isFailure) {
            return validation.exceptionOrNull()?.message ?: "Invalid host address"
        }
        val cleanName = name.trim().ifBlank { validation.getOrThrow().host }
        val host = RexHost(
            id = existingId ?: UUID.randomUUID().toString(),
            name = cleanName,
            address = trimmedAddr,
        )
        prefs.upsertHost(host)
        return null
    }

    fun deleteHost(hostId: String) {
        prefs.removeHost(hostId)
    }

    fun toggleHostCollapsed(hostId: String) {
        prefs.setHostCollapsed(hostId, collapsed = hostId !in collapsedHostIds.value)
    }

    fun retryHost(hostId: String) {
        val client = clients[hostId] ?: return
        if (client.isTailscale && isTailscalePaused(tailscaleStatus.value)) {
            client.pauseForVpn()
            _snackbar.tryEmit("Turn on Tailscale to connect")
            return
        }
        client.retryNow()
    }

    fun navigateToHub() {
        _currentScreen.value = AppScreen.HUB
    }

    fun navigateToSettings() {
        _currentScreen.value = AppScreen.SETTINGS
    }

    fun navigateToAbout() {
        _currentScreen.value = AppScreen.ABOUT
    }

    fun openPane(hostId: String, sessionId: String, windowId: String, blockId: String) {
        val current = _activeTarget.value
        val client = clients[hostId]
        if (client == null) {
            _snackbar.tryEmit("Host is not available")
            return
        }
        val switchedWindow = current == null || current.hostId != hostId || current.sessionId != sessionId || current.windowId != windowId
        if (switchedWindow) {
            _zoomedBlockId.value = null
            closeAllPaneControllers()
        } else if (_zoomedBlockId.value != null && _zoomedBlockId.value != blockId) {
            _zoomedBlockId.value = blockId
        }
        val nextTarget = ActiveTerminalTarget(hostId, sessionId, windowId, blockId)
        _activeTarget.value = nextTarget
        client.reconnectIfNeeded()
        syncActiveWindowControllers(nextTarget, _zoomedBlockId.value)
        _paneControllers.value.values.forEach { it.reconnectIfNeeded() }
        _currentScreen.value = AppScreen.TERMINAL
    }

    fun focusPane(blockId: String) {
        val target = _activeTarget.value ?: return
        if (target.blockId == blockId) return
        val next = target.copy(blockId = blockId)
        _activeTarget.value = next
        _activeController.value = _paneControllers.value[blockId] ?: _activeController.value
    }

    fun toggleZoom(blockId: String? = null) {
        val target = _activeTarget.value ?: return
        val win = findWindow(target.hostId, target.sessionId, target.windowId) ?: return
        val targetBlock = blockId ?: target.blockId
        if (win.panes.size <= 1) {
            _zoomedBlockId.value = null
            return
        }
        if (_zoomedBlockId.value == targetBlock) {
            _zoomedBlockId.value = null
        } else {
            if (target.blockId != targetBlock) {
                _activeTarget.value = target.copy(blockId = targetBlock)
                _activeController.value = _paneControllers.value[targetBlock] ?: _activeController.value
            }
            _zoomedBlockId.value = targetBlock
        }
    }

    private fun syncActiveWindowControllers(target: ActiveTerminalTarget, zoomedBlockId: String?) {
        val client = clients[target.hostId] ?: return
        val snapshot = hostSnapshots.value.firstOrNull { it.host.id == target.hostId }

        // Reconcile only after initial bootstrap completes so cold starts and reconnects never bounce to Hub.
        if (snapshot?.connectionState is ConnectionState.Connected && snapshot.sessionsSynced) {
            val session = snapshot.sessions.firstOrNull { it.sessionId == target.sessionId }
            if (session == null) {
                closeActiveTerminal()
                return
            }
            val window = session.windows.firstOrNull { it.windowId == target.windowId }
            if (window == null) {
                val fallbackWin = session.windows.firstOrNull()
                val fallbackPane = fallbackWin?.primaryPane
                if (fallbackWin != null && fallbackPane != null) {
                    openPane(target.hostId, session.sessionId, fallbackWin.windowId, fallbackPane.blockId)
                } else {
                    closeActiveTerminal()
                }
                return
            }
            if (window.panes.none { it.blockId == target.blockId }) {
                val survivor = window.primaryPane ?: window.panes.firstOrNull()
                if (survivor != null) {
                    if (_zoomedBlockId.value == target.blockId) {
                        _zoomedBlockId.value = null
                    }
                    _activeTarget.value = target.copy(blockId = survivor.blockId)
                    return
                } else {
                    val otherWin = session.windows.firstOrNull { it.windowId != window.windowId }
                    val otherPane = otherWin?.primaryPane
                    if (otherWin != null && otherPane != null) {
                        openPane(target.hostId, session.sessionId, otherWin.windowId, otherPane.blockId)
                    } else {
                        closeActiveTerminal()
                    }
                    return
                }
            }
        }

        val window = findWindow(target.hostId, target.sessionId, target.windowId)
        val tiledPanes = window?.panes?.filterNot { it.isFloating }.orEmpty()

        if (window != null && zoomedBlockId != null && (tiledPanes.size <= 1 || tiledPanes.none { it.blockId == zoomedBlockId })) {
            _zoomedBlockId.value = null
        }

        val desiredIds = if (tiledPanes.isNotEmpty()) {
            tiledPanes.map { it.blockId }.toSet()
        } else {
            setOf(target.blockId)
        }

        val current = _paneControllers.value.toMutableMap()
        var changed = false

        for (existingId in current.keys.toList()) {
            if (existingId !in desiredIds) {
                current.remove(existingId)?.close()
                changed = true
            }
        }

        val palette = TerminalPalettes.resolve(settings.value.paletteId, appIsDark)
        for (bid in desiredIds) {
            if (!current.containsKey(bid)) {
                current[bid] = TerminalController(
                    control = client,
                    sessionId = target.sessionId,
                    blockId = bid,
                    initialPalette = palette,
                    onPaneClosedRemotely = { sid, closedBlockId ->
                        handleRemotePaneExit(target.hostId, sid, closedBlockId)
                    },
                )
                changed = true
            }
        }

        if (changed) {
            _paneControllers.value = current
        }
        _activeController.value = current[target.blockId] ?: current.values.firstOrNull()
    }

    private fun handleRemotePaneExit(hostId: String, sessionId: String, blockId: String) {
        val client = clients[hostId] ?: return
        viewModelScope.launch {
            // Refresh immediately; if the shell exited and Rex still retains the exited block, close it cleanly.
            val refreshed = runCatching { client.refreshSessionView(sessionId) }.getOrNull()
            val stillPresent = refreshed?.windows?.any { w -> w.panes.any { it.blockId == blockId } } == true
            if (stillPresent) {
                runCatching { client.closePane(sessionId, blockId) }
            }
        }
    }

    private fun closeAllPaneControllers() {
        val prev = _paneControllers.value
        _paneControllers.value = emptyMap()
        _activeController.value = null
        prev.values.forEach { it.close() }
    }

    fun closeActiveTerminal() {
        _zoomedBlockId.value = null
        closeAllPaneControllers()
        _activeTarget.value = null
        if (_currentScreen.value == AppScreen.TERMINAL) {
            _currentScreen.value = AppScreen.HUB
        }
    }

    fun switchPaneByDelta(delta: Int): Boolean {
        val target = _activeTarget.value ?: return false
        val window = findWindow(target.hostId, target.sessionId, target.windowId) ?: return false
        if (window.panes.size <= 1) return false
        val idx = window.panes.indexOfFirst { it.blockId == target.blockId }
        if (idx < 0) return false
        val nextIdx = (idx + delta).mod(window.panes.size)
        val nextPane = window.panes[nextIdx]
        openPane(target.hostId, target.sessionId, window.windowId, nextPane.blockId)
        return true
    }

    fun createSessionAndOpen(hostId: String, label: String? = null) {
        val client = clients[hostId] ?: return
        prefs.setHostCollapsed(hostId, collapsed = false)
        viewModelScope.launch {
            runCatching { client.createSession(label) }
                .onSuccess { session ->
                    val win = session?.windows?.firstOrNull()
                    val pane = win?.primaryPane
                    if (session != null && win != null && pane != null) {
                        openPane(hostId, session.sessionId, win.windowId, pane.blockId)
                    }
                }
                .onFailure { _snackbar.tryEmit("Could not create session: ${it.message}") }
        }
    }

    fun renameSession(hostId: String, sessionId: String, newLabel: String) {
        val client = clients[hostId] ?: return
        viewModelScope.launch {
            runCatching { client.renameSession(sessionId, newLabel) }
                .onFailure { _snackbar.tryEmit("Rename failed: ${it.message}") }
        }
    }

    fun destroySession(hostId: String, sessionId: String) {
        val client = clients[hostId] ?: return
        viewModelScope.launch {
            runCatching { client.destroySession(sessionId) }
                .onSuccess {
                    if (_activeTarget.value?.sessionId == sessionId) {
                        closeActiveTerminal()
                    }
                }
                .onFailure { _snackbar.tryEmit("End session failed: ${it.message}") }
        }
    }

    fun createWindowAndOpen(hostId: String, sessionId: String) {
        val client = clients[hostId] ?: return
        viewModelScope.launch {
            runCatching {
                val winId = client.createWindow(sessionId)
                val session = client.refreshSessionView(sessionId) ?: return@runCatching
                val win = session.windows.firstOrNull { it.windowId == winId } ?: session.windows.lastOrNull()
                val pane = win?.primaryPane
                if (win != null && pane != null) {
                    openPane(hostId, sessionId, win.windowId, pane.blockId)
                }
            }.onFailure { _snackbar.tryEmit("New tab failed: ${it.message}") }
        }
    }

    fun renameWindow(hostId: String, sessionId: String, windowId: String, newLabel: String) {
        val client = clients[hostId] ?: return
        viewModelScope.launch {
            runCatching { client.renameWindow(sessionId, windowId, newLabel) }
                .onFailure { _snackbar.tryEmit("Rename tab failed: ${it.message}") }
        }
    }

    fun closeWindow(hostId: String, sessionId: String, windowId: String) {
        val client = clients[hostId] ?: return
        viewModelScope.launch {
            runCatching { client.closeWindow(sessionId, windowId) }
                .onSuccess {
                    if (_activeTarget.value?.windowId == windowId) {
                        val session = findSession(hostId, sessionId)
                        val fallbackWin = session?.windows?.firstOrNull { it.windowId != windowId }
                        val fallbackPane = fallbackWin?.primaryPane
                        if (fallbackWin != null && fallbackPane != null) {
                            openPane(hostId, sessionId, fallbackWin.windowId, fallbackPane.blockId)
                        } else {
                            closeActiveTerminal()
                        }
                    }
                }
                .onFailure { _snackbar.tryEmit("Close tab failed: ${it.message}") }
        }
    }

    fun splitActivePane(direction: SplitDirection, anchorBlockId: String? = null) {
        val target = _activeTarget.value ?: return
        val client = clients[target.hostId] ?: return
        val anchor = anchorBlockId ?: target.blockId
        viewModelScope.launch {
            runCatching {
                val newBlockId = client.splitPane(target.sessionId, anchor, direction)
                if (!newBlockId.isNullOrBlank()) {
                    _zoomedBlockId.value = null
                    openPane(target.hostId, target.sessionId, target.windowId, newBlockId)
                }
            }.onFailure { _snackbar.tryEmit("Split failed: ${it.message}") }
        }
    }

    fun closePane(hostId: String, sessionId: String, windowId: String, blockId: String) {
        val client = clients[hostId] ?: return
        viewModelScope.launch {
            runCatching { client.closePane(sessionId, blockId) }
                .onSuccess {
                    if (_activeTarget.value?.blockId == blockId) {
                        val win = findWindow(hostId, sessionId, windowId)
                        val nextPane = win?.panes?.firstOrNull { it.blockId != blockId }
                        if (nextPane != null) {
                            openPane(hostId, sessionId, windowId, nextPane.blockId)
                        } else {
                            closeActiveTerminal()
                        }
                    }
                }
                .onFailure { _snackbar.tryEmit("Close pane failed: ${it.message}") }
        }
    }

    fun uploadFileUri(uri: Uri) {
        val target = _activeTarget.value ?: return
        val client = clients[target.hostId] ?: return
        val resolver = getApplication<Application>().contentResolver

        viewModelScope.launch(Dispatchers.IO) {
            var name = "upload"
            var size = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
            if (size <= 0L) {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) size = afd.length
                }
            }
            _uploadProgress.value = UploadProgress(name, 0f)
            runCatching {
                RexFileUploader.upload(
                    control = client,
                    sessionId = target.sessionId,
                    blockId = target.blockId,
                    fileName = name,
                    sizeBytes = size,
                    streamProvider = {
                        resolver.openInputStream(uri) ?: error("Could not read selected file")
                    },
                    onProgress = { frac ->
                        _uploadProgress.value = UploadProgress(name, frac)
                    },
                )
            }.onSuccess {
                _uploadProgress.value = null
                _snackbar.tryEmit("Uploaded $name")
            }.onFailure { err ->
                _uploadProgress.value = null
                _snackbar.tryEmit("Upload failed: ${err.message}")
            }
        }
    }

    fun notifyUser(message: String) {
        _snackbar.tryEmit(message)
    }

    fun setThemeMode(mode: ThemeMode) = prefs.updateSettings { it.copy(themeMode = mode) }
    fun setDynamicColor(enabled: Boolean) = prefs.updateSettings { it.copy(dynamicColor = enabled) }
    fun setAppIcon(icon: AppIcon) {
        if (settings.value.appIcon == icon) return
        prefs.updateSettings { it.copy(appIcon = icon) }
        applyAppIcon(getApplication(), icon)
    }
    fun setCursorShape(shape: CursorShape) = prefs.updateSettings { it.copy(cursorShape = shape) }
    fun setHapticsEnabled(enabled: Boolean) = prefs.updateSettings { it.copy(hapticsEnabled = enabled) }
    fun setKeepScreenOn(enabled: Boolean) = prefs.updateSettings { it.copy(keepScreenOn = enabled) }
    fun setAlwaysShowQuickKeys(enabled: Boolean) = prefs.updateSettings { it.copy(alwaysShowQuickKeys = enabled) }

    fun refreshAllHosts() {
        val status = refreshTailscaleStatus()
        val paused = isTailscalePaused(status)
        val currentClients = clients.values.toList()
        if (currentClients.isEmpty()) return
        currentClients.forEach { client ->
            if (client.isTailscale && paused) {
                client.pauseForVpn()
            } else {
                client.retryNow()
            }
        }
    }

    fun setPalette(paletteId: String) {
        prefs.updateSettings { it.copy(paletteId = paletteId) }
        val resolved = TerminalPalettes.resolve(paletteId, appIsDark)
        _paneControllers.value.values.forEach { it.applyPalette(resolved, pushToServer = true) }
    }

    fun setFontSize(sizeSp: Float) {
        prefs.updateSettings { it.copy(fontSizeSp = sizeSp.coerceIn(9f, 24f)) }
    }

    fun findSession(hostId: String, sessionId: String): SessionInfo? =
        hostSnapshots.value.firstOrNull { it.host.id == hostId }?.sessions?.firstOrNull { it.sessionId == sessionId }

    fun findWindow(hostId: String, sessionId: String, windowId: String): WindowInfo? =
        findSession(hostId, sessionId)?.windows?.firstOrNull { it.windowId == windowId }

    fun findPane(hostId: String, sessionId: String, windowId: String, blockId: String): PaneInfo? =
        findWindow(hostId, sessionId, windowId)?.panes?.firstOrNull { it.blockId == blockId }

    override fun onCleared() {
        super.onCleared()
        closeAllPaneControllers()
        clients.values.forEach { it.disconnect() }
        clients.clear()
    }
}
