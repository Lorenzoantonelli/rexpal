package com.rexpal.core

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

sealed interface DataHandshakeReply {
    data class Welcome(
        val reconnectToken: ByteArray,
        val retentionMs: Long,
        val channelNonce: ULong,
    ) : DataHandshakeReply

    data class Reject(
        val reasonCode: Int,
        val message: String,
    ) : DataHandshakeReply
}

object RexDataProtocol {
    const val SUBPROTOCOL_TERMINAL = "rex.data.terminal.v1"
    const val SUBPROTOCOL_BYTES = "rex.data.bytes.v1"

    private const val FRAME_HELLO: Byte = 0x01
    private const val FRAME_RESUME: Byte = 0x02
    private const val FRAME_WELCOME: Byte = 0x81.toByte()
    private const val FRAME_REJECT: Byte = 0x82.toByte()

    val GHOSTSNP_MAGIC = "GHOSTSNP".encodeToByteArray()
    const val RECORD_TAG_READY = 5
    const val RECORD_TAG_FINISH = 6

    fun decodeBase64Url16(ticket: String): ByteArray {
        val raw = Base64.getUrlDecoder().decode(ticket)
        require(raw.size == 16) { "Expected 16-byte ticket, got ${raw.size} bytes" }
        return raw
    }

    fun encodeHello(ticketBase64Url: String): ByteArray {
        val tokenBytes = decodeBase64Url16(ticketBase64Url)
        return ByteArray(17).apply {
            this[0] = FRAME_HELLO
            tokenBytes.copyInto(this, destinationOffset = 1)
        }
    }

    fun encodeResume(reconnectToken: ByteArray, byteOffset: Long): ByteArray {
        require(reconnectToken.size == 16) { "Expected 16-byte reconnect token" }
        require(byteOffset >= 0L) { "Byte offset must be non-negative" }
        val buf = ByteBuffer.allocate(25).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(FRAME_RESUME)
        buf.put(reconnectToken)
        buf.putLong(byteOffset)
        return buf.array()
    }

    fun parseHandshakeReply(bytes: ByteArray): DataHandshakeReply {
        if (bytes.isEmpty()) {
            return DataHandshakeReply.Reject(-1, "Empty data handshake frame")
        }
        return when (bytes[0]) {
            FRAME_WELCOME -> {
                if (bytes.size != 32) {
                    return DataHandshakeReply.Reject(-1, "Unexpected WELCOME length: ${bytes.size}")
                }
                val token = bytes.copyOfRange(1, 17)
                val buf = ByteBuffer.wrap(bytes, 20, 12).order(ByteOrder.LITTLE_ENDIAN)
                val retentionMs = buf.int.toLong() and 0xFFFF_FFFFL
                val nonce = buf.long.toULong()
                DataHandshakeReply.Welcome(
                    reconnectToken = token,
                    retentionMs = retentionMs,
                    channelNonce = nonce,
                )
            }
            FRAME_REJECT -> {
                val code = if (bytes.size >= 2) bytes[1].toInt() and 0xFF else -1
                val msg = when (code) {
                    0x01 -> "Invalid or expired stream ticket"
                    0x02 -> "Duplicate stream active for pane"
                    0x03 -> "Stream unavailable or pane closed"
                    0x04 -> "Server stream limit reached"
                    0x05 -> "Malformed data handshake"
                    0x06 -> "Server internal stream error"
                    0x07 -> "Data subprotocol mismatch"
                    else -> "Stream rejected (code $code)"
                }
                DataHandshakeReply.Reject(code, msg)
            }
            else -> DataHandshakeReply.Reject(-1, "Unknown handshake tag 0x${(bytes[0].toInt() and 0xFF).toString(16)}")
        }
    }
}

/**
 * Splits Phase 1 (GHOSTSNP binary record stream) from Phase 2 (live VT output) at the exact end
 * of the FINISH record (tag 6). Bytes remain untouched for feeding into libghostty-vt.
 */
class SnapshotBoundaryTracker {
    private enum class Phase { HEADER, RECORD_HEADER, RECORD_PAYLOAD, DONE }

    private var phase = Phase.HEADER
    private val headerBuf = ByteArray(10)
    private var headerPos = 0
    private var payloadRemaining = 0L
    private var currentTag = 0

