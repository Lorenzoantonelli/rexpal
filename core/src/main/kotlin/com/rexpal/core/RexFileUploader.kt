package com.rexpal.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.io.InputStream

object RexFileUploader {
    private const val CHUNK_SIZE = 16 * 1024

    suspend fun upload(
        control: RexControlClient,
        sessionId: String,
        blockId: String,
        fileName: String,
        sizeBytes: Long,
        streamProvider: () -> InputStream,
        onProgress: (Float) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        val ticket = control.beginUpload(
            sessionId = sessionId,
            blockId = blockId,
            fileName = fileName,
            sizeBytes = sizeBytes,
        )

        val handshakeReady = CompletableDeferred<Unit>()
        val uploadFinished = CompletableDeferred<Unit>()

        val req = Request.Builder()
            .url(control.dataWebSocketUrl())
            .header("Sec-WebSocket-Protocol", RexDataProtocol.SUBPROTOCOL_BYTES)
            .build()

        val ws = control.okHttpClient().newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    webSocket.send(RexDataProtocol.encodeHello(ticket.ticket).toByteString())
                }

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                    if (!handshakeReady.isCompleted) {
                        when (val reply = RexDataProtocol.parseHandshakeReply(bytes.toByteArray())) {
                            is DataHandshakeReply.Welcome -> handshakeReady.complete(Unit)
                            is DataHandshakeReply.Reject -> {
                                val ex = IllegalStateException(reply.message)
                                handshakeReady.completeExceptionally(ex)
                                uploadFinished.completeExceptionally(ex)
                            }
                        }
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (code == 1000) {
                        uploadFinished.complete(Unit)
                    } else {
                        val ex = IllegalStateException("Upload closed ($code): $reason")
                        handshakeReady.completeExceptionally(ex)
                        uploadFinished.completeExceptionally(ex)
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    handshakeReady.completeExceptionally(t)
                    uploadFinished.completeExceptionally(t)
                }
            },
        )

        try {
            handshakeReady.await()
            val buf = ByteArray(CHUNK_SIZE)
            var sent = 0L
            streamProvider().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    // Throttle slightly if OkHttp's outbound queue grows large
                    while (ws.queueSize() > 512 * 1024L) {
                        Thread.sleep(10)
                    }
                    check(ws.send(buf.toByteString(0, read))) { "Upload stream closed mid-transfer" }
                    sent += read
                    if (sizeBytes > 0) {
                        onProgress((sent.toFloat() / sizeBytes.toFloat()).coerceIn(0f, 0.99f))
                    }
                }
            }
            // Empty binary frame signals EOF half-close; Rex inserts the remote file path itself.
            check(ws.send(ByteString.EMPTY)) { "Failed to send upload EOF" }
            uploadFinished.await()
            onProgress(1f)
        } catch (t: Throwable) {
            ws.close(1000, "Upload cancelled")
            throw t
        }
    }
}
