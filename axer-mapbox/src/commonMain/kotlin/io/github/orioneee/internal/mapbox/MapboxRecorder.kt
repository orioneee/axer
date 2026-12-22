package io.github.orioneee.internal.mapbox

import io.github.orioneee.internal.ingest.AxerIngest
import io.github.orioneee.internal.ingest.IngestedBody
import io.github.orioneee.internal.ingest.IngestedRequest
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

private const val SOURCE = "mapbox"
private const val MAX_PENDING = 1000
private const val MAX_UNPACKED_SIZE = 64L * 1024 * 1024

internal expect fun gunzip(bytes: ByteArray, maxSize: Int): ByteArray?

internal expect fun unbrotli(bytes: ByteArray, maxSize: Int): ByteArray?

@OptIn(ExperimentalAtomicApi::class)
internal class MapboxRecorder(private val maxBodySize: Long) {
    private class Pending(val key: String, val request: IngestedRequest)

    private val pending = AtomicReference<List<Pending>>(emptyList())

    fun start(method: String, url: String, headers: Map<String, String>, body: ByteArray?) {
        val request = AxerIngest.startMapRequest(SOURCE, method, url, headers, stored(headers, body), maxBodySize) ?: return
        update { (it + Pending(key(method, url), request)).takeLast(MAX_PENDING) }
    }

    fun finish(method: String, url: String, status: Int, headers: Map<String, String>, body: ByteArray?) {
        val request = take(method, url) ?: return
        val contentType = headers.find("content-type")
        request.finish(status, headers, stored(headers, body), contentType)
    }

    fun fail(method: String, url: String, name: String, message: String) {
        take(method, url)?.fail(name, message, "$name: $message")
    }

    private fun stored(headers: Map<String, String>, body: ByteArray?): IngestedBody {
        if (body == null || body.size < 2) return IngestedBody(body)
        val limit = maxBodySize.coerceIn(0, MAX_UNPACKED_SIZE).toInt() + 1
        val encoding = headers.find("x-content-encoding") ?: headers.find("content-encoding")
        val unpacked = when {
            body[0] == 0x1f.toByte() && body[1] == 0x8b.toByte() -> gunzip(body, limit)
            encoding?.trim().equals("br", ignoreCase = true) -> unbrotli(body, limit)
            else -> null
        }
        return IngestedBody(unpacked ?: body)
    }

    private fun Map<String, String>.find(name: String) =
        entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    private fun take(method: String, url: String): IngestedRequest? {
        val key = key(method, url)
        while (true) {
            val current = pending.load()
            val found = current.firstOrNull { it.key == key } ?: return null
            if (pending.compareAndSet(current, current - found)) return found.request
        }
    }

    private inline fun update(change: (List<Pending>) -> List<Pending>) {
        while (true) {
            val current = pending.load()
            if (pending.compareAndSet(current, change(current))) return
        }
    }

    private fun key(method: String, url: String) = "$method $url"
}
