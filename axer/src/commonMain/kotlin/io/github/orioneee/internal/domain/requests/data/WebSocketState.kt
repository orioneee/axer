package io.github.orioneee.internal.domain.requests.data

internal enum class WebSocketStatus { Connecting, Open, Closed, Failed }

/** The state of the WebSocket that [handshake] opened, or tried to. */
internal fun webSocketStatus(handshake: Transaction, connection: WebSocketConnection?): WebSocketStatus =
    when {
        connection != null && connection.failure != null -> WebSocketStatus.Failed
        connection != null && connection.closedTime != null -> WebSocketStatus.Closed
        connection != null -> WebSocketStatus.Open
        handshake.error != null -> WebSocketStatus.Failed
        handshake.responseStatus == null || handshake.responseStatus == 101 -> WebSocketStatus.Connecting
        else -> WebSocketStatus.Failed // the server refused the upgrade
    }

/** How long the connection has been (or was) open, up to [now] while it still is. */
internal fun WebSocketConnection.lifetimeMs(now: Long): Long? {
    val opened = openedTime ?: return null
    return ((closedTime ?: now) - opened).coerceAtLeast(0)
}

/** RFC 6455 close codes. */
internal fun closeCodeName(code: Int): String? = when (code) {
    1000 -> "Normal closure"
    1001 -> "Going away"
    1002 -> "Protocol error"
    1003 -> "Unsupported data"
    1005 -> "No status"
    1006 -> "Abnormal closure"
    1007 -> "Invalid payload"
    1008 -> "Policy violation"
    1009 -> "Message too big"
    1010 -> "Missing extension"
    1011 -> "Internal error"
    1012 -> "Service restart"
    1013 -> "Try again later"
    1014 -> "Bad gateway"
    1015 -> "TLS handshake failure"
    else -> null
}

/** "1000 Normal closure: bye", or whatever part of it is known. */
internal fun WebSocketConnection.closeDescription(): String? {
    failure?.let { return it }
    val code = closeCode ?: return closeReason
    return buildString {
        append(code)
        closeCodeName(code)?.let { append(' ').append(it) }
        closeReason?.let { append(": ").append(it) }
    }
}
