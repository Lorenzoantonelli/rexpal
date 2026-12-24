package com.rexpal.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

class RexProtocolTest {
    @Test
    fun resolvesTailscaleMagicDnsToWss443() {
        val ep = RexAddressResolver.resolve("devbox.tail1a2b.ts.net").getOrThrow()
        assertTrue(ep.isTailscale)
        assertTrue(ep.isTls)
        assertEquals(443, ep.port)
        assertEquals("wss://devbox.tail1a2b.ts.net/api/control", ep.controlWsUrl)
        assertEquals("wss://devbox.tail1a2b.ts.net/api/data", ep.dataWsUrl)
    }

    @Test
    fun resolvesTailscaleCgnatIpToWss443UnlessPlaintextPortSpecified() {
        val tlsEp = RexAddressResolver.resolve("100.80.12.4").getOrThrow()
        assertTrue(tlsEp.isTailscale)
        assertTrue(tlsEp.isTls)
        assertEquals(443, tlsEp.port)

        val plainEp = RexAddressResolver.resolve("100.80.12.4:7297").getOrThrow()
        assertTrue(plainEp.isTailscale)
        assertFalse(plainEp.isTls)
        assertEquals(7297, plainEp.port)
        assertEquals("ws://100.80.12.4:7297/api/control", plainEp.controlWsUrl)
    }

    @Test
    fun resolvesLanIpToWs7297() {
        val ep = RexAddressResolver.resolve("192.168.1.42").getOrThrow()
        assertFalse(ep.isTailscale)
        assertFalse(ep.isTls)
        assertEquals(7297, ep.port)
        assertEquals("ws://192.168.1.42:7297/api/control", ep.controlWsUrl)
    }

    @Test
    fun rejectsEmptyOrUnsupportedScheme() {
        assertTrue(RexAddressResolver.resolve("   ").isFailure)
        assertTrue(RexAddressResolver.resolve("ssh://user@host").isFailure)
    }

    @Test
    fun encodesDataHelloAndResumeFrames() {
        val rawTicket = ByteArray(16) { (it + 1).toByte() }
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(rawTicket)
        val hello = RexDataProtocol.encodeHello(encoded)
        assertEquals(17, hello.size)
        assertEquals(0x01.toByte(), hello[0])
        assertArrayEquals(rawTicket, hello.copyOfRange(1, 17))

        val resume = RexDataProtocol.encodeResume(rawTicket, 4096L)
        assertEquals(25, resume.size)
        assertEquals(0x02.toByte(), resume[0])
        val offset = ByteBuffer.wrap(resume, 17, 8).order(ByteOrder.LITTLE_ENDIAN).long
        assertEquals(4096L, offset)
    }

    @Test
    fun parsesWelcomeAndRejectFrames() {
        val buf = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0x81.toByte())
        val token = ByteArray(16) { 0x5A }
        buf.put(token)
        buf.put(byteArrayOf(0, 0, 0))
        buf.putInt(60_000)
        buf.putLong(987654321L)

        val reply = RexDataProtocol.parseHandshakeReply(buf.array())
        assertTrue(reply is DataHandshakeReply.Welcome)
        val welcome = reply as DataHandshakeReply.Welcome
        assertArrayEquals(token, welcome.reconnectToken)
        assertEquals(60_000L, welcome.retentionMs)
        assertEquals(987654321uL, welcome.channelNonce)

