package io.github.orioneee.internal.mock

import io.github.orioneee.internal.domain.mock.BODY_TOO_LARGE
import io.github.orioneee.internal.domain.mock.MAX_EDITED_BODY
import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockError
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockHeader
import io.github.orioneee.internal.domain.mock.editBody
import io.github.orioneee.internal.domain.mock.headerChanges
import io.github.orioneee.internal.domain.mock.isEditableContentType
import io.github.orioneee.internal.domain.mock.notEditable
import io.github.orioneee.internal.domain.mock.withoutBodyHeaders
import io.ktor.http.HttpStatusCode
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal actual fun noInternetException(host: String): Exception =
    UnknownHostException("Unable to resolve host \"$host\": No address associated with hostname")

/**
 * Answers the request of [chain] as planned. [onProblem] hears why the server's answer could not be
 * changed: the app then gets it as it is.
 */
internal fun MockPlan.answer(chain: Interceptor.Chain, onProblem: (String) -> Unit): Response {
    chain.sleep(delayMs)
    val request = chain.request()
    return when (val action = action) {
        null -> chain.proceed(request)
        is MockAction.Edit -> action.applyTo(chain.proceed(request), onProblem)
        is MockAction.Redirect -> if (chain.connection() != null) {
            // Already connected to the original host.
            onProblem("Redirect needs addInterceptor, not addNetworkInterceptor")
            chain.proceed(request)
        } else {
            chain.proceed(request.newBuilder().url(target ?: request.url.toString()).removeHeader("Host").build())
        }
        is MockAction.Fail -> throw when (action.error) {
            MockError.TIMEOUT -> SocketTimeoutException("timeout")
            MockError.NO_INTERNET -> noInternetException(request.url.host)
        }

        is MockAction.Respond -> {
            // OkHttp insists that a network interceptor makes its call.
            if (chain.connection() != null) chain.proceed(request).close()
            val headers = Headers.Builder().change(action.headers.withoutBodyHeaders()).build()
            val now = System.currentTimeMillis()
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(action.status)
                .message(HttpStatusCode.fromValue(action.status).description)
                .headers(headers)
                .body(action.body.encodeToByteArray().toResponseBody(headers["Content-Type"]?.toMediaTypeOrNull()))
                .sentRequestAtMillis(now)
                .receivedResponseAtMillis(now)
                .build()
        }
    }
}

private fun MockAction.Edit.applyTo(response: Response, onProblem: (String) -> Unit): Response {
    val edited = response.newBuilder()
    status?.let { edited.code(it).message(HttpStatusCode.fromValue(it).description) }
    if (body.isNotEmpty()) {
        val contentType = response.header("Content-Type")
        val bytes = try {
            if (!isEditableContentType(contentType)) throw notEditable(contentType)
            // Looks at the body without taking it, so the app can still read it if the edit fails.
            val source = response.body.source()
            if (source.request(MAX_EDITED_BODY + 1L)) throw MockException(BODY_TOO_LARGE)
            editBody(source.buffer.snapshot().toByteArray(), contentType)
        } catch (e: MockException) {
            onProblem(e.message.orEmpty())
            return response
        } catch (e: IOException) {
            response.close()
            throw e
        }
        edited.body(bytes.toResponseBody(response.body.contentType()))
        response.close()
    }
    return edited
        .headers(response.headers.newBuilder().change(headerChanges(isBodyEdited = body.isNotEmpty())).build())
        .build()
}

private fun Headers.Builder.change(changes: List<MockHeader>): Headers.Builder {
    changes.forEach { removeAll(it.name) }
    changes.forEach { if (it.value.isNotEmpty()) add(it.name, it.value) }
    return this
}

/** Blocks like a slow server would, but gives up as soon as the app cancels the call. */
private fun Interceptor.Chain.sleep(ms: Long) {
    val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ms)
    while (true) {
        val left = TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime())
        if (left <= 0) return
        if (call().isCanceled()) throw IOException("Canceled")
        try {
            Thread.sleep(minOf(left, 50))
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("interrupted")
        }
    }
}
