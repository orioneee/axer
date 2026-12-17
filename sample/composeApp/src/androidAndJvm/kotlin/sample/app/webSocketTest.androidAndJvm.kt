package sample.app

import io.github.orioneee.Axer
import io.github.orioneee.okHttpWebSocketFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString

private val webSockets by lazy { Axer.okHttpWebSocketFactory(client) }

/** Waits for the socket to end, and closes it (once) after [closeAfter] messages. */
private class SampleListener(private val closeAfter: Int) : WebSocketListener() {
    val finished = CompletableDeferred<Unit>()
    private var received = 0

    private fun onAnyMessage(webSocket: WebSocket) {
        if (++received == closeAfter) webSocket.close(1000, "Done")
    }

    override fun onMessage(webSocket: WebSocket, text: String) = onAnyMessage(webSocket)
    override fun onMessage(webSocket: WebSocket, bytes: ByteString) = onAnyMessage(webSocket)

    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        webSocket.close(code, null)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        finished.complete(Unit)
    }

    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        finished.complete(Unit)
    }
}

actual suspend fun okHttpWebSocketEcho() {
    val listener = SampleListener(closeAfter = 4) // the greeting and three echoes
    val socket = webSockets.newWebSocket(Request.Builder().url(ECHO_WS).build(), listener)
    // Sent before the connection opens: OkHttp queues them, Axer records them too.
    socket.send("""{"type":"hello","from":"okhttp","features":["echo","binary"]}""")
    socket.send("Plain text over OkHttp")
    socket.send(ByteArray(32) { (it * 7).toByte() }.toByteString())
    if (withTimeoutOrNull(15_000) { listener.finished.await() } == null) socket.cancel()
}

actual suspend fun okHttpWebSocketRefused() {
    val listener = SampleListener(closeAfter = Int.MAX_VALUE)
    val socket = webSockets.newWebSocket(Request.Builder().url(REFUSED_WS).build(), listener)
    if (withTimeoutOrNull(15_000) { listener.finished.await() } == null) socket.cancel()
}
