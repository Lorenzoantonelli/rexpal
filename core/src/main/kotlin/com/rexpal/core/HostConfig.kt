package com.rexpal.core

import java.net.URI

data class RexHost(
    val id: String,
    val name: String,
    val address: String,
)

data class ResolvedEndpoint(
    val scheme: String,
    val host: String,
    val port: Int,
    val isTls: Boolean,
    val isTailscale: Boolean,
    val controlWsUrl: String,
    val dataWsUrl: String,
    val displayAddress: String,
)

object RexAddressResolver {
    const val DEFAULT_PLAINTEXT_PORT = 7297
    const val DEFAULT_TLS_PORT = 443

    fun resolve(rawInput: String): Result<ResolvedEndpoint> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a host address, such as my-mac.tail1234.ts.net or 192.168.1.10"))
        }
        if (trimmed.contains("://") && !trimmed.startsWith("http://", true) &&
            !trimmed.startsWith("https://", true) && !trimmed.startsWith("ws://", true) &&
            !trimmed.startsWith("wss://", true)
        ) {
            return Result.failure(IllegalArgumentException("Unsupported scheme. Use a Tailscale MagicDNS hostname, https://, or http:// for LAN."))
        }

        val hasExplicitScheme = trimmed.contains("://")
        val normalized = if (hasExplicitScheme) trimmed else "http://$trimmed"

        val uri = runCatching { URI(normalized) }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid address format"))
        }

        val rawHost = uri.host?.trim()?.trimStart('[')?.trimEnd(']')
        if (rawHost.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Missing hostname in address"))
        }

        val tailscale = isTailscaleHost(rawHost)
        val explicitPort = uri.port.takeIf { it > 0 }
        if (uri.port != -1 && (uri.port < 1 || uri.port > 65535)) {
            return Result.failure(IllegalArgumentException("Port must be between 1 and 65535"))
        }

        val isTls = when {
            hasExplicitScheme -> uri.scheme.equals("https", true) || uri.scheme.equals("wss", true)
            explicitPort != null && explicitPort != DEFAULT_TLS_PORT -> false
            else -> tailscale
        }

        val port = explicitPort ?: if (isTls) DEFAULT_TLS_PORT else DEFAULT_PLAINTEXT_PORT
        val wsScheme = if (isTls) "wss" else "ws"
        val httpScheme = if (isTls) "https" else "http"
        val formattedHost = if (rawHost.contains(':') && !rawHost.startsWith('[')) "[$rawHost]" else rawHost
        val defaultPort = (isTls && port == DEFAULT_TLS_PORT) || (!isTls && port == 80)
        val authority = if (defaultPort) formattedHost else "$formattedHost:$port"

        val display = buildString {
            append(rawHost)
            if (!((isTls && port == DEFAULT_TLS_PORT) || (!isTls && port == DEFAULT_PLAINTEXT_PORT))) {
                append(':').append(port)
            }
        }

        return Result.success(
            ResolvedEndpoint(
                scheme = httpScheme,
                host = rawHost,
                port = port,
                isTls = isTls,
                isTailscale = tailscale,
                controlWsUrl = "$wsScheme://$authority/api/control",
                dataWsUrl = "$wsScheme://$authority/api/data",
                displayAddress = display,
            ),
        )
    }

    fun isTailscaleHost(host: String): Boolean {
        val lower = host.lowercase().trimEnd('.')
        if (lower.endsWith(".ts.net")) return true
        if (lower.startsWith("fd7a:115c:a1e0:")) return true
        val octets = lower.split('.')
        if (octets.size == 4) {
            val first = octets[0].toIntOrNull() ?: return false
            val second = octets[1].toIntOrNull() ?: return false
            val third = octets[2].toIntOrNull() ?: return false
            val fourth = octets[3].toIntOrNull() ?: return false
            if (first == 100 && second in 64..127 && third in 0..255 && fourth in 0..255) {
                return true
            }
        }
        return false
    }
}
