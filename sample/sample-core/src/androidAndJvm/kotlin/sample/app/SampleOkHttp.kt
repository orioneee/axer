package sample.app

import okhttp3.OkHttpClient
import okhttp3.WebSocket

object SampleOkHttp {
    var createClient: () -> OkHttpClient = { sampleOkHttpClient() }
    var createWebSockets: (OkHttpClient) -> WebSocket.Factory = { it }

    val client by lazy { createClient() }
    val webSockets by lazy { createWebSockets(client) }
}

fun sampleOkHttpClient(configure: OkHttpClient.Builder.() -> Unit = {}): OkHttpClient =
    OkHttpClient.Builder()
        .apply(configure)
        .apply { getIntercepors().forEach(::addInterceptor) }
        .build()
