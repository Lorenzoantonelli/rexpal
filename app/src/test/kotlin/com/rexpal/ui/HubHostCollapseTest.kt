package com.rexpal.ui

import com.rexpal.core.ConnectionState
import com.rexpal.core.HostSnapshot
import com.rexpal.core.RexHost
import com.rexpal.core.ServerInfo
import com.rexpal.core.SessionInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class HubHostCollapseTest {
    private val serverInfo = ServerInfo(
        apiRevision = 11,
        serverRevision = 1,
        clientId = "test-client",
        maxMessageBytes = 1024 * 1024,
    )

    private fun snapshot(
        state: ConnectionState,
        sessions: List<SessionInfo> = emptyList(),
    ) = HostSnapshot(
        host = RexHost(id = "h1", name = "Workstation", address = "10.0.2.2:7391"),
        endpoint = null,
        connectionState = state,
        sessions = sessions,
    )

    @Test
    fun expandedHostShowsAddressUnlessReconnectingVisible() {
        val connected = snapshot(ConnectionState.Connected(serverInfo))
        assertEquals(
            "10.0.2.2:7391",
            resolveHostHeaderSubtitle(connected, visibleSessionCount = 2, filter = HubFilter.ALL, isCollapsed = false, showReconnecting = false),
        )

        val reconnecting = snapshot(
            ConnectionState.Reconnecting(attempt = 1, reason = null),
            sessions = listOf(SessionInfo("s1")),
        )
        assertEquals(
            "10.0.2.2:7391",
            resolveHostHeaderSubtitle(reconnecting, visibleSessionCount = 1, filter = HubFilter.ALL, isCollapsed = false, showReconnecting = false),
        )
        assertEquals(
            "Reconnecting…",
            resolveHostHeaderSubtitle(reconnecting, visibleSessionCount = 1, filter = HubFilter.ALL, isCollapsed = false, showReconnecting = true),
        )
    }

    @Test
    fun collapsedConnectedHostSummarizesVisibleSessions() {
        val connected = snapshot(ConnectionState.Connected(serverInfo))

        assertEquals(
            "No sessions",
            resolveHostHeaderSubtitle(connected, visibleSessionCount = 0, filter = HubFilter.ALL, isCollapsed = true, showReconnecting = false),
        )
        assertEquals(
            "Nothing running",
            resolveHostHeaderSubtitle(connected, visibleSessionCount = 0, filter = HubFilter.ACTIVE, isCollapsed = true, showReconnecting = false),
        )
        assertEquals(
            "1 session",
            resolveHostHeaderSubtitle(connected, visibleSessionCount = 1, filter = HubFilter.ALL, isCollapsed = true, showReconnecting = false),
        )
        assertEquals(
            "3 sessions",
            resolveHostHeaderSubtitle(connected, visibleSessionCount = 3, filter = HubFilter.ALL, isCollapsed = true, showReconnecting = false),
        )
    }

    @Test
    fun collapsedDisconnectedHostShowsConnectionStatus() {
        assertEquals(
            "Connecting…",
            resolveHostHeaderSubtitle(snapshot(ConnectionState.Connecting), 0, HubFilter.ALL, isCollapsed = true, showReconnecting = false),
        )
        assertEquals(
            "Tailscale is off",
            resolveHostHeaderSubtitle(snapshot(ConnectionState.WaitingForVpn), 0, HubFilter.ALL, isCollapsed = true, showReconnecting = false),
        )
        assertEquals(
            "Offline",
            resolveHostHeaderSubtitle(snapshot(ConnectionState.Error("Failed to connect to /10.0.2.2:7297")), 0, HubFilter.ALL, isCollapsed = true, showReconnecting = false),
        )
        assertEquals(
            "Disconnected",
            resolveHostHeaderSubtitle(snapshot(ConnectionState.Disconnected), 0, HubFilter.ALL, isCollapsed = true, showReconnecting = false),
        )
    }
}
