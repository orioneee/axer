package io.github.orioneee

import com.mapbox.common.HttpRequest
import com.mapbox.common.HttpRequestOrResponse
import com.mapbox.common.HttpResponse
import com.mapbox.common.HttpServiceFactory
import com.mapbox.common.HttpServiceInterceptorInterface
import com.mapbox.common.HttpServiceInterceptorRequestContinuation
import com.mapbox.common.HttpServiceInterceptorResponseContinuation
import io.github.orioneee.internal.mapbox.MapboxRecorder

object AxerMapbox {
    const val DEFAULT_MAX_BODY_SIZE: Long = 1_000_000

    fun install(
        interceptor: HttpServiceInterceptorInterface? = null,
        maxBodySize: Long = DEFAULT_MAX_BODY_SIZE,
    ) = HttpServiceFactory.setHttpServiceInterceptor(RecordingInterceptor(interceptor, MapboxRecorder(maxBodySize)))
}

private class RecordingInterceptor(
    private val next: HttpServiceInterceptorInterface?,
    private val recorder: MapboxRecorder,
) : HttpServiceInterceptorInterface {
    override fun onRequest(request: HttpRequest, continuation: HttpServiceInterceptorRequestContinuation) {
        if (next == null) {
            record { start(request) }
            continuation.run(HttpRequestOrResponse(request))
            return
        }
        next.onRequest(request) { result ->
            record {
                if (result.isHttpRequest) {
                    start(result.httpRequest)
                } else {
                    start(result.httpResponse.request)
                    finish(result.httpResponse, result.httpResponse.request)
                }
            }
            continuation.run(result)
        }
    }

    override fun onResponse(response: HttpResponse, continuation: HttpServiceInterceptorResponseContinuation) {
        if (next == null) {
            record { finish(response, response.request) }
            continuation.run(response)
            return
        }
        next.onResponse(response) { result ->
            record { finish(result, response.request) }
            continuation.run(result)
        }
    }

    private fun MapboxRecorder.start(request: HttpRequest) =
        start(request.method.name, request.url, request.headers.toMap(), request.body)

    private fun MapboxRecorder.finish(response: HttpResponse, request: HttpRequest) {
        val method = request.method.name
        response.result.fold(
            { error -> fail(method, request.url, error.type.name, error.message) },
            { data -> finish(method, request.url, data.code, data.headers.toMap(), data.data) },
        )
    }

    private inline fun record(action: MapboxRecorder.() -> Unit) {
        runCatching { recorder.action() }
    }
}
