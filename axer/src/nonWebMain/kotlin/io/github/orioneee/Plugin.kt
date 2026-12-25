package io.github.orioneee

import io.github.orioneee.internal.capture.ClientOriginKey
import io.github.orioneee.internal.capture.networkConfig
import io.github.orioneee.internal.domain.mock.MockMark
import io.github.orioneee.internal.domain.requests.data.RequestOrigin
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BODY_SKIPPED
import io.github.orioneee.internal.domain.requests.formatters.BODY_TOO_LARGE_PREFIX
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.extentions.hostAndPort
import io.github.orioneee.internal.extentions.isValidImage
import io.github.orioneee.internal.extentions.toBodyType
import io.github.orioneee.internal.logger.getSavableError
import io.github.orioneee.internal.mock.MockPlan
import io.github.orioneee.internal.mock.Mocks
import io.github.orioneee.internal.mock.answer
import io.github.orioneee.internal.processors.HeldBody
import io.github.orioneee.internal.processors.RecordHandle
import io.github.orioneee.internal.processors.RequestProcessor
import io.github.orioneee.internal.processors.SessionManager
import io.github.orioneee.internal.storage.AxerSettings
import io.ktor.client.call.HttpClientCall
import io.ktor.client.call.replaceResponse
import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.ClientPluginBuilder
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.isSaved
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.HttpResponseContainer
import io.ktor.client.statement.HttpResponsePipeline
import io.ktor.util.AttributeKey
import io.github.orioneee.internal.processors.WebSocketProcessor
import io.github.orioneee.internal.processors.recordedBy
import io.ktor.http.HttpHeaders
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.isWebsocket
import io.ktor.util.split
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.discard
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ClosedByteChannelException
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.readByteArray
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

private class KtorRecording(var transaction: TransactionFull, val handle: RecordHandle, val requestHeld: HeldBody) {
    val responseHeld = HeldBody()

    fun release() {
        requestHeld.release()
        responseHeld.release()
    }
}

private val RecordingKey = AttributeKey<KtorRecording>("AxerRecording")

/**
 * Axer must never change or break the host's call, except as a mock rule asks (see [Mocks]):
 * - request bodies backed by a channel/writer are never read (they are single-use);
 * - streaming responses are observed through a separate channel;
 * - every capture step is guarded, only exceptions from `proceed` reach the caller.
 */
internal val AxerPlugin: ClientPlugin<AxerKtorPluginConfig> =
    createClientPlugin("Axer", ::AxerKtorPluginConfig) { recordCalls() }

internal val AutoAxerPlugin: ClientPlugin<AxerKtorPluginConfig> =
    createClientPlugin("Axer", { networkConfig }) { recordCalls() }

private fun ClientPluginBuilder<AxerKtorPluginConfig>.recordCalls() {
    on(Send) { request ->
        // Rules see the request itself: recording may be filtered out, or reduced to hide secrets.
        val plan = planMock(request)
        val recording = try {
            startRecording(request, pluginConfig, plan?.mark, client.attributes.getOrNull(ClientOriginKey)?.value)
        } catch (e: Throwable) {
            println("Axer: failed to capture request: $e")
            null
        }
        if (recording == null && plan == null) return@on proceed(request)
        if (recording != null) request.attributes.put(RecordingKey, recording)

        val call = try {
            if (plan == null) {
                proceed(request)
            } else {
                plan.answer(
                    client = this@recordCalls.client,
                    request = request,
                    onProblem = { recording?.run { transaction = transaction.withMockProblem(it) } },
                    proceed = { proceed(request) },
                )
            }
        } catch (e: Throwable) {
            if (recording != null) try {
                RequestProcessor.onFailed(
                    handle = recording.handle,
                    request = recording.transaction.updateToError(
                        error = e.getSavableError(),
                        time = Clock.System.now().toEpochMilliseconds()
                    ),
                    recording.requestHeld,
                )
            } catch (_: Throwable) {
                recording.release()
            }
            throw e
        }

        if (recording == null) return@on call
        try {
            captureResponse(recording, call, pluginConfig)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("Axer: failed to capture response: $e")
            recording.release()
            call
        }
    }

    // The WebSockets plugin turns a handshake into a session in Transform; wrap that
    // session so its frames get recorded against the handshake's request.
    client.responsePipeline.intercept(HttpResponsePipeline.After) { container ->
        val session = container.response as? DefaultClientWebSocketSession ?: return@intercept
        val recording = context.request.attributes.getOrNull(RecordingKey) ?: return@intercept
        val recorded = try {
            session.recordedBy(WebSocketProcessor.start(recording.handle, this@recordCalls.pluginConfig.maxBodySize))
        } catch (e: Throwable) {
            println("Axer: failed to capture WebSocket: $e")
            return@intercept
        }
        proceedWith(HttpResponseContainer(container.expectedType, recorded))
    }
}

