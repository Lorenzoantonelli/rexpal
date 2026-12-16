package com.rexpal.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

sealed interface StreamState {
    data object Idle : StreamState
    data object Connecting : StreamState
    data object LoadingSnapshot : StreamState
    data object Live : StreamState
    data class Reconnecting(val attempt: Int) : StreamState
    data object PaneClosed : StreamState
    data class Error(val message: String) : StreamState
}

interface TerminalStreamSink {
    fun onSnapshotReset()
    fun onSnapshotBytes(bytes: ByteArray, reachedReady: Boolean, reachedFinish: Boolean)
    fun onLiveVtBytes(bytes: ByteArray)
    fun onApcEvent(event: TerminalApcEvent)
}

class RexTerminalStream(
    private val control: RexControlClient,
    val sessionId: String,
    val blockId: String,
    private val sink: TerminalStreamSink,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val socketGen = AtomicLong(0L)

    @Volatile private var socket: WebSocket? = null
    @Volatile private var reconnectToken: ByteArray? = null
    @Volatile private var channelNonce: ULong = 0uL
    @Volatile private var consumedBytes: Long = 0L
    @Volatile private var boundaryTracker = SnapshotBoundaryTracker()
    @Volatile private var apcScanner: RexApcScanner? = null
    @Volatile private var connectJob: Job? = null

    private val _state = MutableStateFlow<StreamState>(StreamState.Idle)
    val state: StateFlow<StreamState> = _state.asStateFlow()

    private fun canResume(): Boolean = reconnectToken != null && boundaryTracker.isFinished

    fun start() {
        if (closed.get() || !started.compareAndSet(false, true)) return
        _state.value = StreamState.Connecting
        observeControlConnection()
        connectJob = scope.launch { openFresh(attempt = 0) }
    }

    fun reconnect(force: Boolean = false) {
        if (closed.get() || !started.get()) return
        val currentState = _state.value
        if (currentState is StreamState.PaneClosed) return
        if (!force && (currentState is StreamState.Live || currentState is StreamState.Connecting || currentState is StreamState.LoadingSnapshot)) {
            return
        }
        when (val conn = control.connectionState.value) {
            ConnectionState.WaitingForVpn -> {
                cancelActiveTransport()
                _state.value = StreamState.Error("Tailscale VPN is off")
            }
            ConnectionState.Connecting, is ConnectionState.Reconnecting -> {
                // Control is already reconnecting; observeControlConnection will resume the stream once Connected.
                connectJob?.cancel()
                connectJob = null
                if (force) cancelActiveSocket()
                _state.value = StreamState.Reconnecting(1)
            }
            is ConnectionState.Connected -> {
                connectJob?.cancel()
                connectJob = null
                if (canResume()) {
                    openResume(attempt = 1)
                } else {
                    connectJob = scope.launch { openFresh(attempt = 0) }
                }
            }
            is ConnectionState.Error -> {
                cancelActiveTransport()
                _state.value = StreamState.Error(conn.message)
            }
            ConnectionState.Disconnected -> Unit
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        socketGen.incrementAndGet()
        connectJob?.cancel()
        val prev = socket
        socket = null
        prev?.close(1000, "Pane closed locally")
        scope.cancel()
    }

    private fun observeControlConnection() {
        scope.launch {
            var sawNonConnected = false
            control.connectionState.collect { connState ->
                if (closed.get()) return@collect
                when (connState) {
                    is ConnectionState.Connected -> {
                        val st = _state.value
                        val shouldRecover = st is StreamState.Error ||
                            st is StreamState.Reconnecting ||
                            (sawNonConnected && st is StreamState.Live)
                        sawNonConnected = false
                        if (shouldRecover) reconnect(force = true)
                    }
                    ConnectionState.WaitingForVpn -> {
                        sawNonConnected = true
                        cancelActiveTransport()
                        if (_state.value !is StreamState.PaneClosed) {
                            _state.value = StreamState.Error("Tailscale VPN is off")
                        }
                    }
                    is ConnectionState.Error -> {
                        sawNonConnected = true
                        val st = _state.value
                        if (st is StreamState.Reconnecting || st is StreamState.Connecting || st is StreamState.Live) {
                            cancelActiveTransport()
                            _state.value = StreamState.Error(connState.message)
                        }
                    }
                    else -> sawNonConnected = true
                }
            }
        }
    }

    private fun cancelActiveSocket() {
        socketGen.incrementAndGet()
        val prev = socket
        socket = null
        prev?.cancel()
    }

    private fun cancelActiveTransport() {
        connectJob?.cancel()
        connectJob = null
        cancelActiveSocket()
    }

    private suspend fun openFresh(attempt: Int) {
        if (closed.get()) return
        _state.value = if (attempt == 0) StreamState.Connecting else StreamState.Reconnecting(attempt)
        try {
            val ticket = control.requestDataTicket(
                sessionId = sessionId,
                blockId = blockId,
                subprotocol = RexDataProtocol.SUBPROTOCOL_TERMINAL,
                dataRefId = "terminal",
            )
            reconnectToken = null
            consumedBytes = 0L
            boundaryTracker = SnapshotBoundaryTracker()
            sink.onSnapshotReset()
            openDataWebSocket(
                handshakeFrame = RexDataProtocol.encodeHello(ticket.ticket),
                isResume = false,
                attempt = attempt,
            )
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            if (!closed.get()) {
                if (t is RexRpcException && (
                        t.code == "not_found" ||
                            t.code == "block_not_found" ||
                            t.code == "session_not_found" ||
                            t.status == 404
                        )
                ) {
                    _state.value = StreamState.PaneClosed
                } else {
                    scheduleReconnect(attempt + 1, useResume = false, reason = t.message)
                }
            }
        }
    }

    private fun openResume(attempt: Int) {
        val token = reconnectToken
        if (token == null || closed.get()) {
            connectJob?.cancel()
            connectJob = scope.launch { openFresh(attempt) }
            return
        }
        _state.value = StreamState.Reconnecting(attempt)
        openDataWebSocket(
            handshakeFrame = RexDataProtocol.encodeResume(token, consumedBytes),
            isResume = true,
            attempt = attempt,
        )
    }

    private fun openDataWebSocket(handshakeFrame: ByteArray, isResume: Boolean, attempt: Int) {
        val gen = socketGen.incrementAndGet()
        val prev = socket
        socket = null
        prev?.cancel()

        val req = Request.Builder()
            .url(control.dataWebSocketUrl())
            .header("Sec-WebSocket-Protocol", RexDataProtocol.SUBPROTOCOL_TERMINAL)
            .build()

        val ws = control.okHttpClient().newWebSocket(
            req,
            object : WebSocketListener() {
                private var welcomed = false

                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (socketGen.get() != gen || closed.get()) {
                        webSocket.cancel()
                        return
                    }
                    socket = webSocket
                    webSocket.send(handshakeFrame.toByteString())
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (socketGen.get() != gen || closed.get()) return
                    val raw = bytes.toByteArray()
                    if (!welcomed) {
                        when (val reply = RexDataProtocol.parseHandshakeReply(raw)) {
                            is DataHandshakeReply.Welcome -> {
                                welcomed = true
                                reconnectToken = reply.reconnectToken
                                channelNonce = reply.channelNonce
                                apcScanner = RexApcScanner(reply.channelNonce)
                                _state.value = if (boundaryTracker.isFinished) {
                                    StreamState.Live
                                } else {
                                    StreamState.LoadingSnapshot
                                }
                            }
                            is DataHandshakeReply.Reject -> {
                                socketGen.incrementAndGet()
                                socket = null
                                webSocket.close(1000, reply.message)
                                if (reply.reasonCode == 0x03 && !isResume) {
                                    _state.value = StreamState.PaneClosed
                                } else if (isResume) {
                                    // Resume token expired (e.g. after standby); immediately fall back to a fresh snapshot.
                                    reconnectToken = null
                                    connectJob?.cancel()
                                    connectJob = scope.launch { openFresh(attempt) }
                                } else {
                                    scheduleReconnect(attempt + 1, useResume = false, reason = reply.message)
                                }
                            }
                        }
                        return
                    }

                    consumedBytes += raw.size.toLong()
                    if (!boundaryTracker.isFinished) {
                        val split = boundaryTracker.feed(raw)
                        if (split.snapshotBytes.isNotEmpty() || split.reachedReady || split.reachedFinish) {
                            sink.onSnapshotBytes(split.snapshotBytes, split.reachedReady, split.reachedFinish)
                        }
                        if (split.reachedReady || split.reachedFinish) {
                            _state.value = StreamState.Live
                        }
                        if (split.liveVtBytes.isNotEmpty()) {
                            deliverLiveVt(split.liveVtBytes)
                        }
                    } else {
                        deliverLiveVt(raw)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (socketGen.get() != gen || closed.get()) return
                    scheduleReconnect(if (welcomed) 1 else attempt + 1, useResume = canResume(), reason = t.message)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (socketGen.get() != gen || closed.get()) return
                    val nextAttempt = if (welcomed) 1 else attempt + 1
                    when (code) {
                        4000 -> _state.value = StreamState.PaneClosed
                        1000 -> Unit
                        1013 -> scheduleReconnect(nextAttempt, useResume = false, reason = reason)
                        else -> scheduleReconnect(nextAttempt, useResume = canResume(), reason = reason)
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

    private fun deliverLiveVt(bytes: ByteArray) {
        val scanner = apcScanner ?: return
        val scanned = scanner.scan(bytes)
        if (scanned.vtBytes.isNotEmpty()) {
            sink.onLiveVtBytes(scanned.vtBytes)
        }
        for (ev in scanned.events) {
            sink.onApcEvent(ev)
        }
    }

    private fun scheduleReconnect(nextAttempt: Int, useResume: Boolean, reason: String?) {
        if (closed.get()) return
        if (control.connectionState.value is ConnectionState.WaitingForVpn) {
            _state.value = StreamState.Error("Tailscale VPN is off")
            return
        }
        if (nextAttempt > RexControlClient.MAX_AUTO_RECONNECT_ATTEMPTS) {
            _state.value = StreamState.Error(reason ?: "Terminal stream disconnected")
            return
        }
        _state.value = StreamState.Reconnecting(nextAttempt)
        connectJob?.cancel()
        connectJob = scope.launch {
            delay(if (nextAttempt <= 1) RexControlClient.FIRST_RETRY_MS else min(4_000L, 1_000L * nextAttempt))
            if (useResume && canResume()) {
                openResume(nextAttempt)
            } else {
                openFresh(nextAttempt)
            }
        }
    }
}
