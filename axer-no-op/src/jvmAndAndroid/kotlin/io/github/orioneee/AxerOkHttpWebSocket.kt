package io.github.orioneee

import okhttp3.OkHttpClient
import okhttp3.WebSocket

/** Does not record anything: returns [client] itself. */
fun Axer.okHttpWebSocketFactory(client: OkHttpClient): WebSocket.Factory = client