private fun planMock(builder: HttpRequestBuilder): MockPlan? {
    // An address that can't be built is for the client to report.
    val url = runCatching { builder.url.build() }.getOrNull() ?: return null
    if (url.protocol.isWebsocket()) return null
    return Mocks.plan(builder.method.value, url) {
        (builder.body as? OutgoingContent.ByteArrayContent)?.bytes()
    }
}

@OptIn(ExperimentalTime::class)
private fun startRecording(
    builder: HttpRequestBuilder,
    config: AxerKtorPluginConfig,
    mock: MockMark?,
    origin: RequestOrigin?,
): KtorRecording? {
    if (!AxerSettings.enableRequestMonitor.get()) return null
    val held = HeldBody()
    return try {
        startRecording(builder, config, mock, origin, held).also { if (it == null) held.release() }
    } catch (e: Throwable) {
        held.release()
        throw e
    }
}

@OptIn(ExperimentalTime::class)
private fun startRecording(
    builder: HttpRequestBuilder,
    config: AxerKtorPluginConfig,
    mock: MockMark?,
    origin: RequestOrigin?,
    held: HeldBody,
): KtorRecording? {
    val url = builder.url.build()
    val host = url.hostAndPort()
    val content = builder.body as? OutgoingContent

    // Ktor keeps Content-Type/Length on the content, not in the request headers.
    val headers = builder.headers.entries()
        .associate { entry -> entry.key to entry.value.joinToString(", ") }
        .toMutableMap()
    content?.contentType?.let { headers.putIfMissing(HttpHeaders.ContentType, it.toString()) }
    content?.contentLength?.let { headers.putIfMissing(HttpHeaders.ContentLength, it.toString()) }

    var state = TransactionFull(
        sendTime = Clock.System.now().toEpochMilliseconds(),
        method = builder.method.value,
        host = host,
        path = url.encodedPathAndQuery,
        scheme = url.protocol.name,
        requestHeaders = headers,
        requestBody = captureRequestBody(content, config.maxBodySize, held),
        sessionIdentifier = SessionManager.sessionId,
        mock = mock,
        origin = origin,
    )
    val request = state.asRequest()
    if (!config.requestFilter.invoke(request)) return null
    // Selectors see the reduced request, so a reducer that masks a token
    // also keeps it out of "important" values.
    val reduced = config.requestReducer.invoke(request)
    state = state.copy(
        importantInRequest = config.requestImportantSelector.invoke(reduced),
        requestHeaders = reduced.headers,
        requestBody = reduced.body,
        method = reduced.method,
        host = reduced.host,
        path = reduced.path,
        sendTime = reduced.sendTime
    )
    val handle = RequestProcessor.onSend(
        state,
        config.retentionPeriodInSeconds,
        config.retentionSizeInBytes
    )
    return KtorRecording(state, handle, held)
}

private fun captureRequestBody(content: OutgoingContent?, maxBodySize: Long, held: HeldBody): ByteArray? =
    when (content) {
        null, is OutgoingContent.NoContent, is OutgoingContent.ProtocolUpgrade -> null
        is OutgoingContent.ByteArrayContent -> content.bytes().let {
            when {
                it.size > maxBodySize -> tooLarge(maxBodySize, it.size.toLong())
                !held.fits(it.size.toLong()) -> BODY_SKIPPED.encodeToByteArray()
                else -> it
            }
        }
        // Channel/writer bodies (files, multipart, setBody(ByteReadChannel)) are
        // single-use: reading them here would send an empty body.
        else -> "(streamed request body ${content::class.simpleName ?: ""} is not captured)"
            .encodeToByteArray()
    }

