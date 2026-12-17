package com.rexpal.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class RexReconnectTest {
    private fun welcomeFrame(tokenByte: Byte, nonce: Long = 42L): ByteString {
        val buf = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0x81.toByte())
        buf.put(ByteArray(16) { tokenByte })
        buf.put(byteArrayOf(0, 0, 0))
        buf.putInt(60_000)
        buf.putLong(nonce)
        return buf.array().toByteString()
    }

    private fun minimalSnapshotWithLive(text: String): ByteString {
        val live = text.encodeToByteArray()
        val bb = ByteBuffer.allocate(10 + 10 + 10 + live.size).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("GHOSTSNP".encodeToByteArray())
        bb.putShort(1)
        // READY (tag 5), len 0
        bb.putShort(5)
        bb.putInt(0)
        bb.putInt(0)
        // FINISH (tag 6), len 0
        bb.putShort(6)
        bb.putInt(0)
        bb.putInt(0)
        bb.put(live)
        return bb.array().toByteString()
    }

    private fun testTicket(seed: Int): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16) { (seed + it).toByte() })

    private fun controlWebSocketResponse(
        ticketCounter: AtomicInteger,
        serverSockets: MutableList<WebSocket>,
    ): MockResponse =
        MockResponse().withWebSocketUpgrade(
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    serverSockets.add(webSocket)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    val msg = JSONObject(text)
                    when (msg.optString("type")) {
                        "hello" -> {
                            webSocket.send(
                                JSONObject()
                                    .put("type", "welcome")
                                    .put("api_revision", 19)
                                    .put("client", JSONObject().put("id", "c1"))
                                    .put("limits", JSONObject().put("max_message_bytes", 65536))
                                    .toString(),
                            )
                        }
                        "request" -> {
                            val id = msg.getString("id")
                            val method = msg.getString("method")
                            val payload = when (method) {
                                "session.bootstrap", "session.list" -> JSONObject().put("sessions", JSONArray())
                                "data.connect" -> JSONObject()
                                    .put("ticket", testTicket(ticketCounter.incrementAndGet()))
                                    .put("expires_in_ms", 60_000)
                                else -> JSONObject()
                            }
                            webSocket.send(
                                JSONObject()
                                    .put("type", "response")
                                    .put("id", id)
                                    .put("payload", payload)
                                    .toString(),
                            )
                        }
                    }
                }
            },
        )

    @Test
    fun streamRecoversAutomaticallyWhenControlReconnectsAndWhenResumedAfterStandby() = runBlocking {
        val ticketCounter = AtomicInteger(0)
        val dataConnections = AtomicInteger(0)
        val rejectResume = AtomicBoolean(false)
        val receivedVt = CopyOnWriteArrayList<String>()
        val serverSockets = CopyOnWriteArrayList<WebSocket>()

        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/control" -> controlWebSocketResponse(ticketCounter, serverSockets)
                "/api/data" -> MockResponse().withWebSocketUpgrade(
                    object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            serverSockets.add(webSocket)
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            webSocket.close(code, reason)
                        }

                        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                            val raw = bytes.toByteArray()
                            val opcode = raw[0].toInt() and 0xFF
                            val seq = dataConnections.incrementAndGet()
                            if (opcode == 0x02 && rejectResume.get()) {
                                // Simulate expired resume token after standby -> stream must fall back to openFresh.
                                webSocket.send(byteArrayOf(0x82.toByte(), 0x01).toByteString())
                                return
                            }
                            webSocket.send(welcomeFrame(tokenByte = seq.toByte()))
                            if (opcode == 0x01) {
                                webSocket.send(minimalSnapshotWithLive("fresh-$seq"))
                            } else {
                                webSocket.send("resumed-$seq".encodeToByteArray().toByteString())
                            }
                        }
                    },
                )
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()

        val ep = RexAddressResolver.resolve("http://127.0.0.1:${server.port}").getOrThrow()
        val canConnect = AtomicBoolean(true)
        val client = RexControlClient(
            host = RexHost("h1", "Raspberry", "http://127.0.0.1:${server.port}"),
            endpoint = ep,
            canAutoConnect = { canConnect.get() },
        )
        val sink = object : TerminalStreamSink {
            override fun onSnapshotReset() = Unit
            override fun onSnapshotBytes(bytes: ByteArray, reachedReady: Boolean, reachedFinish: Boolean) = Unit
            override fun onLiveVtBytes(bytes: ByteArray) {
                receivedVt.add(bytes.decodeToString())
            }
            override fun onApcEvent(event: TerminalApcEvent) = Unit
        }
        val stream = RexTerminalStream(client, sessionId = "s1", blockId = "b1", sink = sink)

        try {
            client.connect()
            withTimeout(5_000) { client.connectionState.first { it is ConnectionState.Connected } }

            stream.start()
            withTimeout(5_000) { stream.state.first { it is StreamState.Live } }
            withTimeout(5_000) {
                while (!receivedVt.contains("fresh-1")) {
                    kotlinx.coroutines.delay(25)
                }
            }

            // 1. Standby return with expired resume token: force reconnect tries RESUME, gets Reject, falls back to fresh snapshot.
            rejectResume.set(true)
            stream.reconnect(force = true)
            withTimeout(5_000) {
                while (!receivedVt.contains("fresh-3")) {
                    kotlinx.coroutines.delay(25)
                }
            }
            assertEquals(StreamState.Live, stream.state.value)

            // 2. Control drops for VPN pause -> stream enters Error -> control reconnects -> stream recovers automatically.
            rejectResume.set(false)
            canConnect.set(false)
            client.pauseForVpn()
            withTimeout(5_000) { stream.state.first { it is StreamState.Error } }

            canConnect.set(true)
            client.reconnectIfNeeded()
            withTimeout(5_000) { client.connectionState.first { it is ConnectionState.Connected } }
            withTimeout(5_000) { stream.state.first { it is StreamState.Live } }
            withTimeout(5_000) {
                while (receivedVt.none { it.startsWith("resumed-") }) {
                    kotlinx.coroutines.delay(25)
                }
            }
        } finally {
            stream.close()
            client.disconnect()
            serverSockets.forEach { it.close(1000, "test done") }
            server.shutdown()
        }
    }

    @Test
    fun streamRecoversFromExhaustedErrorWhileControlStaysConnected() = runBlocking {
        val ticketCounter = AtomicInteger(0)
        val failData = AtomicBoolean(false)
        val receivedVt = CopyOnWriteArrayList<String>()
        val serverSockets = CopyOnWriteArrayList<WebSocket>()
        var activeDataSocket: WebSocket? = null

        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/api/control" -> controlWebSocketResponse(ticketCounter, serverSockets)
                "/api/data" -> if (failData.get()) {
                    MockResponse().setResponseCode(503)
                } else {
                    MockResponse().withWebSocketUpgrade(
                        object : WebSocketListener() {
                            override fun onOpen(webSocket: WebSocket, response: Response) {
                                serverSockets.add(webSocket)
                                activeDataSocket = webSocket
                            }

                            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                                webSocket.close(code, reason)
                            }

                            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                                val opcode = bytes.toByteArray()[0].toInt() and 0xFF
                                webSocket.send(welcomeFrame(tokenByte = 7))
                                if (opcode == 0x01) {
                                    webSocket.send(minimalSnapshotWithLive("initial"))
                                } else {
                                    webSocket.send("recovered".encodeToByteArray().toByteString())
                                }
                            }
                        },
                    )
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()

        val ep = RexAddressResolver.resolve("http://127.0.0.1:${server.port}").getOrThrow()
        val client = RexControlClient(
            host = RexHost("h2", "Raspberry", "http://127.0.0.1:${server.port}"),
            endpoint = ep,
        )
        val sink = object : TerminalStreamSink {
            override fun onSnapshotReset() = Unit
            override fun onSnapshotBytes(bytes: ByteArray, reachedReady: Boolean, reachedFinish: Boolean) = Unit
            override fun onLiveVtBytes(bytes: ByteArray) {
                receivedVt.add(bytes.decodeToString())
            }
            override fun onApcEvent(event: TerminalApcEvent) = Unit
        }
        val stream = RexTerminalStream(client, sessionId = "s1", blockId = "b1", sink = sink)

        try {
            client.connect()
            withTimeout(5_000) { client.connectionState.first { it is ConnectionState.Connected } }

            stream.start()
            withTimeout(5_000) { stream.state.first { it is StreamState.Live } }
            withTimeout(5_000) {
                while (!receivedVt.contains("initial")) {
                    kotlinx.coroutines.delay(25)
                }
            }

            // Simulate data stream dropping in standby and exhausting all 3 auto-retries while control remains Connected.
            failData.set(true)
            activeDataSocket?.close(1011, "Network dropped in standby")
            withTimeout(12_000) { stream.state.first { it is StreamState.Error } }
            assertTrue(client.connectionState.value is ConnectionState.Connected)

            // Network returns and app resumes / user reopens the tab -> reconnect(force = false) recovers from Error.
            failData.set(false)
            stream.reconnect(force = false)
            withTimeout(5_000) { stream.state.first { it is StreamState.Live } }
            withTimeout(5_000) {
                while (!receivedVt.contains("recovered")) {
                    kotlinx.coroutines.delay(25)
                }
            }
        } finally {
            stream.close()
            client.disconnect()
            serverSockets.forEach { it.close(1000, "test done") }
            server.shutdown()
        }
    }

    @Test
    fun statusKeepsEveryRecordRehydratesOnReconnectAndScopesSeenPerPane() = runBlocking {
        val records = AtomicReference(
            """[{"state":"working","app":"claude","msg":"Refactoring"},
                {"id":"w1","state":"blocked","effective_app":"claude","msg":"Run it?"},
                {"id":"w2","state":"done","effective_app":"claude","msg":"Tests written"}]""",
        )
        val sockets = CopyOnWriteArrayList<WebSocket>()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().withWebSocketUpgrade(
                object : WebSocketListener() {
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(code, reason)
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val msg = JSONObject(text)
                        if (msg.getString("type") == "hello") {
                            sockets.add(webSocket)
                            webSocket.send("""{"type":"welcome","api_revision":19,"client":{"id":"c1"}}""")
                            return
                        }
                        val payload = when (msg.getString("method")) {
                            "session.bootstrap" -> """{"sessions":[{"session_id":"s1"}]}"""
                            "session.view" ->
                                """{"windows":[{"window_id":"w","layers":[{"blocks":[{"block_id":"b1"},{"block_id":"b2"}]}]}]}"""
                            "com.superlogical.terminal.program_status" -> {
                                val blockId = msg.getJSONObject("payload").getString("block_id")
                                val json = if (blockId == "b1") records.get() else """[{"state":"done","app":"claude","msg":"Refactored"}]"""
                                """{"records":$json}"""
                            }
                            else -> "{}"
                        }
                        webSocket.send("""{"type":"response","id":"${msg.getString("id")}","payload":$payload}""")
                    }
                },
            )
        }
        server.start()
        val host = RexHost("h1", "Local", "127.0.0.1:${server.port}")
        val client = RexControlClient(host, RexAddressResolver.resolve(host.address).getOrThrow())
        fun paneStatus(blockId: String) =
            client.sessions.value.firstOrNull()?.windows?.firstOrNull()?.panes?.firstOrNull { it.blockId == blockId }?.status
        suspend fun awaitStatus(blockId: String, activity: ProgramActivity?, label: String?) = withTimeout(5_000) {
            client.sessions.first { paneStatus(blockId)?.activity == activity && paneStatus(blockId)?.label == label }
        }
        fun event(blockId: String, name: String, payload: String) = sockets.last().send(
            """{"type":"event","payload":{"type":"session_event","payload":{"session_id":"s1","event":
               {"type":"block_event","payload":{"block_id":"$blockId","name":"$name","payload":$payload}}}}}""",
        )

        try {
            client.connect()
            awaitStatus("b1", ProgramActivity.WAITING, "Run it?")
            event("b1", "program_status_changed", """{"id":"w2","record":{"id":"w2","state":"working","msg":"More tests"}}""")
            event("b1", "program_status_removed", """{"ids":["w1"]}""")
            awaitStatus("b1", ProgramActivity.WORKING, "Refactoring")

            records.set("""[{"state":"done","app":"claude","msg":"Refactored"}]""")
            sockets.last().close(1012, "restart")
            awaitStatus("b1", ProgramActivity.DONE, "Refactored")
            awaitStatus("b2", ProgramActivity.DONE, "Refactored")

            // Marking b1 seen must not hide an identical done record on b2.
            client.markSeen("s1", "b1")
            awaitStatus("b1", null, null)
            client.refreshSessionView("s1")
            client.retryNow()
            withTimeout(5_000) { while (sockets.size < 3) delay(20) }
            delay(300)
            assertEquals(null, paneStatus("b1"))
            assertEquals(ProgramActivity.DONE, paneStatus("b2")?.activity)
        } finally {
            client.disconnect()
            server.shutdown()
        }
    }

    @Test
    fun sessionsSyncedStaysFalseUntilViewsFinishLoadingAndResetsOnReconnect(): Unit = runBlocking {
        val releaseView = AtomicBoolean(false)
        val sockets = CopyOnWriteArrayList<WebSocket>()
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().withWebSocketUpgrade(
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) { sockets.add(webSocket) }
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, reason) }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val msg = JSONObject(text)
                        if (msg.optString("type") == "hello") {
                            webSocket.send("""{"type":"welcome","api_revision":19,"client":{"id":"c1"}}""")
                            return
                        }
                        val id = msg.getString("id")
                        when (msg.getString("method")) {
                            "session.bootstrap" -> webSocket.send(
                                """{"type":"response","id":"$id","payload":{"sessions":[{"session_id":"s1"}]}}""",
                            )
                            "session.view" -> Thread {
                                while (!releaseView.get()) Thread.sleep(10)
                                webSocket.send(
                                    """{"type":"response","id":"$id","payload":{"windows":[{"window_id":"w1","layers":[{"blocks":[{"block_id":"b1"}]}]}]}}""",
                                )
                            }.start()
                            else -> webSocket.send("""{"type":"response","id":"$id","payload":{}}""")
                        }
                    }
                },
            )
        }
        server.start()
        val host = RexHost("h1", "Local", "127.0.0.1:${server.port}")
        val client = RexControlClient(host, RexAddressResolver.resolve(host.address).getOrThrow())
        try {
            client.connect()
            withTimeout(5_000) { client.connectionState.first { it is ConnectionState.Connected } }
            withTimeout(5_000) { client.sessions.first { it.any { s -> s.sessionId == "s1" } } }
            // Connected and session listed, but windows have not arrived yet -> must NOT claim synced.
            assertEquals(false, client.sessionsSynced.value)

            releaseView.set(true)
            withTimeout(5_000) { client.sessionsSynced.first { it } }
            assertEquals("w1", client.sessions.value.first().windows.first().windowId)

            // Reconnect must reset sessionsSynced until the fresh bootstrap finishes.
            releaseView.set(false)
            client.retryNow()
            assertEquals(false, client.sessionsSynced.value)
            releaseView.set(true)
            withTimeout(5_000) { client.sessionsSynced.first { it } }
        } finally {
            client.disconnect()
            server.shutdown()
        }
    }

    @Test
    fun writeQueueCoalescesBurstsPerPaneAndPreservesCrossPaneOrder(): Unit = runBlocking {
        val writes = CopyOnWriteArrayList<Pair<String, String>>()
        val releaseFirst = AtomicBoolean(false)
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().withWebSocketUpgrade(
                object : WebSocketListener() {
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(code, reason) }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val msg = JSONObject(text)
                        if (msg.optString("type") == "hello") {
                            webSocket.send("""{"type":"welcome","api_revision":19,"client":{"id":"c1"}}""")
                            return
                        }
                        val id = msg.getString("id")
                        when (msg.getString("method")) {
                            "session.bootstrap" -> webSocket.send("""{"type":"response","id":"$id","payload":{"sessions":[]}}""")
                            "com.superlogical.terminal.write" -> {
                                val p = msg.getJSONObject("payload")
                                val blockId = p.getString("block_id")
                                val data = p.getJSONObject("args").getString("data")
                                val isFirst = writes.isEmpty()
                                writes.add(blockId to data)
                                Thread {
                                    if (isFirst) while (!releaseFirst.get()) Thread.sleep(10)
                                    webSocket.send("""{"type":"response","id":"$id","payload":{}}""")
                                }.start()
                            }
                            else -> webSocket.send("""{"type":"response","id":"$id","payload":{}}""")
                        }
                    }
                },
            )
        }
        server.start()
        val host = RexHost("h1", "Local", "127.0.0.1:${server.port}")
        val client = RexControlClient(host, RexAddressResolver.resolve(host.address).getOrThrow())
        try {
            client.connect()
            withTimeout(5_000) { client.connectionState.first { it is ConnectionState.Connected } }

            // First write stays in flight while a burst of wheel ticks queues up for b1, then a write for b2.
            client.enqueueWrite("s1", "b1", "A")
            withTimeout(5_000) { while (writes.isEmpty()) delay(10) }
            repeat(5) { client.enqueueWrite("s1", "b1", "W") }
            client.enqueueWrite("s1", "b2", "X")
            client.enqueueWrite("s1", "b1", "Z")
            releaseFirst.set(true)

            withTimeout(5_000) { while (writes.size < 4) delay(10) }
            assertEquals(listOf("b1" to "A", "b1" to "WWWWW", "b2" to "X", "b1" to "Z"), writes.toList())
        } finally {
            client.disconnect()
            server.shutdown()
        }
    }
}
