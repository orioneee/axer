package io.github.orioneee

import io.github.orioneee.internal.processors.RecordHandle
import io.github.orioneee.internal.processors.WebSocketProcessor
import io.github.orioneee.internal.processors.WebSocketRecorder
import io.github.orioneee.internal.storage.AxerSettings
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

/**
 * A [WebSocket.Factory] that records the WebSockets it opens: the handshake shows up among the
 * requests, and its messages in the request's Messages tab.
 *
 * ```
 * val webSockets = Axer.okHttpWebSocketFactory(client)
 * val socket = webSockets.newWebSocket(request, listener)
 * ```
 *
 * The handshake is recorded by the client's [AxerOkhttpInterceptor], with its filters and
 * reducers. A client without one (or with it only as a network interceptor, which OkHttp skips
 * for WebSockets) gets a default one added.
 */
fun Axer.okHttpWebSocketFactory(client: OkHttpClient): WebSocket.Factory =
    AxerWebSocketFactory(client)

private class AxerWebSocketFactory(private val client: OkHttpClient) : WebSocket.Factory {
    private val recordingClient: OkHttpClient by lazy {
        if (client.interceptors.any { it is AxerOkhttpInterceptor }) {
            client
        } else {
            val interceptor = client.networkInterceptors.firstOrNull { it is AxerOkhttpInterceptor }
                ?: AxerOkhttpInterceptor()
            client.newBuilder().addInterceptor(interceptor).build()
        }
    }

    override fun newWebSocket(request: Request, listener: WebSocketListener): WebSocket {
        val link = try {
            if (AxerSettings.enableRequestMonitor.get()) OkHttpWebSocketLink() else null
        } catch (_: Throwable) {
            null
        } ?: return client.newWebSocket(request, listener)

        val tagged = request.newBuilder().tag(OkHttpWebSocketLink::class.java, link).build()
        val socket = recordingClient.newWebSocket(tagged, RecordingListener(listener, link))
        return link.wrap(socket)
    }
}

/**
 * Ties a WebSocket's frames to its handshake: [AxerOkhttpInterceptor] finds it in the
 * request's tags and attaches the recorded request.
 */
internal class OkHttpWebSocketLink {
    @Volatile
    private var handle: RecordHandle? = null

    @Volatile
    private var maxMessageSize = 0L

    @Volatile
    private var recorder: WebSocketRecorder? = null

    @Volatile
    private var wrapper: RecordingWebSocket? = null

    // Messages sent before the connection opened, recorded once it does.
    private val pending = ArrayList<PendingMessage>()

    internal fun onHandshakeRecorded(handle: RecordHandle, maxBodySize: Long) {
        this.handle = handle
        maxMessageSize = maxBodySize
    }

    fun wrap(socket: WebSocket): WebSocket = synchronized(this) {
        wrapper ?: RecordingWebSocket(socket, this).also { wrapper = it }
    }

    fun onOpened() = guard {
        val handle = handle ?: return@guard
        val started = WebSocketProcessor.start(handle, maxMessageSize)
        val queued = synchronized(this) {
            recorder = started
            pending.toList().also { pending.clear() }
        }
        queued.forEach { it.recordTo(started) }
    }

    fun recorder(): WebSocketRecorder? = recorder

    fun onSent(message: PendingMessage) = guard {
        val current = synchronized(this) {
            recorder ?: run {
                if (pending.size < MAX_PENDING) pending += message
                null
            }
        }
        current?.let(message::recordTo)
    }

    private companion object {
        const val MAX_PENDING = 100
    }
}

internal class PendingMessage(
    private val text: String?,
    private val bytes: ByteString?,
    private val time: Long = System.currentTimeMillis(),
) {
    fun recordTo(recorder: WebSocketRecorder) {
        val message = if (text != null) {
            recorder.captureText(isOutgoing = true, text, time)
        } else {
            val data = bytes ?: return
            // Copy only what is kept.
            recorder.capture(
                isOutgoing = true,
                isBinary = true,
                data = data.substring(0, minOf(data.size, MAX_COPY)).toByteArray(),
                totalSize = data.size,
                time = time,
            )
        }
        recorder.record(message)
    }

    private companion object {
        const val MAX_COPY = 1 shl 20
    }
}

/** The app's handle to the socket: what it sends and closes is recorded, then passed on. */
private class RecordingWebSocket(
    private val delegate: WebSocket,
    private val link: OkHttpWebSocketLink,
) : WebSocket by delegate {
    override fun send(text: String): Boolean =
        delegate.send(text).also { if (it) link.onSent(PendingMessage(text, null)) }

    override fun send(bytes: ByteString): Boolean =
        delegate.send(bytes).also { if (it) link.onSent(PendingMessage(null, bytes)) }

    override fun close(code: Int, reason: String?): Boolean {
        guard { link.recorder()?.onCloseSent(code, reason) }
        return delegate.close(code, reason)
    }
}

/** Records what the server sends, then hands the app the recording socket. */
private class RecordingListener(
    private val delegate: WebSocketListener,
    private val link: OkHttpWebSocketLink,
) : WebSocketListener() {
    override fun onOpen(webSocket: WebSocket, response: Response) {
        link.onOpened()
        delegate.onOpen(link.wrap(webSocket), response)
    }

    override fun onMessage(webSocket: WebSocket, text: String) {
        guard { link.recorder()?.let { it.record(it.captureText(isOutgoing = false, text)) } }
        delegate.onMessage(link.wrap(webSocket), text)
    }

    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
        guard {
            link.recorder()?.let {
                val kept = bytes.substring(0, minOf(bytes.size, 1 shl 20)).toByteArray()
                it.record(it.capture(isOutgoing = false, isBinary = true, kept, totalSize = bytes.size))
            }
        }
        delegate.onMessage(link.wrap(webSocket), bytes)
    }

    // The peer's close frame: the connection is closing (OkHttp may report onClosed much
    // later, or never if the app does not answer it).
    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        guard { link.recorder()?.onClosed(code, reason) }
        delegate.onClosing(link.wrap(webSocket), code, reason)
    }

    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        guard { link.recorder()?.onClosed(code, reason) }
        delegate.onClosed(link.wrap(webSocket), code, reason)
    }

    // Before onOpen the handshake failed, and the interceptor recorded why.
    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        guard { link.recorder()?.onFailure(t) }
        delegate.onFailure(link.wrap(webSocket), t, response)
    }
}

private inline fun guard(block: () -> Unit) {
    try {
        block()
    } catch (e: Throwable) {
        println("Axer: failed to record WebSocket activity: $e")
    }
}