        val reject = RexDataProtocol.parseHandshakeReply(byteArrayOf(0x82.toByte(), 0x03))
        assertTrue(reject is DataHandshakeReply.Reject)
        assertEquals(0x03, (reject as DataHandshakeReply.Reject).reasonCode)
    }

    @Test
    fun splitsGhostsnpSnapshotFromTrailingLiveVtBytes() {
        val bb = ByteBuffer.allocate(10 + 10 + 4 + 10 + 5).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("GHOSTSNP".encodeToByteArray())
        bb.putShort(1)
        // Record tag 5 (READY), length 4
        bb.putShort(5)
        bb.putInt(4)
        bb.putInt(0)
        bb.put(byteArrayOf(1, 2, 3, 4))
        // Record tag 6 (FINISH), length 0
        bb.putShort(6)
        bb.putInt(0)
        bb.putInt(0)
        // Trailing live VT bytes
        bb.put("hello".encodeToByteArray())

        val tracker = SnapshotBoundaryTracker()
        val split = tracker.feed(bb.array())
        assertTrue(split.reachedReady)
        assertTrue(split.reachedFinish)
        assertTrue(tracker.isFinished)
        assertEquals(34, split.snapshotBytes.size)
        assertEquals("hello", split.liveVtBytes.decodeToString())
    }

    @Test
    fun apcScannerExtractsAuthenticatedResizeAndPreservesKittyApc() {
        val scanner = RexApcScanner(42uL)
        val input = (
            "abc" +
                "\u001B_rex1;42;{\"type\":\"resize\",\"cols\":90,\"rows\":32,\"owner\":\"client:1\"}\u001B\\" +
                "\u001B_rex1;99;{\"type\":\"resize\",\"cols\":1,\"rows\":1}\u001B\\" +
                "\u001B_Ga=t;AAAA\u001B\\" +
                "xyz"
            ).encodeToByteArray()

        val result = scanner.scan(input)
        assertEquals(1, result.events.size)
        val ev = result.events[0] as TerminalApcEvent.Resize
        assertEquals(90, ev.cols)
        assertEquals(32, ev.rows)
        assertEquals("client:1", ev.owner)

        val outText = result.vtBytes.decodeToString()
        assertTrue(outText.startsWith("abc"))
        assertTrue(outText.endsWith("xyz"))
        assertTrue(outText.contains("\u001B_Ga=t;AAAA\u001B\\"))
        // Spoofed nonce APC is NOT parsed as an event
        assertTrue(outText.contains("rex1;99;"))
    }

    @Test
    fun apcScannerOrderedDeliveryAppliesResizeBeforeTrailingRedraw() {
        val scanner = RexApcScanner(7uL)
        val input = (
            "old" +
                "\u001B_rex1;7;{\"type\":\"resize\",\"cols\":52,\"rows\":42}\u001B\\" +
                "\u001B[?2026hnew\u001B[?2026l"
            ).encodeToByteArray()

        val log = mutableListOf<String>()
        scanner.scanOrdered(
            input = input,
            onVt = { log.add("vt:${it.decodeToString()}") },
            onEvent = { ev ->
                val r = ev as TerminalApcEvent.Resize
                log.add("resize:${r.cols}x${r.rows}")
            },
        )
        assertEquals(
            listOf("vt:old", "resize:52x42", "vt:\u001B[?2026hnew\u001B[?2026l"),
            log,
        )
    }

    @Test
    fun formatsOsc7FileUriPwdCleanly() {
        assertEquals(
            "~/coding/rexpal",
            formatDisplayPwd("file://Host-009.homenet.telecomitalia.it/Users/lorenzoantonelli/coding/rexpal"),
        )
        assertEquals(
            "~/my project",
            formatDisplayPwd("file://mac.local/Users/alex/my%20project"),
        )
        assertEquals(
            "~/work",
            formatDisplayPwd("/home/dev/work"),
        )
    }

    @Test
    fun parsesRexBeforeAfterLayoutRectArrays() {
        val ep = RexAddressResolver.resolve("127.0.0.1").getOrThrow()
        val client = RexControlClient(RexHost("h1", "Local", "127.0.0.1"), ep)
        val layoutJson = org.json.JSONObject(
            """
            {
              "split": {
                "direction": "horizontal",
                "ratio": 0.5,
                "before": { "block_id": "b1", "rect": [0.0, 0.0, 0.5, 1.0] },
                "after": {
                  "split": {
                    "direction": "vertical",
                    "ratio": 0.5,
                    "before": { "block_id": "b2", "rect": [0.5, 0.0, 0.5, 0.5] },
                    "after": { "block_id": "b3", "rect": [0.5, 0.5, 0.5, 0.5] }
                  }
                }
              }
            }
            """.trimIndent(),
        )
        val rects = mutableMapOf<String, RectFraction>()
        client.collectLayoutRects(layoutJson, RectFraction.Full, rects)
        assertEquals(RectFraction(0f, 0f, 0.5f, 1f), rects["b1"])
        assertEquals(RectFraction(0.5f, 0f, 0.5f, 0.5f), rects["b2"])
        assertEquals(RectFraction(0.5f, 0.5f, 0.5f, 0.5f), rects["b3"])
        client.disconnect()
    }

    @Test
    fun parsesOsc7501ProgramStatusRecords() {
        val ep = RexAddressResolver.resolve("127.0.0.1").getOrThrow()
        val client = RexControlClient(RexHost("h1", "Local", "127.0.0.1"), ep)
        fun parse(json: String) = client.parseProgramStatus(org.json.JSONObject(json))

        assertEquals(
            ProgramStatus(ProgramActivity.WAITING, program = "terraform", label = "Apply 3 changes?"),
            parse("""{"state":"blocked","kind":"permission","app":"terraform","msg":"Apply 3 changes?"}"""),
        )
        assertEquals(ProgramActivity.WORKING, parse("""{"state":"working","app":"cargo"}""")?.activity)
        assertEquals(ProgramActivity.ERROR, parse("""{"state":"error","app":"cargo"}""")?.activity)
        assertEquals(ProgramActivity.DONE, parse("""{"state":"done","app":"cargo"}""")?.activity)
        assertEquals(null, parse("""{"state":"idle"}"""))
        client.disconnect()
    }

    @Test
    fun parsesForegroundProcessNameUsingRexPrecedence() {
        val ep = RexAddressResolver.resolve("127.0.0.1").getOrThrow()
        val client = RexControlClient(RexHost("h1", "Local", "127.0.0.1"), ep)
        fun parse(json: String) = client.parseForegroundProcessName(org.json.JSONObject(json))

        assertEquals(
            "claude",
            parse("""{"foreground":{"name":"2.1.353","argv0":"claude","invoked_path":"/Users/u/.local/bin/claude"}}"""),
        )
        assertEquals(
            "gemini.mjs",
            parse("""{"foreground":{"name":"node","script":"/opt/homebrew/bin/gemini.mjs","argv0":"node"}}"""),
        )
        assertEquals(
            "fish",
            parse("""{"foreground":{"name":"fish","argv0":"-fish"}}"""),
        )
        assertEquals(
            "antigravity",
            parse("""{"foreground":{"name":"antigravity","argv0":"/opt/homebrew/bin/antigravity"}}"""),
        )
        assertEquals("zsh", parse("""{"name":"zsh"}"""))
        client.disconnect()
    }

    @Test
    fun capsAutoReconnectAtThreeAttemptsAndRespectsVpnPause() {
        assertTrue(RexControlClient.shouldAutoReconnect(1))
        assertTrue(RexControlClient.shouldAutoReconnect(2))
        assertTrue(RexControlClient.shouldAutoReconnect(3))
        assertFalse(RexControlClient.shouldAutoReconnect(4))

        val ep = RexAddressResolver.resolve("mac.tail1a2b.ts.net").getOrThrow()
        val client = RexControlClient(
            host = RexHost("h2", "Mac", "mac.tail1a2b.ts.net"),
            endpoint = ep,
            canAutoConnect = { false },
        )
        client.connect()
        assertEquals(ConnectionState.WaitingForVpn, client.connectionState.value)
        client.retryNow()
        assertEquals(ConnectionState.WaitingForVpn, client.connectionState.value)
        client.disconnect()
    }
}
