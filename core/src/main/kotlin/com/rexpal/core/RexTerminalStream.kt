package com.rexpal.core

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

    @Volatile private var socket: WebSocket? = null
    @Volatile private var reconnectToken: ByteArray? = null
    @Volatile private var channelNonce: ULong = 0uL
    @Volatile private var consumedBytes: Long = 0L
    @Volatile private var handshakeDone: Boolean = false
    @Volatile private var boundaryTracker = SnapshotBoundaryTracker()
    @Volatile private var apcScanner: RexApcScanner? = null
    @Volatile private var reconnectJob: Job? = null

    private val _state = MutableStateFlow<StreamState>(StreamState.Idle)
    val state: StateFlow<StreamState> = _state.asStateFlow()

    fun start() {
        if (closed.get()) return
        scope.launch { openFresh(attempt = 0) }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        reconnectJob?.cancel()
        socket?.close(1000, "Pane closed locally")
        socket = null
        scope.cancel()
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
        } catch (t: Throwable) {
            if (!closed.get()) {
                scheduleReconnect(attempt + 1, useResume = false, reason = t.message)
            }
        }
    }

    private fun openResume(attempt: Int) {
        val token = reconnectToken
        if (token == null || closed.get()) {
            scope.launch { openFresh(attempt) }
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
        socket?.cancel()
        handshakeDone = false

        val req = Request.Builder()
            .url(control.dataWebSocketUrl())
            .header("Sec-WebSocket-Protocol", RexDataProtocol.SUBPROTOCOL_TERMINAL)
            .build()

        val ws = control.okHttpClient().newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send(handshakeFrame.toByteString())
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (socket !== webSocket || closed.get()) return
                    val raw = bytes.toByteArray()
                    if (!handshakeDone) {
                        when (val reply = RexDataProtocol.parseHandshakeReply(raw)) {
                            is DataHandshakeReply.Welcome -> {
                                handshakeDone = true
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
                                webSocket.close(1000, reply.message)
                                if (reply.reasonCode == 0x03 && !isResume) {
                                    _state.value = StreamState.PaneClosed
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
                    if (socket !== webSocket || closed.get()) return
                    scheduleReconnect(attempt + 1, useResume = reconnectToken != null, reason = t.message)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (socket !== webSocket || closed.get()) return
                    when (code) {
                        4000 -> _state.value = StreamState.PaneClosed
                        1000 -> Unit
                        1013 -> scheduleReconnect(attempt + 1, useResume = false, reason = reason)
                        else -> scheduleReconnect(attempt + 1, useResume = reconnectToken != null, reason = reason)
                    }
                }
            },
        )
        socket = ws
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
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delayMs = min(4_000L, 1_000L * nextAttempt)
            delay(delayMs)
            if (useResume && reconnectToken != null) {
                openResume(nextAttempt)
            } else {
                openFresh(nextAttempt)
            }
        }
    }
}
