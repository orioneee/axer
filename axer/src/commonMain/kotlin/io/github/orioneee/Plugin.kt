package io.github.orioneee

import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.extentions.isValidImage
import io.github.orioneee.internal.extentions.toBodyType
import io.github.orioneee.internal.logger.getSavableError
import io.github.orioneee.internal.processors.RecordHandle
import io.github.orioneee.internal.processors.RequestProcessor
import io.github.orioneee.internal.processors.SessionManager
import io.github.orioneee.internal.storage.AxerSettings
import io.ktor.client.call.HttpClientCall
import io.ktor.client.plugins.api.ClientPlugin
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.isSaved
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.http.HttpHeaders
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

private class KtorRecording(val transaction: TransactionFull, val handle: RecordHandle)

/**
 * Axer must never change or break the host's call:
 * - request bodies backed by a channel/writer are never read (they are single-use);
 * - streaming responses (`prepareX().execute { }`) are not saved, so streaming keeps working;
 * - every capture step is guarded, only exceptions from `proceed` reach the caller.
 */
@OptIn(ExperimentalTime::class)
internal val AxerPlugin: ClientPlugin<AxerKtorPluginConfig> =
    createClientPlugin("Axer", ::AxerKtorPluginConfig) {
        on(Send) { request ->
            val recording = try {
                startRecording(request, pluginConfig)
            } catch (e: Throwable) {
                println("Axer: failed to capture request: $e")
                null
            } ?: return@on proceed(request)

            val call = try {
                proceed(request)
            } catch (e: Throwable) {
                try {
                    RequestProcessor.onFailed(
                        recording.handle,
                        recording.transaction.updateToError(
                            e.getSavableError(),
                            Clock.System.now().toEpochMilliseconds()
                        )
                    )
                } catch (_: Throwable) {
                }
                throw e
            }

            try {
                captureResponse(recording, call, pluginConfig)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                println("Axer: failed to capture response: $e")
            }
            call
        }
    }

@OptIn(ExperimentalTime::class)
private fun startRecording(
    builder: HttpRequestBuilder,
    config: AxerKtorPluginConfig,
): KtorRecording? {
    if (!AxerSettings.enableRequestMonitor.get()) return null

    val url = builder.url.build()
    val host = if (url.port != url.protocol.defaultPort) "${url.host}:${url.port}" else url.host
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
        requestBody = captureRequestBody(content, config.maxBodySize),
        sessionIdentifier = SessionManager.sessionId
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
    return KtorRecording(state, handle)
}

private fun captureRequestBody(content: OutgoingContent?, maxBodySize: Long): ByteArray? =
    when (content) {
        null, is OutgoingContent.NoContent, is OutgoingContent.ProtocolUpgrade -> null
        is OutgoingContent.ByteArrayContent -> content.bytes().let {
            if (it.size > maxBodySize) tooLarge(maxBodySize, it.size.toLong()) else it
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
) {
    val response = call.response
    val responseTime = Clock.System.now().toEpochMilliseconds()
    val headers = response.headers.entries()
        .associate { entry -> entry.key to entry.value.joinToString(", ") }
    val max = config.maxBodySize
    val contentLength = response.contentLength()

    val (body, bodyType) = when {
        // Not saved => streaming call: the body belongs to the caller's stream.
        !response.isSaved ->
            "(streaming response body is not captured)".encodeToByteArray() to BodyType.RAW_TEXT

        contentLength != null && contentLength > max ->
            tooLarge(max, contentLength) to BodyType.RAW_TEXT

        else -> {
            // Saved response: rawContent is a fresh in-memory channel on each access.
            val bytes = response.rawContent.readRemaining(max + 1).readByteArray()
            if (bytes.size > max) {
                "Body is too large, current max size is $max bytes".encodeToByteArray() to BodyType.RAW_TEXT
            } else {
                val contentType = try {
                    response.contentType()
                } catch (_: Exception) {
                    null // malformed Content-Type must not fail the host's call
                }
                bytes to if (bytes.isValidImage()) BodyType.IMAGE else contentType.toBodyType()
            }
        }
    }

    val finishedState = recording.transaction.updateToFinished(
        responseBody = body,
        responseTime = responseTime,
        responseHeaders = headers,
        responseStatus = response.status.value,
        bodyType = bodyType
    )
    val resp = finishedState.asResponse()
    if (!config.responseFilter.invoke(resp)) {
        RequestProcessor.discard(recording.handle)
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
            responseDefaultType = reducedResponse.bodyType
        )
    )
}

private fun MutableMap<String, String>.putIfMissing(name: String, value: String) {
    if (keys.none { it.equals(name, ignoreCase = true) }) put(name, value)
}

private fun tooLarge(max: Long, size: Long): ByteArray =
    "Body is too large, current max size is $max bytes but got $size bytes".encodeToByteArray()
