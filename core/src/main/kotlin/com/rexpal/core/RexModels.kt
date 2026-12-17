package com.rexpal.core

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

private val AUTO_WINDOW_LABEL = Regex("""^Window\s+[0-9a-fA-F]{6,}$""")
private val HOME_PREFIX = Regex("""^/(?:Users|home)/[^/]+(?=/|$)""")

fun formatDisplayPwd(raw: String?): String? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val path = if (trimmed.startsWith("file://", ignoreCase = true)) {
        runCatching { URI(trimmed).rawPath }
            .getOrNull()
            ?.let { runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrDefault(it) }
            ?: trimmed
    } else {
        trimmed
    }
    return HOME_PREFIX.replaceFirst(path, "~")
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object WaitingForVpn : ConnectionState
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

// Ordered by urgency; the highest value speaks for a pane or tab.
enum class ProgramActivity {
    IDLE,
    DONE,
    WORKING,
    ERROR,
    WAITING,
}

data class ProgramStatus(
    val activity: ProgramActivity,
    val program: String? = null,
    val label: String? = null,
    val detail: String? = null,
    val updatedAt: String = "",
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
    val displayPwd: String?
        get() = formatDisplayPwd(pwd)

    val displayTitle: String
        get() = label?.takeIf { it.isNotBlank() && !it.equals("shell", ignoreCase = true) }
            ?: title?.takeIf { it.isNotBlank() }
            ?: processName?.takeIf { it.isNotBlank() }
            ?: displayPwd?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: label?.takeIf { it.isNotBlank() }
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
        get() = label?.takeIf { it.isNotBlank() && !AUTO_WINDOW_LABEL.matches(it) }
            ?: primaryPane?.displayTitle
            ?: label?.takeIf { it.isNotBlank() }
            ?: "Window"

    val highestActivity: ProgramActivity
        get() = panes.maxOfOrNull { it.status?.activity ?: ProgramActivity.IDLE } ?: ProgramActivity.IDLE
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
    val sessionsSynced: Boolean = false,
) {
    val listsSessions: Boolean
        get() = connectionState is ConnectionState.Connected || (
            sessions.isNotEmpty() &&
                (connectionState is ConnectionState.Connecting || connectionState is ConnectionState.Reconnecting)
            )
}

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
