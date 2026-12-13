package com.rexpal.core

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val info: ServerInfo) : ConnectionState
    data class Reconnecting(val attempt: Int, val reason: String?) : ConnectionState
    data class Error(val message: String, val isAuthDenied: Boolean = false) : ConnectionState
}

data class ServerInfo(
    val apiRevision: Int,
    val serverRevision: Int,
    val clientId: String,
    val maxMessageBytes: Int,
)

data class RectFraction(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
) {
    companion object {
        val Full = RectFraction(0f, 0f, 1f, 1f)
    }
}

enum class ProgramActivity {
    IDLE,
    WORKING,
    WAITING,
    ERROR,
}

data class ProgramStatus(
    val activity: ProgramActivity,
    val program: String? = null,
    val label: String? = null,
    val detail: String? = null,
)

data class PaneInfo(
    val blockId: String,
    val label: String? = null,
    val title: String? = null,
    val pwd: String? = null,
    val processName: String? = null,
    val ownerClientId: String? = null,
    val rect: RectFraction = RectFraction.Full,
    val status: ProgramStatus? = null,
    val isFloating: Boolean = false,
) {
    val displayTitle: String
        get() = label?.takeIf { it.isNotBlank() }
            ?: title?.takeIf { it.isNotBlank() }
            ?: processName?.takeIf { it.isNotBlank() }
            ?: "Terminal"
}

data class WindowInfo(
    val windowId: String,
    val label: String? = null,
    val focusedBlockId: String? = null,
    val zoomedBlockId: String? = null,
    val panes: List<PaneInfo> = emptyList(),
) {
    val primaryPane: PaneInfo?
        get() = panes.firstOrNull { it.blockId == focusedBlockId } ?: panes.firstOrNull()

    val displayTitle: String
        get() = label?.takeIf { it.isNotBlank() }
            ?: primaryPane?.displayTitle
            ?: "Window"

    val highestActivity: ProgramActivity
        get() = when {
            panes.any { it.status?.activity == ProgramActivity.WAITING } -> ProgramActivity.WAITING
            panes.any { it.status?.activity == ProgramActivity.ERROR } -> ProgramActivity.ERROR
            panes.any { it.status?.activity == ProgramActivity.WORKING } -> ProgramActivity.WORKING
            else -> ProgramActivity.IDLE
        }
}

data class SessionInfo(
    val sessionId: String,
    val label: String? = null,
    val revision: Long = 0L,
    val activeWindowId: String? = null,
    val windows: List<WindowInfo> = emptyList(),
) {
    val displayTitle: String
        get() = label?.takeIf { it.isNotBlank() } ?: sessionId.take(12)
}

enum class SplitDirection(val wireValue: String) {
    RIGHT("horizontal"),
    DOWN("vertical"),
}

data class DataTicket(
    val ticket: String,
    val expiresInMs: Long,
)

data class HostSnapshot(
    val host: RexHost,
    val endpoint: ResolvedEndpoint?,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val sessions: List<SessionInfo> = emptyList(),
)

sealed interface TerminalApcEvent {
    data class Resize(
        val cols: Int,
        val rows: Int,
        val cellWidthPx: Int,
        val cellHeightPx: Int,
        val owner: String?,
    ) : TerminalApcEvent

    data class Theme(
        val scheme: String?,
        val foreground: String?,
        val background: String?,
        val cursor: String?,
    ) : TerminalApcEvent

    data class ChildExited(val exitCode: Int?) : TerminalApcEvent
}
