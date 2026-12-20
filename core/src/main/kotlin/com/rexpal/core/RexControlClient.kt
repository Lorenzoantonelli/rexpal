package com.rexpal.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

class RexRpcException(
    val code: String,
    override val message: String,
    val status: Int = 500,
) : Exception("$code: $message")

class RexControlClient(
    val host: RexHost,
    private val endpoint: ResolvedEndpoint,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val appVersion: String = "1.1.0",
    private val canAutoConnect: () -> Boolean = { true },
) {
    companion object {
        const val SUBPROTOCOL = "rex.control.v1"
        const val CLIENT_API_MAX = 19
        const val CLIENT_API_MIN = 7
        const val MAX_AUTO_RECONNECT_ATTEMPTS = 3
        private const val REQUEST_TIMEOUT_MS = 15_000L
        private const val PROBE_TIMEOUT_MS = 1_500L
        internal const val FIRST_RETRY_MS = 300L

        internal fun shouldAutoReconnect(nextAttempt: Int, maxAttempts: Int = MAX_AUTO_RECONNECT_ATTEMPTS): Boolean =
            nextAttempt in 1..maxAttempts

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            // Covers TLS and WebSocket upgrade, which readTimeout(0) would otherwise let hang.
            .callTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<JSONObject>>()
    private val reqCounter = AtomicLong(0L)
    private val socketGen = AtomicLong(0L)
    private val started = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)

    @Volatile private var socket: WebSocket? = null
    @Volatile private var reconnectToken: String? = null
    @Volatile private var serverInfo: ServerInfo? = null
    @Volatile private var reconnectJob: Job? = null
    @Volatile private var probeJob: Job? = null
    private val attachedSessions = ConcurrentHashMap.newKeySet<String>()

    private data class WriteItem(
        val sessionId: String,
        val blockId: String,
        val text: String,
    )

    private val writeQueue = Channel<WriteItem>(capacity = 256)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _sessions = MutableStateFlow<List<SessionInfo>>(emptyList())
    val sessions: StateFlow<List<SessionInfo>> = _sessions.asStateFlow()

    private val _sessionsSynced = MutableStateFlow(false)
    val sessionsSynced: StateFlow<Boolean> = _sessionsSynced.asStateFlow()

    private val sessionMap = ConcurrentHashMap<String, SessionInfo>()
    private val metadataCache = ConcurrentHashMap<String, PaneMetadata>()

    private data class PaneMetadata(
        val title: String? = null,
        val pwd: String? = null,
        val processName: String? = null,
        val records: Map<String, ProgramStatus> = emptyMap(),
        val statusVersion: Long = 0L,
    ) {
        // OSC 7501 allows root ("") and child records to coexist; sorted keys break ties in favor of root.
        val status: ProgramStatus?
            get() = records.toSortedMap().values.maxByOrNull { it.activity }
    }

    // Missed events are never replayed after a drop, so clear on connect.
    private val hydratedPanes = ConcurrentHashMap.newKeySet<String>()

    // Rex leaves dismissing done records to each client; scope by blockId so panes never hide each other.
    private val seenRecords = ConcurrentHashMap.newKeySet<Pair<String, ProgramStatus>>()

    init {
        // Strict FIFO serialization for terminal writes, because Rex executes terminal.write concurrently.
        scope.launch {
            var carry: WriteItem? = null
            while (true) {
                val first = carry ?: writeQueue.receiveCatching().getOrNull() ?: break
                carry = null
                val combined = StringBuilder(first.text)
                // Coalesce queued bursts (e.g. mouse-wheel flings) for the same pane into one RPC.
                while (combined.length < 32_768) {
                    val next = writeQueue.tryReceive().getOrNull() ?: break
                    if (next.sessionId == first.sessionId && next.blockId == first.blockId) {
                        combined.append(next.text)
                    } else {
                        carry = next
                        break
                    }
                }
                val text = combined.toString()
                val limit = ((serverInfo?.maxMessageBytes ?: 65_536) / 4).coerceAtLeast(4096)
                var offset = 0
                while (offset < text.length) {
                    val end = min(offset + limit, text.length)
                    val chunk = text.substring(offset, end)
                    offset = end
                    runCatching {
                        call(
                            method = "com.superlogical.terminal.write",
                            payload = JSONObject()
                                .put("session_id", first.sessionId)
                                .put("block_id", first.blockId)
                                .put("args", JSONObject().put("data", chunk)),
                        )
                    }
                }
            }
        }
    }

    val isTailscale: Boolean
        get() = endpoint.isTailscale

    fun connect() {
        if (closed.get()) return
        if (!canAutoConnect()) {
            pauseForVpn()
            return
        }
        if (!started.compareAndSet(false, true)) {
            val st = _connectionState.value
            if (st is ConnectionState.Error || st is ConnectionState.Disconnected || st is ConnectionState.WaitingForVpn) {
                openSocket(attempt = 1)
            }
            return
        }
        openSocket(attempt = 1)
    }

    private fun dropSocket(closeCode: Int? = null, reason: String = ""): Long {
        _sessionsSynced.value = false
        val gen = socketGen.incrementAndGet()
        val prev = socket
        socket = null
        if (closeCode != null) prev?.close(closeCode, reason) else prev?.cancel()
        return gen
    }

    fun pauseForVpn() {
        if (closed.get()) return
        reconnectJob?.cancel()
        reconnectJob = null
        probeJob?.cancel()
        probeJob = null
        dropSocket()
        failAllPending(IllegalStateException("Tailscale VPN is off"))
        _connectionState.value = ConnectionState.WaitingForVpn
    }

    fun disconnect() {
        closed.set(true)
        reconnectJob?.cancel()
        probeJob?.cancel()
        writeQueue.close()
        failAllPending(IllegalStateException("Client disconnected"))
        dropSocket(1000, "User disconnected")
        _connectionState.value = ConnectionState.Disconnected
        scope.cancel()
    }

    fun retryNow() {
        if (closed.get()) return
        if (!canAutoConnect()) {
            pauseForVpn()
            return
        }
        started.set(true)
        reconnectJob?.cancel()
        reconnectJob = null
        probeJob?.cancel()
        probeJob = null
        openSocket(attempt = 1)
    }

    fun reconnectIfNeeded(probeIfConnected: Boolean = false) {
        if (closed.get()) return
        if (!canAutoConnect()) {
            pauseForVpn()
            return
        }
        when (val st = _connectionState.value) {
            is ConnectionState.Error -> if (!st.isAuthDenied) retryNow()
            ConnectionState.Disconnected,
            ConnectionState.WaitingForVpn,
            is ConnectionState.Reconnecting -> retryNow()
            is ConnectionState.Connected -> if (probeIfConnected && probeJob?.isActive != true) {
                val probedWs = socket ?: return retryNow()
                probeJob = scope.launch {
                    val alive = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                        try {
                            call("session.list")
                            true
                        } catch (_: RexRpcException) {
                            true
                        } catch (c: CancellationException) {
                            throw c
                        } catch (_: Throwable) {
                            false
                        }
                    } ?: false
                    if (!alive && !closed.get() && socket === probedWs) retryNow()
                }
            }
            // May be stuck connecting on a dead network.
            ConnectionState.Connecting -> if (probeIfConnected) retryNow()
        }
    }

    fun enqueueWrite(sessionId: String, blockId: String, text: String) {
        if (text.isEmpty() || closed.get()) return
        writeQueue.trySend(WriteItem(sessionId, blockId, text))
    }

    fun currentServerInfo(): ServerInfo? = serverInfo

    fun dataWebSocketUrl(): String = endpoint.dataWsUrl

    fun okHttpClient(): OkHttpClient = httpClient

    private fun openSocket(attempt: Int) {
        if (closed.get()) return
        if (!canAutoConnect()) {
            pauseForVpn()
            return
        }
        probeJob?.cancel()
        probeJob = null
        val gen = dropSocket()
        _connectionState.value = if (attempt <= 1) {
            ConnectionState.Connecting
        } else {
            ConnectionState.Reconnecting(attempt, null)
        }

        val req = Request.Builder()
            .url(endpoint.controlWsUrl)
            .header("Sec-WebSocket-Protocol", SUBPROTOCOL)
            .build()

        val ws = httpClient.newWebSocket(
            req,
            object : WebSocketListener() {
                private var welcomed = false

                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (socketGen.get() != gen || closed.get()) {
                        webSocket.cancel()
                        return
                    }
                    socket = webSocket
                    val hello = JSONObject()
                        .put("type", "hello")
                        .put("api_revision", CLIENT_API_MAX)
                        .put("api_min_revision", CLIENT_API_MIN)
                        .put(
                            "client",
                            JSONObject()
                                .put("kind", "app")
                                .put("platform", "other")
                                .put("name", "RexPal")
                                .put("version", appVersion),
                        )
                    reconnectToken?.let { hello.put("reconnect_token", it) }
                    webSocket.send(hello.toString())
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (socketGen.get() != gen || closed.get()) return
                    val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
                    when (msg.optString("type")) {
                        "welcome" -> {
                            welcomed = true
                            handleWelcome(msg)
                        }
                        "response" -> handleResponse(msg)
                        "event" -> handleEvent(msg)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (socketGen.get() != gen || closed.get()) return
                    val httpCode = response?.code
                    val errMsg = when {
                        httpCode == 403 -> "Access refused by Rex server (403). Check Tailscale identity or server permissions."
                        endpoint.isTailscale && (t.message?.contains("Unable to resolve host", true) == true ||
                            t.message?.contains("Failed to connect", true) == true) ->
                            "Could not reach ${endpoint.host}. Make sure the Tailscale app is connected."
                        else -> t.message ?: "Connection failed"
                    }
                    failAllPending(t)
                    if (httpCode == 403) {
                        _connectionState.value = ConnectionState.Error(errMsg, isAuthDenied = true)
                    } else {
                        scheduleReconnect(if (welcomed) 1 else attempt + 1, errMsg)
                    }
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (socketGen.get() != gen || closed.get()) return
                    failAllPending(IllegalStateException("WebSocket closed ($code): $reason"))
                    if (!closed.get()) {
                        if (code == 1000) {
                            _connectionState.value = ConnectionState.Disconnected
                        } else {
                            scheduleReconnect(if (welcomed) 1 else attempt + 1, reason.ifBlank { "Closed ($code)" })
                        }
                    }
                }
            },
        )
        if (socketGen.get() == gen && !closed.get()) {
            socket = ws
        } else {
            ws.cancel()
        }
    }

    private fun scheduleReconnect(nextAttempt: Int, reason: String?) {
        if (closed.get()) return
        if (!canAutoConnect()) {
            pauseForVpn()
            return
        }
        if (!shouldAutoReconnect(nextAttempt)) {
            reconnectJob?.cancel()
            reconnectJob = null
            _connectionState.value = ConnectionState.Error(reason ?: "Could not reach ${endpoint.host}")
            return
        }
        _connectionState.value = ConnectionState.Reconnecting(nextAttempt, reason)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(if (nextAttempt <= 1) FIRST_RETRY_MS else min(4_000L, 1_500L * (nextAttempt - 1)))
            openSocket(nextAttempt)
        }
    }

    private fun handleWelcome(msg: JSONObject) {
        val clientObj = msg.optJSONObject("client")
        val limitsObj = msg.optJSONObject("limits")
        val info = ServerInfo(
            apiRevision = msg.optInt("api_revision", CLIENT_API_MIN),
            serverRevision = msg.optInt("api_server_revision", msg.optInt("api_revision", CLIENT_API_MIN)),
            clientId = clientObj?.optString("id").orEmpty(),
            maxMessageBytes = limitsObj?.optInt("max_message_bytes", 1_048_576) ?: 1_048_576,
        )
        reconnectToken = clientObj?.optString("reconnect_token")?.takeIf { it.isNotBlank() }
        serverInfo = info
        hydratedPanes.clear()
        _sessionsSynced.value = false
        _connectionState.value = ConnectionState.Connected(info)

        scope.launch {
            runCatching { bootstrapAndSync() }
        }
    }

    private suspend fun bootstrapAndSync() {
        val bootstrap = runCatching {
            call(
                method = "session.bootstrap",
                payload = JSONObject().put("event_scope", "all"),
            )
        }.getOrNull()

        val sessionsArr = bootstrap?.optJSONArray("sessions")
            ?: runCatching {
                call(
                    method = "session.attach_all",
                    payload = JSONObject().put("event_scope", "all"),
                ).optJSONArray("sessions")
            }.getOrNull()
            ?: runCatching {
                call("session.list", JSONObject()).optJSONArray("sessions")
            }.getOrNull()

        val ids = mutableListOf<String>()
        if (sessionsArr == null) return
        for (i in 0 until sessionsArr.length()) {
            val s = sessionsArr.optJSONObject(i) ?: continue
            val sid = s.optString("session_id").ifBlank { s.optString("id") }
            if (sid.isNotBlank()) {
                ids.add(sid)
                val label = s.optString("label").takeIf { it.isNotBlank() }
                sessionMap.compute(sid) { _, existing ->
                    existing?.copy(label = label ?: existing.label)
                        ?: SessionInfo(sessionId = sid, label = label)
                }
            }
        }
        sessionMap.keys.retainAll(ids.toSet())
        publishSessions()

        val allViewsLoaded = coroutineScope {
            ids.map { sid -> async { runCatching { refreshSessionView(sid) }.getOrNull() != null } }
                .awaitAll()
                .all { it }
        }
        if (allViewsLoaded) {
            _sessionsSynced.value = true
        }

        for (sid in attachedSessions.toList()) {
            if (sessionMap.containsKey(sid)) {
                runCatching { attachSession(sid) }
            }
        }
    }

    private fun handleResponse(msg: JSONObject) {
        val id = msg.optString("id")
        val deferred = pending.remove(id) ?: return
        val err = msg.optJSONObject("error")
        if (err != null) {
            deferred.completeExceptionally(
                RexRpcException(
                    code = err.optString("code", "internal"),
                    message = err.optString("message", "Unknown Rex error"),
                    status = err.optInt("status", 500),
                ),
            )
        } else {
            deferred.complete(msg.optJSONObject("payload") ?: JSONObject())
        }
    }

    private fun handleEvent(msg: JSONObject) {
        val outer = msg.optJSONObject("payload") ?: return
        val eventType = outer.optString("type")
        val payload = outer.optJSONObject("payload") ?: JSONObject()

        when (eventType) {
            "session_created" -> {
                val sid = payload.optString("session_id").ifBlank { payload.optString("id") }
                if (sid.isNotBlank()) {
                    scope.launch { runCatching { refreshSessionView(sid) } }
                }
            }
            "session_destroyed" -> {
                val sid = payload.optString("session_id").ifBlank { payload.optString("id") }
                if (sid.isNotBlank()) {
                    sessionMap.remove(sid)
                    attachedSessions.remove(sid)
                    publishSessions()
                }
            }
            "session_event" -> {
                val sid = payload.optString("session_id")
                val inner = payload.optJSONObject("event") ?: return
                val innerType = inner.optString("type")
                val innerPayload = inner.optJSONObject("payload") ?: JSONObject()
                handleSessionEvent(sid, innerType, innerPayload)
            }
        }
    }

    private fun handleSessionEvent(sessionId: String, type: String, payload: JSONObject) {
        if (sessionId.isBlank()) return
        when (type) {
            "session_destroyed" -> {
                sessionMap.remove(sessionId)
                attachedSessions.remove(sessionId)
                publishSessions()
            }
            "session_label_changed" -> {
                val label = payload.optString("label").takeIf { it.isNotBlank() }
                if (sessionMap.computeIfPresent(sessionId) { _, s -> s.copy(label = label) } != null) {
                    publishSessions()
                }
            }
            "session_view_changed", "window_created", "window_closed", "block_created", "block_closed" -> {
                scope.launch { runCatching { refreshSessionView(sessionId) } }
            }
            "block_owner_changed" -> {
                val blockId = payload.optString("block_id")
                val owner = payload.optString("owner").takeIf { it.isNotBlank() }
                updatePane(sessionId, blockId) { it.copy(ownerClientId = owner) }
            }
            "block_event" -> {
                val blockId = payload.optString("block_id")
                val name = payload.optString("name")
                val evPayload = payload.optJSONObject("payload") ?: JSONObject()
                handleBlockEvent(sessionId, blockId, name, evPayload)
            }
        }
    }

    private fun handleBlockEvent(sessionId: String, blockId: String, name: String, payload: JSONObject) {
        if (blockId.isBlank()) return
        val updated = metadataCache.compute(blockId) { _, cached ->
            applyBlockEvent(blockId, cached ?: PaneMetadata(), name, payload)
        }!!
        updatePane(sessionId, blockId) { pane ->
            pane.copy(
                title = updated.title ?: pane.title,
                pwd = updated.pwd ?: pane.pwd,
                processName = updated.processName ?: pane.processName,
                status = updated.status,
            )
        }
    }

    private fun applyBlockEvent(blockId: String, prev: PaneMetadata, name: String, payload: JSONObject): PaneMetadata =
        when (name) {
            "title_changed" -> prev.copy(title = payload.optString("title").takeIf { it.isNotBlank() })
            "pwd_changed" -> prev.copy(pwd = payload.optString("pwd").ifBlank { payload.optString("path") }.takeIf { it.isNotBlank() })
            "process_changed" -> prev.copy(processName = parseForegroundProcessName(payload))
            "program_status_changed" -> {
                val record = payload.optJSONObject("record") ?: payload
                val id = record.optString("id")
                val status = parseProgramStatus(record)?.takeIf { (blockId to it) !in seenRecords }
                prev.copy(
                    records = if (status == null) prev.records - id else prev.records + (id to status),
                    statusVersion = prev.statusVersion + 1,
                )
            }
            "program_status_removed" -> {
                val ids = payload.optJSONArray("ids")
                val remaining = if (ids == null) {
                    emptyMap()
                } else {
                    prev.records - (0 until ids.length()).map(ids::optString).toSet()
                }
                prev.copy(records = remaining, statusVersion = prev.statusVersion + 1)
            }
            else -> prev
        }

    private fun updatePane(sessionId: String, blockId: String, transform: (PaneInfo) -> PaneInfo) {
        sessionMap.computeIfPresent(sessionId) { _, current ->
            current.copy(
                windows = current.windows.map { win ->
                    if (win.panes.any { it.blockId == blockId }) {
                        win.copy(panes = win.panes.map { if (it.blockId == blockId) transform(it) else it })
                    } else {
                        win
                    }
                },
            )
        }
        publishSessions()
    }

    private fun publishSessions() {
        _sessions.update { sessionMap.values.sortedBy { it.displayTitle.lowercase() } }
    }

    fun markSeen(sessionId: String, blockId: String) {
        val updated = metadataCache.computeIfPresent(blockId) { _, meta ->
            val done = meta.records.filterValues { it.activity == ProgramActivity.DONE }
            if (done.isEmpty()) return@computeIfPresent meta
            done.values.forEach { seenRecords.add(blockId to it) }
            meta.copy(records = meta.records - done.keys, statusVersion = meta.statusVersion + 1)
        } ?: return
        updatePane(sessionId, blockId) { it.copy(status = updated.status) }
    }

    suspend fun call(method: String, payload: JSONObject = JSONObject()): JSONObject {
        val ws = socket ?: throw IllegalStateException("Not connected to ${host.name}")
        val id = "r${reqCounter.incrementAndGet()}"
        val deferred = CompletableDeferred<JSONObject>()
        pending[id] = deferred

        val envelope = JSONObject()
            .put("type", "request")
            .put("id", id)
            .put("method", method)
            .put("payload", payload)

        if (!ws.send(envelope.toString())) {
            pending.remove(id)
            throw IllegalStateException("Failed to send RPC $method")
        }

        return try {
            withTimeout(REQUEST_TIMEOUT_MS) { deferred.await() }
        } catch (t: Throwable) {
            pending.remove(id)
            throw t
        }
    }

    suspend fun refreshSessionView(sessionId: String): SessionInfo? {
        val payload = try {
            call("session.view", JSONObject().put("session_id", sessionId))
        } catch (e: RexRpcException) {
            if (e.code == "session_not_found" || e.code == "not_found" || e.status == 404) {
                sessionMap.remove(sessionId)
                attachedSessions.remove(sessionId)
                publishSessions()
                return null
            }
            throw e
        }
        var parsed: SessionInfo? = null
        sessionMap.compute(sessionId) { _, _ ->
            parseSessionView(sessionId, payload).also { parsed = it }.takeIf { it.windows.isNotEmpty() }
        }
        val result = parsed ?: return null
        if (result.windows.isEmpty()) {
            attachedSessions.remove(sessionId)
            publishSessions()
            return null
        }
        publishSessions()

        for (win in result.windows) {
            for (pane in win.panes) {
                if (hydratedPanes.add(pane.blockId)) {
                    scope.launch { hydratePaneMetadata(sessionId, pane.blockId) }
                }
            }
        }
        return result
    }

    private suspend fun hydratePaneMetadata(sessionId: String, blockId: String) = coroutineScope {
        launch { runCatching { hydrateStatus(sessionId, blockId) } }
        val title = async {
            runCatching {
                callBlock("com.superlogical.terminal.title", sessionId, blockId).optString("title").takeIf { it.isNotBlank() }
            }.getOrNull()
        }
        val pwd = async {
            runCatching {
                val res = callBlock("com.superlogical.terminal.pwd", sessionId, blockId)
                res.optString("pwd").ifBlank { res.optString("path") }.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
        val process = async {
            runCatching {
                parseForegroundProcessName(callBlock("com.superlogical.terminal.process", sessionId, blockId))
            }.getOrNull()
        }
        val (newTitle, newPwd, newProcess) = awaitAll(title, pwd, process)
        metadataCache.compute(blockId) { _, cached ->
            (cached ?: PaneMetadata()).let {
                it.copy(
                    title = newTitle ?: it.title,
                    pwd = newPwd ?: it.pwd,
                    processName = newProcess ?: it.processName,
                )
            }
        }
        updatePane(sessionId, blockId) { pane ->
            pane.copy(
                title = newTitle ?: pane.title,
                pwd = newPwd ?: pane.pwd,
                processName = newProcess ?: pane.processName,
            )
        }
    }

    private suspend fun hydrateStatus(sessionId: String, blockId: String) {
        repeat(3) {
            val beforeVersion = metadataCache[blockId]?.statusVersion ?: 0L
            val res = callBlock("com.superlogical.terminal.program_status", sessionId, blockId)
            val list = res.optJSONArray("records")
            val records = if (list != null) {
                (0 until list.length()).mapNotNull { i ->
                    val record = list.optJSONObject(i) ?: return@mapNotNull null
                    parseProgramStatus(record)
                        ?.takeIf { (blockId to it) !in seenRecords }
                        ?.let { record.optString("id") to it }
                }.toMap()
            } else {
                parseProgramStatus(res)
                    ?.takeIf { (blockId to it) !in seenRecords }
                    ?.let { mapOf(res.optString("id") to it) }
                    .orEmpty()
            }
            var applied = false
            val updated = metadataCache.compute(blockId) { _, cached ->
                val current = cached ?: PaneMetadata()
                // An event landed during the RPC; retry with fresh state.
                if (current.statusVersion != beforeVersion) {
                    current
                } else {
                    applied = true
                    current.copy(records = records, statusVersion = current.statusVersion + 1)
                }
            }
            if (applied && updated != null) {
                updatePane(sessionId, blockId) { it.copy(status = updated.status) }
                return
            }
        }
    }

    private suspend fun callBlock(
        method: String,
        sessionId: String,
        blockId: String,
        args: JSONObject = JSONObject(),
    ): JSONObject = call(
        method = method,
        payload = JSONObject()
            .put("session_id", sessionId)
            .put("block_id", blockId)
            .put("args", args),
    )

    suspend fun attachSession(sessionId: String): SessionInfo {
        val res = call("session.attach", JSONObject().put("session_id", sessionId))
        attachedSessions.add(sessionId)
        val viewObj = res.optJSONObject("view") ?: res
        val parsed = sessionMap.compute(sessionId) { _, _ -> parseSessionView(sessionId, viewObj) }!!
        publishSessions()
        return parsed
    }

    suspend fun detachSession(sessionId: String) {
        attachedSessions.remove(sessionId)
        runCatching { call("session.detach", JSONObject().put("session_id", sessionId)) }
    }

    suspend fun createSession(label: String? = null): SessionInfo? {
        val payload = JSONObject().put(
            "initial_windows",
            JSONArray().put(
                JSONObject().put(
                    "layout",
                    JSONObject().put("block", JSONObject().put("flavor", "com.superlogical.terminal.shell")),
                ),
            ),
        )
        if (!label.isNullOrBlank()) payload.put("label", label.trim())
        val res = call("session.create", payload)
        val sid = res.optString("session_id").ifBlank { res.optString("id") }
        return refreshSessionView(sid)
    }

    suspend fun renameSession(sessionId: String, label: String) {
        val trimmed = label.trim()
        call("session.set_label", JSONObject().put("session_id", sessionId).put("label", trimmed))
        if (sessionMap.computeIfPresent(sessionId) { _, s -> s.copy(label = trimmed) } != null) {
            publishSessions()
        }
    }

    suspend fun destroySession(sessionId: String) {
        call("session.destroy", JSONObject().put("session_id", sessionId))
        sessionMap.remove(sessionId)
        attachedSessions.remove(sessionId)
        publishSessions()
    }

    suspend fun createWindow(sessionId: String, label: String? = null): String {
        val payload = JSONObject()
            .put("session_id", sessionId)
            .put("focus", false)
            .put(
                "layout",
                JSONObject().put("block", JSONObject().put("flavor", "com.superlogical.terminal.shell")),
            )
        if (!label.isNullOrBlank()) payload.put("window_label", label.trim())
        val res = call("session.new_window", payload)
        val windowId = res.optString("window_id")
        refreshSessionView(sessionId)
        return windowId
    }

    suspend fun renameWindow(sessionId: String, windowId: String, label: String) {
        call(
            "session.set_window_label",
            JSONObject()
                .put("session_id", sessionId)
                .put("window_id", windowId)
                .put("label", label.trim()),
        )
        refreshSessionView(sessionId)
    }

    suspend fun closeWindow(sessionId: String, windowId: String) {
        call("session.close_window", JSONObject().put("session_id", sessionId).put("window_id", windowId))
        refreshSessionView(sessionId)
    }

    suspend fun splitPane(
        sessionId: String,
        anchorBlockId: String,
        direction: SplitDirection,
        ratio: Double = 0.5,
    ): String? {
        val payload = JSONObject()
            .put("session_id", sessionId)
            .put("anchor_id", anchorBlockId)
            .put("direction", direction.wireValue)
            .put("side", "after")
            .put("ratio", ratio)
            .put("focus", false)
            .put(
                "layout",
                JSONObject().put("block", JSONObject().put("flavor", "com.superlogical.terminal.shell")),
            )
        val res = call("session.new_split", payload)
        val newIds = res.optJSONArray("block_ids")
        val newBlockId = if (newIds != null && newIds.length() > 0) newIds.optString(0) else null
        refreshSessionView(sessionId)
        return newBlockId
    }

    suspend fun renamePane(sessionId: String, blockId: String, label: String) {
        call(
            "session.set_block_label",
            JSONObject()
                .put("session_id", sessionId)
                .put("block_id", blockId)
                .put("label", label.trim()),
        )
        refreshSessionView(sessionId)
    }

    suspend fun closePane(sessionId: String, blockId: String) {
        call("block.close", JSONObject().put("session_id", sessionId).put("block_id", blockId))
        refreshSessionView(sessionId)
    }

    suspend fun ownBlock(sessionId: String, blockId: String, take: Boolean = true): String? {
        val res = call(
            "session.own_block",
            JSONObject()
                .put("session_id", sessionId)
                .put("block_ids", JSONArray().put(blockId))
                .put("mode", if (take) "take" else "request"),
        )
        val blocks = res.optJSONArray("blocks")
        val owner = blocks?.optJSONObject(0)?.optString("owner")?.takeIf { it.isNotBlank() }
        updatePane(sessionId, blockId) { it.copy(ownerClientId = owner) }
        return owner
    }

    suspend fun disownBlock(sessionId: String, blockId: String? = null) {
        val payload = JSONObject().put("session_id", sessionId)
        if (blockId != null) {
            payload.put("block_ids", JSONArray().put(blockId))
        }
        call("session.disown_block", payload)
        if (blockId != null) {
            updatePane(sessionId, blockId) { it.copy(ownerClientId = null) }
        }
    }

    suspend fun resizeTerminal(
        sessionId: String,
        blockId: String,
        columns: Int,
        rows: Int,
        cellWidthPx: Int = 0,
        cellHeightPx: Int = 0,
    ) {
        val args = JSONObject()
            .put("columns", columns.coerceAtLeast(10))
            .put("rows", rows.coerceAtLeast(4))
        if (cellWidthPx > 0) args.put("cell_width_px", cellWidthPx)
        if (cellHeightPx > 0) args.put("cell_height_px", cellHeightPx)
        callBlock("com.superlogical.terminal.resize", sessionId, blockId, args)
    }

    suspend fun sendPaste(sessionId: String, blockId: String, text: String) {
        call(
            "block.event",
            JSONObject()
                .put("session_id", sessionId)
                .put("block_id", blockId)
                .put(
                    "event",
                    JSONObject()
                        .put("type", "paste")
                        .put("payload", JSONObject().put("text", text)),
                ),
        )
    }

    suspend fun setTerminalTheme(
        sessionId: String,
        blockId: String,
        scheme: String,
        backgroundHex: String,
        foregroundHex: String,
        cursorHex: String,
        paletteHex: List<String>,
    ) {
        val pal = JSONArray()
        paletteHex.forEachIndexed { i, hex -> pal.put("$i=$hex") }
        callBlock(
            "com.superlogical.terminal.set_theme",
            sessionId,
            blockId,
            JSONObject()
                .put("scheme", scheme)
                .put("background", backgroundHex)
                .put("foreground", foregroundHex)
                .put("cursor", cursorHex)
                .put("palette", pal),
        )
    }

    suspend fun requestDataTicket(
        sessionId: String,
        blockId: String,
        subprotocol: String = RexDataProtocol.SUBPROTOCOL_TERMINAL,
        dataRefId: String = "terminal",
    ): DataTicket {
        val res = call(
            "data.connect",
            JSONObject()
                .put("session_id", sessionId)
                .put("block_id", blockId)
                .put("data_ref_id", dataRefId)
                .put("subprotocol", subprotocol),
        )
        return DataTicket(
            ticket = res.getString("ticket"),
            expiresInMs = res.optLong("expires_in_ms", 60_000L),
        )
    }

    suspend fun beginUpload(
        sessionId: String,
        blockId: String,
        fileName: String,
        sizeBytes: Long,
    ): DataTicket {
        val ref = "upload:${UUID.randomUUID()}"
        val res = callBlock(
            "com.superlogical.terminal.upload_begin",
            sessionId,
            blockId,
            JSONObject()
                .put("ref", ref)
                .put("name", fileName)
                .put("size", sizeBytes),
        )
        return DataTicket(
            ticket = res.getString("ticket"),
            expiresInMs = res.optLong("expires_in_ms", 60_000L),
        )
    }

    private fun failAllPending(error: Throwable) {
        val keys = pending.keys.toList()
        for (k in keys) {
            pending.remove(k)?.completeExceptionally(error)
        }
    }

    private fun parseSessionView(fallbackSessionId: String, view: JSONObject): SessionInfo {
        val sid = view.optString("session_id").ifBlank { fallbackSessionId }
        val label = view.optString("label").takeIf { it.isNotBlank() }
        val revision = view.optLong("revision", 0L)
        val activeWindowId = view.optString("active_window_id").takeIf { it.isNotBlank() }

        val windowsArr = view.optJSONArray("windows") ?: JSONArray()
        val windows = mutableListOf<WindowInfo>()
        for (i in 0 until windowsArr.length()) {
            val w = windowsArr.optJSONObject(i) ?: continue
            val winId = w.optString("window_id").ifBlank { w.optString("id") }
            val winLabel = w.optString("label").takeIf { it.isNotBlank() }
            val focusedBlockId = w.optString("focused_block_id").takeIf { it.isNotBlank() }
            val zoomedBlockId = w.optString("zoomed_block_id").takeIf { it.isNotBlank() }

            val panes = mutableListOf<PaneInfo>()
            val layers = w.optJSONArray("layers")
            if (layers != null && layers.length() > 0) {
                for (li in 0 until layers.length()) {
                    val layer = layers.optJSONObject(li) ?: continue
                    val isFloating = layer.optString("kind").equals("floating", true) || li > 0
                    val layerBounds = parseRectValue(layer.opt("bounds")) ?: RectFraction.Full
                    val rectMap = mutableMapOf<String, RectFraction>()
                    layer.optJSONObject("layout")?.let { collectLayoutRects(it, layerBounds, rectMap) }

                    val blocksArr = layer.optJSONArray("blocks")
                    if (blocksArr != null) {
                        for (bi in 0 until blocksArr.length()) {
                            val b = blocksArr.optJSONObject(bi) ?: continue
                            val bid = b.optString("block_id").ifBlank { b.optString("id") }
                            if (bid.isBlank()) continue
                            val cached = metadataCache[bid]
                            val rect = rectMap[bid]
                                ?: parseRectValue(b.opt("rect"))
                                ?: RectFraction.Full
                            panes.add(
                                PaneInfo(
                                    blockId = bid,
                                    label = b.optString("label").takeIf { it.isNotBlank() },
                                    title = cached?.title ?: b.optString("title").takeIf { it.isNotBlank() },
                                    pwd = cached?.pwd ?: b.optString("pwd").takeIf { it.isNotBlank() },
                                    processName = cached?.processName ?: b.optString("process").takeIf { it.isNotBlank() },
                                    ownerClientId = b.optString("owner").ifBlank { b.optString("owner_client_id") }.takeIf { it.isNotBlank() },
                                    rect = rect,
                                    status = cached?.status,
                                    isFloating = isFloating,
                                ),
                            )
                        }
                    } else {
                        for ((bid, rect) in rectMap) {
                            val cached = metadataCache[bid]
                            panes.add(
                                PaneInfo(
                                    blockId = bid,
                                    title = cached?.title,
                                    pwd = cached?.pwd,
                                    processName = cached?.processName,
                                    rect = rect,
                                    status = cached?.status,
                                    isFloating = isFloating,
                                ),
                            )
                        }
                    }
                }
            }
            windows.add(
                WindowInfo(
                    windowId = winId,
                    label = winLabel,
                    focusedBlockId = focusedBlockId,
                    zoomedBlockId = zoomedBlockId,
                    panes = panes,
                ),
            )
        }
        return SessionInfo(
            sessionId = sid,
            label = label,
            revision = revision,
            activeWindowId = activeWindowId,
            windows = windows,
        )
    }

    private fun parseRectValue(raw: Any?): RectFraction? = when (raw) {
        is JSONArray -> if (raw.length() >= 4) {
            RectFraction(
                x = raw.optDouble(0, 0.0).toFloat().coerceIn(0f, 1f),
                y = raw.optDouble(1, 0.0).toFloat().coerceIn(0f, 1f),
                w = raw.optDouble(2, 1.0).toFloat().coerceIn(0.05f, 1f),
                h = raw.optDouble(3, 1.0).toFloat().coerceIn(0.05f, 1f),
            )
        } else {
            null
        }
        is JSONObject -> RectFraction(
            x = raw.optDouble("x", 0.0).toFloat().coerceIn(0f, 1f),
            y = raw.optDouble("y", 0.0).toFloat().coerceIn(0f, 1f),
            w = raw.optDouble("w", raw.optDouble("width", 1.0)).toFloat().coerceIn(0.05f, 1f),
            h = raw.optDouble("h", raw.optDouble("height", 1.0)).toFloat().coerceIn(0.05f, 1f),
        )
        else -> null
    }

    internal fun collectLayoutRects(node: JSONObject, bounds: RectFraction, out: MutableMap<String, RectFraction>) {
        val blockId = node.optString("block_id")
            .ifBlank { node.optJSONObject("block")?.optString("block_id").orEmpty() }
            .ifBlank { node.optJSONObject("block")?.optString("id").orEmpty() }
        if (blockId.isNotBlank()) {
            val localRect = parseRectValue(node.opt("rect"))
            out[blockId] = if (localRect != null) {
                RectFraction(
                    x = (bounds.x + localRect.x * bounds.w).coerceIn(0f, 1f),
                    y = (bounds.y + localRect.y * bounds.h).coerceIn(0f, 1f),
                    w = (localRect.w * bounds.w).coerceIn(0.05f, 1f),
                    h = (localRect.h * bounds.h).coerceIn(0.05f, 1f),
                )
            } else {
                bounds
            }
            return
        }
        val split = node.optJSONObject("split") ?: node
        val first = split.optJSONObject("before") ?: split.optJSONObject("first") ?: split.optJSONObject("a")
        val second = split.optJSONObject("after") ?: split.optJSONObject("second") ?: split.optJSONObject("b")
        if (first != null && second != null) {
            val hasExplicitRects = first.has("rect") || second.has("rect")
            if (hasExplicitRects) {
                collectLayoutRects(first, bounds, out)
                collectLayoutRects(second, bounds, out)
            } else {
                val ratio = split.optDouble("ratio", 0.5).toFloat().coerceIn(0.1f, 0.9f)
                val vertical = split.optString("direction").equals("vertical", true)
                if (vertical) {
                    val h1 = bounds.h * ratio
                    collectLayoutRects(first, bounds.copy(h = h1), out)
                    collectLayoutRects(second, bounds.copy(y = bounds.y + h1, h = bounds.h - h1), out)
                } else {
                    val w1 = bounds.w * ratio
                    collectLayoutRects(first, bounds.copy(w = w1), out)
                    collectLayoutRects(second, bounds.copy(x = bounds.x + w1, w = bounds.w - w1), out)
                }
            }
        }
    }

    internal fun parseForegroundProcessName(obj: JSONObject): String? {
        val fg = obj.optJSONObject("foreground")
        val raw = if (fg != null) {
            listOf("script", "argv0", "invoked_path", "name")
                .firstNotNullOfOrNull { key -> fg.optString(key).trim().takeIf { it.isNotEmpty() } }
        } else {
            obj.optString("name").ifBlank { obj.optString("process") }.trim().takeIf { it.isNotEmpty() }
        } ?: return null
        return raw.substringAfterLast('/').removePrefix("-").takeIf { it.isNotEmpty() }
    }

    internal fun parseProgramStatus(obj: JSONObject): ProgramStatus? {
        val state = obj.optString("state").ifBlank { obj.optString("status") }.lowercase()
        val attention = obj.optBoolean("attention", false) ||
            state in setOf("blocked", "waiting", "input", "approval", "prompt", "needs_input", "attention")
        val error = state in setOf("error", "failed")
        val working = obj.optBoolean("working", false) ||
            state in setOf("working", "running", "busy", "thinking", "active")

        val activity = when {
            attention -> ProgramActivity.WAITING
            error -> ProgramActivity.ERROR
            working -> ProgramActivity.WORKING
            state == "done" -> ProgramActivity.DONE
            else -> ProgramActivity.IDLE
        }
        // effective_app falls back to the parent's name for child records.
        val program = obj.optString("effective_app")
            .ifBlank { obj.optString("app") }
            .ifBlank { obj.optString("program") }
            .ifBlank { obj.optString("name") }
            .takeIf { it.isNotBlank() }
        val label = obj.optString("msg")
            .ifBlank { obj.optString("label") }
            .ifBlank { obj.optString("message") }
            .takeIf { it.isNotBlank() }
        val detail = obj.optString("detail").takeIf { it.isNotBlank() }
        if (activity == ProgramActivity.IDLE && program == null && label == null) return null
        return ProgramStatus(activity, program, label, detail, updatedAt = obj.optString("updated_at"))
    }
}
