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
import io.ktor.client.HttpClient
import io.ktor.client.call.HttpClientCall
import io.ktor.client.call.save
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.isSaved
import io.ktor.client.request.HttpRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.HttpResponseData
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HeadersBuilder
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.contentLength
import io.ktor.http.headers
import io.ktor.http.takeFrom
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.io.readByteArray
import kotlin.coroutines.CoroutineContext

/**
 * Answers [request] as planned; [proceed] calls the server. [onProblem] hears why the server's
 * answer could not be changed: the app then gets it as it is.
 */
internal suspend fun MockPlan.answer(
    client: HttpClient,
    request: HttpRequestBuilder,
    onProblem: (String) -> Unit,
    proceed: suspend () -> HttpClientCall,
): HttpClientCall {
    delay(delayMs)
    return when (val action = action) {
        null -> proceed()
        is MockAction.Respond -> action.toCall(client, request)
        is MockAction.Edit -> action.applyTo(proceed(), onProblem)
        is MockAction.Redirect -> {
            target?.let { request.url.takeFrom(Url(it)) }
            request.headers.remove(HttpHeaders.Host)
            proceed()
        }
        is MockAction.Fail -> throw when (action.error) {
            MockError.TIMEOUT -> HttpRequestTimeoutException(request)
            MockError.NO_INTERNET -> noInternetException(request.url.host)
        }
    }
}

@OptIn(InternalAPI::class)
private suspend fun MockAction.Respond.toCall(client: HttpClient, request: HttpRequestBuilder): HttpClientCall {
    val response = HttpResponseData(
        statusCode = HttpStatusCode.fromValue(status),
        requestTime = GMTDate(),
        headers = headers { change(headers.withoutBodyHeaders()) },
        version = HttpProtocolVersion.HTTP_1_1,
        body = ByteReadChannel(body.encodeToByteArray()),
        // Like an engine's: Ktor completes this job once the response is done with.
        callContext = client.coroutineContext + Job(request.executionContext),
    )
    // Saved, so the app can read the body more than once, as it can with a real response.
    return HttpClientCall(client, request.build(), response).save()
}

@OptIn(InternalAPI::class)
private suspend fun MockAction.Edit.applyTo(call: HttpClientCall, onProblem: (String) -> Unit): HttpClientCall {
    val response = call.response
    val newStatus = status?.let { HttpStatusCode.fromValue(it) } ?: response.status
    fun newHeaders(isBodyEdited: Boolean) = headers {
        appendAll(response.headers)
        change(headerChanges(isBodyEdited))
    }
    if (body.isEmpty()) {
        val edited = EditedCall(call, newStatus, newHeaders(isBodyEdited = false), body = null)
        return if (response.isSaved) edited.save() else edited
    }

    val contentType = response.headers[HttpHeaders.ContentType]
    val isTooLarge = (response.contentLength() ?: 0) > MAX_EDITED_BODY
    if (isTooLarge || !isEditableContentType(contentType)) {
        onProblem(if (isTooLarge) BODY_TOO_LARGE else notEditable(contentType).message.orEmpty())
        return call
    }
    val original = response.rawContent.readBuffer().readByteArray()
    return try {
        EditedCall(call, newStatus, newHeaders(isBodyEdited = true), editBody(original, contentType)).save()
    } catch (e: MockException) {
        onProblem(e.message.orEmpty())
        // A streamed body has just been read: hand it out again.
        if (response.isSaved) call else EditedCall(call, response.status, response.headers, original).save()
    }
}

private fun HeadersBuilder.change(changes: List<MockHeader>) {
    changes.forEach { remove(it.name) }
    changes.forEach { if (it.value.isNotEmpty()) append(it.name, it.value) }
}

/** [origin] with another head and, unless [body] is null, another body. */
private class EditedCall(
    origin: HttpClientCall,
    status: HttpStatusCode,
    headers: Headers,
    body: ByteArray?,
) : HttpClientCall(origin.client) {
    init {
        request = EditedRequest(this, origin.request)
        response = EditedResponse(this, origin.response, status, headers, body)
    }
}

private class EditedRequest(override val call: HttpClientCall, origin: HttpRequest) : HttpRequest by origin

private class EditedResponse(
    override val call: HttpClientCall,
    private val origin: HttpResponse,
    override val status: HttpStatusCode,
    override val headers: Headers,
    private val body: ByteArray?,
) : HttpResponse() {
    override val version: HttpProtocolVersion get() = origin.version
    override val requestTime: GMTDate get() = origin.requestTime
    override val responseTime: GMTDate get() = origin.responseTime
    override val coroutineContext: CoroutineContext get() = origin.coroutineContext

    @InternalAPI
    override val rawContent: ByteReadChannel
        get() = if (body == null) origin.rawContent else ByteReadChannel(body)
}