@OptIn(ExperimentalTime::class, InternalAPI::class)
private suspend fun captureResponse(
    recording: KtorRecording,
    call: HttpClientCall,
    config: AxerKtorPluginConfig,
): HttpClientCall {
    val response = call.response
    val responseTime = Clock.System.now().toEpochMilliseconds()
    val headers = response.headers.entries()
        .associate { entry -> entry.key to entry.value.joinToString(", ") }
    val max = config.maxBodySize
    val contentLength = response.contentLength()
    val contentType = runCatching { response.contentType() }.getOrNull()
    val held = recording.responseHeld

    fun finish(body: ByteArray, bodyType: BodyType, failure: Throwable? = null) {
        val finishedState = recording.transaction.updateToFinished(
            responseBody = body,
            responseTime = responseTime,
            responseHeaders = headers,
            responseStatus = response.status.value,
            bodyType = bodyType
        )
        val resp = finishedState.asResponse()
        if (!config.responseFilter.invoke(resp)) {
            RequestProcessor.discard(recording.handle, recording.requestHeld, held)
            return
        }
        val reducedResponse = config.responseReducer.invoke(resp)
        RequestProcessor.onFinished(
            recording.handle,
            finishedState.copy(
                importantInResponse = config.responseImportantSelector.invoke(reducedResponse),
                responseHeaders = reducedResponse.headers,
                responseBody = reducedResponse.body,
                responseStatus = reducedResponse.status,
                responseDefaultType = reducedResponse.bodyType,
                error = failure?.getSavableError(),
            ),
            recording.requestHeld,
            held,
        )
    }

    suspend fun record(channel: ByteReadChannel) {
        val captured = Buffer()
        var failure: Throwable? = null
        var isSkipped = false
        try {
            val chunk = ByteArray(8_192)
            while (captured.size <= max) {
                val read = channel.readAvailable(chunk)
                if (read == -1) break
                if (!held.fits(captured.size + read, contentLength ?: 0)) {
                    isSkipped = true
                    captured.clear()
                    held.release()
                    break
                }
                captured.write(chunk, 0, read)
            }
        } catch (e: Throwable) {
            failure = e
        }
        val error = failure?.connectionFailure()
            ?: response.rawContent.closedCause?.connectionFailure()?.takeIf { it is IOException }
        if (isSkipped) {
            finish(BODY_SKIPPED.encodeToByteArray(), BodyType.RAW_TEXT, error)
        } else if (captured.size > max) {
            captured.clear()
            held.release()
            finish("$BODY_TOO_LARGE_PREFIX$max bytes".encodeToByteArray(), BodyType.RAW_TEXT, error)
        } else {
            val bytes = captured.readByteArray()
            finish(bytes, if (bytes.isValidImage()) BodyType.IMAGE else contentType.toBodyType(), error)
        }
        if (failure is CancellationException) throw failure
    }

    when {
        contentLength == 0L || call.request.method.value == "HEAD" ||
            response.status.value in listOf(101, 204, 304) ->
            finish(ByteArray(0), BodyType.RAW_TEXT)
        contentLength != null && contentLength > max ->
            finish(tooLarge(max, contentLength), BodyType.RAW_TEXT)
        response.isSaved -> record(response.rawContent)
        contentType?.match("text/event-stream") == true ->
            finish(ByteArray(0), BodyType.RAW_TEXT)
        !held.fits(1, contentLength ?: 0) ->
            finish(BODY_SKIPPED.encodeToByteArray(), BodyType.RAW_TEXT)
        else -> {
            // Like Ktor's ResponseObserver, give the app its own channel immediately.
            val (copy, original) = response.rawContent.split(response)
            call.client.launch {
                try {
                    record(copy)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    println("Axer: failed to capture streaming response: $e")
                    recording.release()
                } finally {
                    // After hitting the limit, keep draining so the caller can continue.
                    runCatching { copy.discard() }
                }
            }
            return call.replaceResponse { original }
        }
    }
    return call
}

private const val CHANNEL_CANCELLED = "Channel was cancelled"

private fun Throwable.connectionFailure(): Throwable? {
    var root = this
    while (root is CancellationException || root is ClosedByteChannelException) {
        root = root.cause?.takeIf { it !== root } ?: return this.takeIf { root is ClosedByteChannelException }
    }
    return root.takeIf { it.message != CHANNEL_CANCELLED }
}

private fun MutableMap<String, String>.putIfMissing(name: String, value: String) {
    if (keys.none { it.equals(name, ignoreCase = true) }) put(name, value)
}

internal fun tooLarge(max: Long, size: Long): ByteArray =
    "$BODY_TOO_LARGE_PREFIX$max bytes but got $size bytes".encodeToByteArray()
