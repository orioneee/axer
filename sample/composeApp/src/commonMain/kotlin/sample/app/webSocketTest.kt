package sample.app

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.wss
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.send
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Greets on connect, then sends back every message. */
internal const val ECHO_WS = "wss://echo.websocket.org"

/** Answers the upgrade with 403: a handshake the server refuses. */
internal const val REFUSED_WS = "wss://httpbin.org/status/403"

private val SAMPLE_JSON = """{"type":"subscribe","channel":"orders","filters":{"status":["paid","shipped"],"limit":20},"meta":{"client":"axer-sample","retry":true}}"""

/** JSON, plain text and a binary frame, their echoes, then a normal close by the app. */
internal suspend fun ktorWebSocketEcho(client: HttpClient) = runCatching {
    client.wss(ECHO_WS) {
        send(SAMPLE_JSON)
        send("Hello from the Axer sample 👋")
        send(Frame.Binary(true, ByteArray(48) { it.toByte() }))
        // The greeting and three echoes.
        repeat(4) { withTimeoutOrNull(5_000) { incoming.receive() } }
        close(CloseReason(CloseReason.Codes.NORMAL, "Done"))
    }
}

/** Many messages at once: the list and the Messages tab must keep up. */
internal suspend fun ktorWebSocketBurst(client: HttpClient, count: Int = 300) = runCatching {
    client.wss(ECHO_WS) {
        repeat(count) { send("""{"type":"burst","n":$it}""") }
        repeat(count + 1) { withTimeoutOrNull(5_000) { incoming.receive() } ?: return@wss }
        close(CloseReason(CloseReason.Codes.NORMAL, "Burst done"))
    }
}

internal suspend fun ktorWebSocketRefused(client: HttpClient) = runCatching {
    client.wss(REFUSED_WS) { }
}

/** A socket that stays open and sends a tick every second, until stopped or [seconds] pass. */
internal class LiveWebSocket {
    private val stopped = MutableStateFlow(false)

    fun stop() {
        stopped.value = true
    }

    suspend fun run(client: HttpClient, seconds: Int = 60) = runCatching {
        stopped.value = false
        client.wss(ECHO_WS) {
            launch { for (frame in incoming) Unit } // take the echoes
            var tick = 0
            while (tick < seconds && !stopped.value) {
                if (tick % 5 == 4) {
                    send(Frame.Binary(true, ByteArray(16) { (tick + it).toByte() }))
                } else {
                    send("""{"type":"tick","n":$tick,"price":${100 + tick % 7}.${tick % 100}}""")
                }
                tick++
                withTimeoutOrNull(1_000) { stopped.first { it } }
            }
            close(CloseReason(CloseReason.Codes.NORMAL, if (stopped.value) "Stopped" else "Done"))
        }
    }
}

expect suspend fun okHttpWebSocketEcho()
expect suspend fun okHttpWebSocketRefused()
