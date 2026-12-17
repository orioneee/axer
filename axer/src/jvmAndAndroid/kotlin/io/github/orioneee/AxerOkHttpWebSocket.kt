package io.github.orioneee

import io.github.orioneee.internal.okhttp.AxerWebSocketFactory
import okhttp3.OkHttpClient
import okhttp3.WebSocket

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
