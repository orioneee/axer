package io.github.orioneee.internal.capture

import io.github.orioneee.AxerOkhttpInterceptor
import io.github.orioneee.AutoAxerPlugin
import io.github.orioneee.AxerPlugin
import io.github.orioneee.internal.okhttp.AxerWebSocketFactory
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttpConfig
import io.ktor.client.plugins.pluginOrNull
import io.ktor.util.AttributeKey
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

private val AutoInstalledKey = AttributeKey<Unit>("AxerAutoInstalled")

object AxerCapture {
    @JvmStatic
    fun build(builder: OkHttpClient.Builder, site: String): OkHttpClient {
        guard { attach(builder, site) }
        return builder.build()
    }

    @JvmStatic
    fun okHttp(client: OkHttpClient, site: String): OkHttpClient =
        guard { build(client.newBuilder(), site) } ?: client

    @JvmStatic
    fun buildForKtor(builder: OkHttpClient.Builder): OkHttpClient {
        guard {
            val auto = builder.interceptors().filterIsInstance<OriginInterceptor>().filter { it.auto != null }
            builder.interceptors().removeAll { it in auto || auto.any { origin -> origin.auto === it } }
        }
        return builder.build()
    }

    @JvmStatic
    fun ktor(client: HttpClient, site: String): HttpClient {
        guard {
            client.attributes.put(ClientOriginKey, clientOrigin(site))
            val isInstalled = client.pluginOrNull(AxerPlugin) != null || AutoInstalledKey in client.attributes
            if (!isInstalled && !hasOwnInterceptor(client)) {
                AutoAxerPlugin.install(AutoAxerPlugin.prepare {}, client)
                client.attributes.put(AutoInstalledKey, Unit)
            }
        }
        return client
    }

    @JvmStatic
    fun newWebSocket(factory: WebSocket.Factory, request: Request, listener: WebSocketListener): WebSocket {
        val recording = if (factory is OkHttpClient) AxerWebSocketFactory(factory) else factory
        return recording.newWebSocket(request, listener)
    }

    private fun attach(builder: OkHttpClient.Builder, site: String) {
        val interceptors = builder.interceptors()
        val previous = interceptors.filterIsInstance<OriginInterceptor>()
        var auto = previous.firstNotNullOfOrNull { it.auto }
        interceptors.removeAll(previous)
        val hasManual = (interceptors + builder.networkInterceptors()).any { it is AxerOkhttpInterceptor && it !== auto }
        if (hasManual) {
            auto?.let(interceptors::remove)
            auto = null
        } else if (auto == null || auto !in interceptors) {
            auto = AxerOkhttpInterceptor(networkConfig).also(interceptors::add)
        }
        interceptors.add(0, OriginInterceptor(clientOrigin(site), auto))
    }

    private fun hasOwnInterceptor(client: HttpClient): Boolean {
        val okHttp = (client.engine.config as? OkHttpConfig)?.preconfigured ?: return false
        val auto = okHttp.interceptors.filterIsInstance<OriginInterceptor>().mapNotNull { it.auto }
        return (okHttp.interceptors + okHttp.networkInterceptors)
            .any { it is AxerOkhttpInterceptor && it !in auto }
    }

    private fun clientOrigin(site: String) = ClientOrigin { ClientModules.describe(site) }

    private inline fun <T> guard(action: () -> T): T? = try {
        action()
    } catch (e: Throwable) {
        println("Axer: failed to attach to a client: $e")
        null
    }
}

private class OriginInterceptor(
    private val origin: ClientOrigin,
    val auto: AxerOkhttpInterceptor?,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().tag(ClientOrigin::class.java, origin).build())
}
