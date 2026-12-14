package com.rexpal.ui

import com.rexpal.core.ConnectionState
import com.rexpal.core.HostSnapshot
import com.rexpal.core.RexHost
import com.rexpal.core.ServerInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class HubNewSessionDecisionTest {
    private val serverInfo = ServerInfo(
        apiRevision = 11,
        serverRevision = 1,
        clientId = "test-client",
        maxMessageBytes = 1024 * 1024,
    )

    private fun snapshot(id: String, connected: Boolean) = HostSnapshot(
        host = RexHost(id = id, name = "Host $id", address = "$id.ts.net"),
        endpoint = null,
        connectionState = if (connected) ConnectionState.Connected(serverInfo) else ConnectionState.Disconnected,
    )

    @Test
    fun hidesFabWhenExpandedOrNoHostsConnected() {
        val oneConnected = listOf(snapshot("a", connected = true))
        val allOffline = listOf(snapshot("a", connected = false), snapshot("b", connected = false))

        assertEquals(NewSessionFabAction.Hidden, resolveNewSessionFabAction(isCompact = false, snapshots = oneConnected))
        assertEquals(NewSessionFabAction.Hidden, resolveNewSessionFabAction(isCompact = true, snapshots = emptyList()))
        assertEquals(NewSessionFabAction.Hidden, resolveNewSessionFabAction(isCompact = true, snapshots = allOffline))
    }

    @Test
    fun createsDirectlyWhenSingleHostIsConnected() {
        val snapshots = listOf(
            snapshot("offline", connected = false),
            snapshot("mac", connected = true),
        )

        assertEquals(
            NewSessionFabAction.CreateDirectly("mac"),
            resolveNewSessionFabAction(isCompact = true, snapshots = snapshots),
        )
    }

    @Test
    fun picksFromConnectedHostsOnlyWhenMultipleAreConnected() {
        val mac = snapshot("mac", connected = true)
        val offline = snapshot("offline", connected = false)
        val linux = snapshot("linux", connected = true)

        assertEquals(
            NewSessionFabAction.PickHost(listOf(mac, linux)),
            resolveNewSessionFabAction(isCompact = true, snapshots = listOf(mac, offline, linux)),
        )
    }
}
