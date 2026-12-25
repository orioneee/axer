package io.github.orioneee.internal.capture

import io.github.orioneee.internal.ingest.AxerIngest
import io.github.orioneee.internal.ingest.IngestedBody
import io.github.orioneee.internal.ingest.IngestedRequest
import org.chromium.net.CronetEngine
import org.chromium.net.CronetException
import org.chromium.net.NetworkException
import org.chromium.net.UploadDataProvider
import org.chromium.net.UrlRequest
import org.chromium.net.UrlResponseInfo
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.WeakHashMap
import java.util.concurrent.Executor

object AxerCronetCapture {
    private val builders = WeakHashMap<UrlRequest.Builder, CronetRecording>()
    private val requests = WeakHashMap<UrlRequest, CronetRecording>()

    @JvmStatic
    fun newUrlRequestBuilder(
        engine: CronetEngine, url: String, callback: UrlRequest.Callback, executor: Executor, site: String,
    ): UrlRequest.Builder {
        val recording = CronetRecording(url, site)
        val builder = engine.newUrlRequestBuilder(url, RecordingCallback(callback, recording), executor)
        synchronized(builders) { builders[builder] = recording }
        return builder
    }

    @JvmStatic
    fun setHttpMethod(builder: UrlRequest.Builder, method: String): UrlRequest.Builder {
        recording(builder)?.method = method
        return builder.setHttpMethod(method)
    }

    @JvmStatic
    fun addHeader(builder: UrlRequest.Builder, name: String, value: String): UrlRequest.Builder {
        recording(builder)?.addHeader(name, value)
        return builder.addHeader(name, value)
    }

    @JvmStatic
    fun setUploadDataProvider(
        builder: UrlRequest.Builder, provider: UploadDataProvider, executor: Executor,
    ): UrlRequest.Builder {
        recording(builder)?.hasBody = true
        return builder.setUploadDataProvider(provider, executor)
    }

    @JvmStatic
    fun build(builder: UrlRequest.Builder): UrlRequest {
        val request = builder.build()
        recording(builder)?.let { synchronized(requests) { requests[request] = it } }
        return request
    }

    @JvmStatic
    fun start(request: UrlRequest) {
        recording(request)?.start()
        request.start()
    }

    @JvmStatic
    fun read(request: UrlRequest, buffer: ByteBuffer) {
        recording(request)?.readFrom = buffer.position()
        request.read(buffer)
    }

    private fun recording(builder: UrlRequest.Builder) = synchronized(builders) { builders[builder] }

    private fun recording(request: UrlRequest) = synchronized(requests) { requests[request] }
}

private class CronetRecording(private val url: String, private val site: String) {
    private val maxBodySize = networkConfig.maxBodySize
    var method: String? = null
    var hasBody = false

    @Volatile
    var readFrom = 0

    private val headers = LinkedHashMap<String, String>()
    private val body = ByteArrayOutputStream()
    private var size = 0L
    private var isStarted = false
    private var request: IngestedRequest? = null

    fun addHeader(name: String, value: String) {
        headers[name] = headers[name]?.let { "$it, $value" } ?: value
    }

    @Synchronized
    fun start() = guard {
        if (isStarted) return@guard
        isStarted = true
        request = AxerIngest.startRequest(
            method = method ?: if (hasBody) "POST" else "GET",
            url = url,
            headers = headers,
            body = IngestedBody(
                if (hasBody) "(streamed request body is not captured)".encodeToByteArray() else null
            ),
            maxBodySize = maxBodySize,
            origin = ClientModules.describe(site),
            config = networkConfig,
        )
    }

    fun onRead(buffer: ByteBuffer) = guard {
        val chunk = buffer.duplicate()
        chunk.flip()
        chunk.position(minOf(readFrom, chunk.limit()))
        size += chunk.remaining()
        if (size > maxBodySize) {
            body.reset()
            return@guard
        }
        val bytes = ByteArray(chunk.remaining())
        chunk.get(bytes)
        body.write(bytes)
    }

    fun finish(info: UrlResponseInfo) = guard {
        val received = info.allHeaders.mapValues { it.value.joinToString(", ") }
        request?.finish(
            status = info.httpStatusCode,
            headers = received,
            body = IngestedBody(body.toByteArray(), size),
            contentType = received.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value,
        )
    }

    fun fail(name: String, message: String, stackTrace: String) = guard {
        request?.fail(name, message, stackTrace)
    }

    private inline fun guard(action: () -> Unit) {
        try {
            action()
        } catch (e: Throwable) {
            println("Axer: failed to capture a Cronet request: $e")
        }
    }
}

private class RecordingCallback(
    private val next: UrlRequest.Callback,
    private val recording: CronetRecording,
) : UrlRequest.Callback() {
    override fun onRedirectReceived(request: UrlRequest, info: UrlResponseInfo, newLocationUrl: String) {
        recording.start()
        next.onRedirectReceived(request, info, newLocationUrl)
    }

    override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) {
        recording.start()
        next.onResponseStarted(request, info)
    }

    override fun onReadCompleted(request: UrlRequest, info: UrlResponseInfo, byteBuffer: ByteBuffer) {
        recording.onRead(byteBuffer)
        next.onReadCompleted(request, info, byteBuffer)
    }

    override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
        recording.finish(info)
        next.onSucceeded(request, info)
    }

    override fun onFailed(request: UrlRequest, info: UrlResponseInfo?, error: CronetException) {
        recording.start()
        val name = if (error is NetworkException) "NetworkException" else "CronetException"
        recording.fail(name, error.message.orEmpty(), error.stackTraceToString())
        next.onFailed(request, info, error)
    }

    override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
        recording.start()
        if (info != null) recording.finish(info) else recording.fail("Canceled", "Canceled by the app", "")
        next.onCanceled(request, info)
    }
}
