package io.github.orioneee

import io.github.orioneee.internal.mapbox.MapboxRecorder
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.posix.memcpy

class AxerMapboxRecorder(maxBodySize: Long) {
    constructor() : this(DEFAULT_MAX_BODY_SIZE)

    private val recorder = MapboxRecorder(maxBodySize)

    fun onRequest(method: String, url: String, headers: Map<String, String>, body: NSData?) {
        runCatching { recorder.start(method, url, headers, body?.toByteArray()) }
    }

    fun onResponse(method: String, url: String, status: Int, headers: Map<String, String>, body: NSData?) {
        runCatching { recorder.finish(method, url, status, headers, body?.toByteArray()) }
    }

    fun onError(method: String, url: String, name: String, message: String) {
        runCatching { recorder.fail(method, url, name, message) }
    }

    companion object {
        const val DEFAULT_MAX_BODY_SIZE: Long = 1_000_000
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val result = ByteArray(length.toInt())
    if (result.isNotEmpty()) result.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return result
}