    var isFinished: Boolean = false
        private set
    var sawReady: Boolean = false
        private set

    data class SplitResult(
        val snapshotBytes: ByteArray,
        val liveVtBytes: ByteArray,
        val reachedReady: Boolean,
        val reachedFinish: Boolean,
    )

    fun feed(chunk: ByteArray): SplitResult {
        if (phase == Phase.DONE) {
            return SplitResult(ByteArray(0), chunk, reachedReady = false, reachedFinish = false)
        }
        var idx = 0
        var readyNow = false
        var finishedNow = false

        while (idx < chunk.size && phase != Phase.DONE) {
            when (phase) {
                Phase.HEADER -> {
                    val need = 10 - headerPos
                    val take = minOf(need, chunk.size - idx)
                    chunk.copyInto(headerBuf, headerPos, idx, idx + take)
                    headerPos += take
                    idx += take
                    if (headerPos == 10) {
                        headerPos = 0
                        phase = Phase.RECORD_HEADER
                    }
                }
                Phase.RECORD_HEADER -> {
                    val need = 10 - headerPos
                    val take = minOf(need, chunk.size - idx)
                    chunk.copyInto(headerBuf, headerPos, idx, idx + take)
                    headerPos += take
                    idx += take
                    if (headerPos == 10) {
                        val bb = ByteBuffer.wrap(headerBuf).order(ByteOrder.LITTLE_ENDIAN)
                        currentTag = bb.short.toInt() and 0xFFFF
                        payloadRemaining = bb.int.toLong() and 0xFFFF_FFFFL
                        headerPos = 0
                        if (payloadRemaining == 0L) {
                            if (currentTag == RexDataProtocol.RECORD_TAG_READY) {
                                sawReady = true
                                readyNow = true
                            }
                            if (currentTag == RexDataProtocol.RECORD_TAG_FINISH) {
                                isFinished = true
                                finishedNow = true
                                phase = Phase.DONE
                            }
                        } else {
                            phase = Phase.RECORD_PAYLOAD
                        }
                    }
                }
                Phase.RECORD_PAYLOAD -> {
                    val take = minOf(payloadRemaining, (chunk.size - idx).toLong()).toInt()
                    payloadRemaining -= take
                    idx += take
                    if (payloadRemaining == 0L) {
                        if (currentTag == RexDataProtocol.RECORD_TAG_READY) {
                            sawReady = true
                            readyNow = true
                        }
                        if (currentTag == RexDataProtocol.RECORD_TAG_FINISH) {
                            isFinished = true
                            finishedNow = true
                            phase = Phase.DONE
                        } else {
                            phase = Phase.RECORD_HEADER
                        }
                    }
                }
                Phase.DONE -> break
            }
        }

        val snap = if (idx == chunk.size) chunk else chunk.copyOfRange(0, idx)
        val live = if (idx < chunk.size) chunk.copyOfRange(idx, chunk.size) else ByteArray(0)
        return SplitResult(snap, live, reachedReady = readyNow, reachedFinish = finishedNow)
    }
}

/**
 * Intercepts Rex's nonce-authenticated APC sequences (`ESC _ rex1;<nonce>;<json> ESC \`)
 * from the live VT byte stream while passing all other bytes (including Kitty graphics APCs)
 * verbatim to the terminal emulator.
 */
class RexApcScanner(private val expectedNonce: ULong) {
    private enum class State { NORMAL, SAW_ESC, IN_APC, APC_SAW_ESC }

    private var state = State.NORMAL
    private val apcBuffer = ByteArrayOutputStream(256)
    private val prefix = "rex1;${expectedNonce};".encodeToByteArray()

    data class ScanResult(
        val vtBytes: ByteArray,
        val events: List<TerminalApcEvent>,
    )

    fun scan(input: ByteArray): ScanResult {
        val out = ByteArrayOutputStream(input.size)
        val events = mutableListOf<TerminalApcEvent>()
        scanOrdered(
            input = input,
            onVt = { out.write(it) },
            onEvent = { events.add(it) },
        )
        return ScanResult(out.toByteArray(), events)
    }

