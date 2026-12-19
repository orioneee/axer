package io.github.orioneee.internal.ingest

import io.github.orioneee.internal.domain.requests.data.SavableErrorFull
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.extentions.hostAndPort
import io.github.orioneee.internal.extentions.isValidImage
import io.github.orioneee.internal.extentions.toBodyType
import io.github.orioneee.internal.mock.MockPlan
import io.github.orioneee.internal.processors.ExceptionProcessor
import io.github.orioneee.internal.processors.RecordHandle
import io.github.orioneee.internal.processors.RequestProcessor
import io.github.orioneee.internal.processors.SessionManager
import io.github.orioneee.internal.processors.WebSocketProcessor
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.tooLarge
import io.ktor.http.ContentType
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

private const val RETENTION_SIZE_BYTES = 100L * 1024 * 1024

private fun now() = Clock.System.now().toEpochMilliseconds()

/** A body as an adapter saw it: [bytes] may be cut, [size] is the real length. */
class IngestedBody(val bytes: ByteArray?, val size: Long = bytes?.size?.toLong() ?: 0L) {
    internal fun toStored(maxSize: Long): ByteArray? = if (size > maxSize) tooLarge(maxSize, size) else bytes
}

/**
 * Where adapters for non-Kotlin clients (the Swift package in :axer-ios) hand over what they
 * captured. Like the Ktor plugin, nothing here throws or blocks.
 */
object AxerIngest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionId: String get() = SessionManager.sessionId

    val isRecordingRequests: Boolean
        get() = runCatching { AxerSettings.enableRequestMonitor.get() }.getOrDefault(false)

    /** Null when requests are not recorded or the URL can't be parsed. */
    fun startRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: IngestedBody,
        maxBodySize: Long,
        mock: MockPlan? = null,
    ): IngestedRequest? {
        if (!isRecordingRequests) return null
        return try {
            val parsed = Url(url)
            val transaction = TransactionFull(
                sendTime = now(),
                method = method,
                host = parsed.hostAndPort(),
                path = parsed.encodedPathAndQuery,
                scheme = parsed.protocol.name,
                requestHeaders = headers,
                requestBody = body.toStored(maxBodySize),
                sessionIdentifier = SessionManager.sessionId,
                mock = mock?.mark,
            )
            val handle = RequestProcessor.onSend(transaction, 12.hours.inWholeSeconds, RETENTION_SIZE_BYTES)
            IngestedRequest(transaction, handle, maxBodySize)
        } catch (e: Throwable) {
            println("Axer: failed to capture request: $e")
            null
        }
    }

    fun recordError(name: String, message: String, stackTrace: String, isFatal: Boolean) =
        recordError(name, message, stackTrace, isFatal, now(), sessionId)

    /** For a crash found on the next launch: [time] and [sessionId] are those of the run that crashed. */
    fun recordError(
        name: String,
        message: String,
        stackTrace: String,
        isFatal: Boolean,
        time: Long,
        sessionId: String,
    ) {
        scope.launch {
            ExceptionProcessor().record({ SavableErrorFull(name, message, stackTrace) }, isFatal, time, sessionId)
        }
    }
}

class IngestedRequest internal constructor(
    private var transaction: TransactionFull,
    private val handle: RecordHandle,
    private val maxBodySize: Long,
) {
    /** The planned mock could not be applied. Call before [finish]. */
    fun onMockProblem(problem: String) {
        transaction = transaction.withMockProblem(problem)
    }

    fun finish(status: Int, headers: Map<String, String>, body: IngestedBody, contentType: String?) {
        RequestProcessor.onFinished(handle, finished(status, headers, body, contentType))
    }

    private fun finished(status: Int, headers: Map<String, String>, body: IngestedBody, contentType: String?): TransactionFull {
        val isCut = body.size > maxBodySize
        val bytes = body.toStored(maxBodySize) ?: ByteArray(0)
        return transaction.updateToFinished(
            responseBody = bytes,
            responseTime = now(),
            responseHeaders = headers,
            responseStatus = status,
            bodyType = when {
                isCut || bytes.isEmpty() -> BodyType.RAW_TEXT
                bytes.isValidImage() -> BodyType.IMAGE
                else -> contentType?.let { runCatching { ContentType.parse(it) }.getOrNull() }.toBodyType()
            },
        )
    }

    fun fail(name: String, message: String, stackTrace: String) {
        RequestProcessor.onFailed(handle, transaction.updateToError(SavableErrorFull(name, message, stackTrace), now()))
    }

    /** The handshake succeeded: records it and returns where the connection's messages go. */
    fun openWebSocket(headers: Map<String, String>): IngestedWebSocket {
        finish(101, headers, IngestedBody(null), null)
        return IngestedWebSocket(WebSocketProcessor.start(handle, maxBodySize))
    }
}

class IngestedWebSocket internal constructor(
    private val recorder: io.github.orioneee.internal.processors.WebSocketRecorder,
) {
    fun onText(text: String, isOutgoing: Boolean) = recorder.record(recorder.captureText(isOutgoing, text))

    fun onBinary(bytes: ByteArray, totalSize: Int, isOutgoing: Boolean) =
        recorder.record(recorder.capture(isOutgoing, isBinary = true, data = bytes, totalSize = totalSize))

    fun onCloseSent(code: Int?, reason: String?) = recorder.onCloseSent(code, reason)
    fun onClosed(code: Int?, reason: String?) = recorder.onClosed(code, reason)
    fun onFailure(message: String) = recorder.onFailure(message)
}