    /**
     * Preserves exact stream ordering between VT bytes and in-band Rex APC events so resize
     * events apply before trailing redraw bytes in the same WebSocket frame.
     */
    fun scanOrdered(
        input: ByteArray,
        onVt: (ByteArray) -> Unit,
        onEvent: (TerminalApcEvent) -> Unit,
    ) {
        val out = ByteArrayOutputStream(input.size)

        fun flushVt() {
            if (out.size() > 0) {
                onVt(out.toByteArray())
                out.reset()
            }
        }

        for (b in input) {
            val u = b.toInt() and 0xFF
            when (state) {
                State.NORMAL -> {
                    if (u == 0x1B) {
                        state = State.SAW_ESC
                    } else {
                        out.write(u)
                    }
                }
                State.SAW_ESC -> {
                    if (u == 0x5F) { // '_' -> APC start
                        apcBuffer.reset()
                        state = State.IN_APC
                    } else if (u == 0x1B) {
                        out.write(0x1B)
                    } else {
                        out.write(0x1B)
                        out.write(u)
                        state = State.NORMAL
                    }
                }
                State.IN_APC -> {
                    if (u == 0x1B) {
                        state = State.APC_SAW_ESC
                    } else {
                        // Cap buffering for non-rex APCs (e.g., large Kitty graphics payloads)
                        if (apcBuffer.size() < prefix.size || startsWithPrefix(apcBuffer.toByteArray())) {
                            apcBuffer.write(u)
                        } else {
                            // Definitely not a rex1 APC: flush directly as passthrough
                            flushPassthroughApc(out, u)
                        }
                    }
                }
                State.APC_SAW_ESC -> {
                    if (u == 0x5C) { // '\' -> ST terminator
                        val payload = apcBuffer.toByteArray()
                        val event = tryParseRexApc(payload)
                        if (event != null) {
                            flushVt()
                            onEvent(event)
                        } else {
                            out.write(0x1B)
                            out.write(0x5F)
                            out.write(payload)
                            out.write(0x1B)
                            out.write(0x5C)
                        }
                        apcBuffer.reset()
                        state = State.NORMAL
                    } else if (u == 0x1B) {
                        apcBuffer.write(0x1B)
                    } else {
                        apcBuffer.write(0x1B)
                        apcBuffer.write(u)
                        state = State.IN_APC
                    }
                }
            }
        }

        flushVt()
    }

    private fun flushPassthroughApc(out: ByteArrayOutputStream, currentByte: Int) {
        out.write(0x1B)
        out.write(0x5F)
        out.write(apcBuffer.toByteArray())
        out.write(currentByte)
        apcBuffer.reset()
        state = State.NORMAL
    }

    private fun startsWithPrefix(buf: ByteArray): Boolean {
        if (buf.size < prefix.size) return true
        for (i in prefix.indices) {
            if (buf[i] != prefix[i]) return false
        }
        return true
    }

    private fun tryParseRexApc(payload: ByteArray): TerminalApcEvent? {
        if (payload.size <= prefix.size) return null
        for (i in prefix.indices) {
            if (payload[i] != prefix[i]) return null
        }
        val jsonText = payload.copyOfRange(prefix.size, payload.size).decodeToString()
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        return when (obj.optString("type")) {
            "resize" -> TerminalApcEvent.Resize(
                cols = obj.optInt("cols", 80),
                rows = obj.optInt("rows", 24),
                cellWidthPx = obj.optInt("cell_width_px", 0),
                cellHeightPx = obj.optInt("cell_height_px", 0),
                owner = obj.optString("owner").takeIf { it.isNotEmpty() },
            )
            "theme" -> TerminalApcEvent.Theme(
                scheme = obj.optString("scheme").takeIf { it.isNotEmpty() },
                foreground = obj.optString("foreground").takeIf { it.isNotEmpty() },
                background = obj.optString("background").takeIf { it.isNotEmpty() },
                cursor = obj.optString("cursor").takeIf { it.isNotEmpty() },
            )
            "child_exited" -> TerminalApcEvent.ChildExited(
                exitCode = if (obj.has("exit_code") && !obj.isNull("exit_code")) obj.optInt("exit_code") else null,
            )
            else -> null
        }
    }
}
