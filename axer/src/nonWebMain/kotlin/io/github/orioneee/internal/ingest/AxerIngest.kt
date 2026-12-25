package io.github.orioneee.internal.ingest

import io.github.aakira.napier.LogLevel
import io.github.orioneee.Axer
import io.github.orioneee.AxerKtorPluginConfig
import io.github.orioneee.AxerKeyValueStore
import io.github.orioneee.internal.domain.requests.data.RequestOrigin
import io.github.orioneee.internal.domain.requests.data.SavableErrorFull
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BODY_SKIPPED
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.extentions.hostAndPort
import io.github.orioneee.internal.extentions.isValidImage
import io.github.orioneee.internal.extentions.toBodyType
import io.github.orioneee.internal.mock.Mocks
import io.github.orioneee.internal.processors.AxerLogSaver
import io.github.orioneee.internal.processors.ExceptionProcessor
import io.github.orioneee.internal.processors.HeldBody
import io.github.orioneee.internal.processors.RecordHandle
import io.github.orioneee.internal.processors.RequestProcessor
import io.github.orioneee.internal.processors.SessionManager
import io.github.orioneee.internal.processors.WebSocketProcessor
import io.github.orioneee.internal.room.HostDatabases
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.internal.storage.kv.CustomKeyValueSource
import io.github.orioneee.internal.storage.kv.StorageMonitor
import io.github.orioneee.registerKeyValueStore
import io.github.orioneee.runMcpServerIfNotRunning
import io.github.orioneee.runServerIfNotRunning
import io.github.orioneee.stopMcpServerIfRunning
import io.github.orioneee.stopServerIfRunning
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
private const val MAP_RETENTION_SIZE_BYTES = 50L * 1024 * 1024

private fun now() = Clock.System.now().toEpochMilliseconds()

/** A body as an adapter saw it: [bytes] may be cut, [size] is the real length. */
class IngestedBody(val bytes: ByteArray?, val size: Long = bytes?.size?.toLong() ?: 0L) {
    internal fun toStored(maxSize: Long, held: HeldBody): ByteArray? = when {
        size > maxSize -> tooLarge(maxSize, size)
        bytes != null && !held.fits(bytes.size.toLong()) -> BODY_SKIPPED.encodeToByteArray()
        else -> bytes
    }
}

/**
 * Where adapters for non-Kotlin clients (the Swift package in :axer-ios, the Flutter plugin in
 * axer-flutter) hand over what they captured. Like the Ktor plugin, nothing here throws or blocks.
 */
object AxerIngest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionId: String get() = SessionManager.sessionId

    val isRecordingRequests: Boolean
        get() = runCatching { AxerSettings.enableRequestMonitor.get() }.getOrDefault(false)

    /** Whether [mock] may have something for this address; only [mock] looks at the body too. */
    fun mayMock(method: String, url: String): Boolean = parse(url)?.let { Mocks.mayApply(method, it) } ?: false

    /** Whether [mock] looks at the body of a request to this address. */
    fun mockReadsBody(method: String, url: String): Boolean {
        var isRead = false
        mock(method, url) {
            isRead = true
            null
        }
        return isRead
    }

    /** What the mock rules want done with a request. Null to leave it alone. */
    fun mock(method: String, url: String, body: () -> ByteArray?): IngestedMock? =
        parse(url)?.let { Mocks.plan(method, it, body) }?.let(::IngestedMock)

    private fun parse(url: String): Url? = runCatching { Url(url) }.getOrNull()

    /** Null when requests are not recorded or the URL can't be parsed. */
    fun startRequest(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: IngestedBody,
        maxBodySize: Long,
        mock: IngestedMock? = null,
        origin: RequestOrigin? = null,
        config: AxerKtorPluginConfig? = null,
    ): IngestedRequest? = start(
        method, url, headers, body, maxBodySize, mock, null, config?.retentionSizeInBytes ?: RETENTION_SIZE_BYTES, origin, config,
    )

    fun startMapRequest(
        source: String,
        method: String,
        url: String,
        headers: Map<String, String>,
        body: IngestedBody,
        maxBodySize: Long,
    ): IngestedRequest? = start(method, url, headers, body, maxBodySize, null, source, MAP_RETENTION_SIZE_BYTES)

    private fun start(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: IngestedBody,
        maxBodySize: Long,
        mock: IngestedMock?,
        source: String?,
        retentionSize: Long,
        origin: RequestOrigin? = null,
        config: AxerKtorPluginConfig? = null,
    ): IngestedRequest? {
        if (!isRecordingRequests) return null
        val requestHeld = HeldBody()
        return try {
            val parsed = Url(url)
            var transaction = TransactionFull(
                sendTime = now(),
                method = method,
                host = parsed.hostAndPort(),
                path = parsed.encodedPathAndQuery,
                scheme = parsed.protocol.name,
                requestHeaders = headers,
                requestBody = body.toStored(maxBodySize, requestHeld),
                sessionIdentifier = SessionManager.sessionId,
                mock = mock?.plan?.mark,
                source = source,
                origin = origin,
            )
            if (config != null) {
                val request = transaction.asRequest()
                if (!config.requestFilter(request)) {
                    requestHeld.release()
                    return null
                }
                val reduced = config.requestReducer(request)
                transaction = transaction.copy(
                    importantInRequest = config.requestImportantSelector(reduced),
                    requestHeaders = reduced.headers,
                    requestBody = reduced.body,
                    method = reduced.method,
                    host = reduced.host,
                    path = reduced.path,
                    sendTime = reduced.sendTime,
                )
            }
            val retentionPeriod = config?.retentionPeriodInSeconds ?: 12.hours.inWholeSeconds
            val handle = RequestProcessor.onSend(transaction, retentionPeriod, retentionSize)
            IngestedRequest(transaction, handle, maxBodySize, requestHeld, config)
        } catch (e: Throwable) {
            requestHeld.release()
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

    /** [level] is the index in verbose, debug, info, warning, error, assert. */
    fun levelAt(level: Int): LogLevel = LogLevel.entries.getOrElse(level) { LogLevel.DEBUG }

    /** Only records: for lines another logger has printed. */
    fun recordLog(level: Int, tag: String?, message: String, time: Long) =
        AxerLogSaver().saveLog(levelAt(level), tag, null, message, time)

    /** Shows a database that only the host can query. The same [name] again replaces it. */
    fun registerDatabase(name: String, database: IngestedDatabase) = HostDatabases.register(name, database)

    /** The host wrote to a database registered as [name]. */
    fun onDatabaseChanged(name: String) = HostDatabases.onChanged(name)

    /** Shows a key-value store the host keeps. It appears once [IngestedStore.update] gives its content. */
    fun registerStore(name: String, group: String, isEditable: Boolean, writer: IngestedStoreWriter): IngestedStore =
        IngestedStore(name, group, isEditable, writer).also { Axer.registerKeyValueStore(it) }

    fun removeStore(store: AxerKeyValueStore) = StorageMonitor.unregister(CustomKeyValueSource(store).id)

    fun startServer(port: Int, readOnly: Boolean) = Axer.runServerIfNotRunning(scope, port, readOnly)
    fun stopServer() = Axer.stopServerIfRunning()
    fun startMcpServer(port: Int, readOnly: Boolean) = Axer.runMcpServerIfNotRunning(scope, port, readOnly)
    fun stopMcpServer() = Axer.stopMcpServerIfRunning()
}

class IngestedRequest internal constructor(
    private var transaction: TransactionFull,
    private val handle: RecordHandle,
    private val maxBodySize: Long,
    private val requestHeld: HeldBody,
    private val config: AxerKtorPluginConfig? = null,
) {
    /** The planned mock could not be applied. Call before [finish]. */
    fun onMockProblem(problem: String) {
        transaction = transaction.withMockProblem(problem)
    }

    fun finish(status: Int, headers: Map<String, String>, body: IngestedBody, contentType: String?) {
        val responseHeld = HeldBody()
        var finished = finished(status, headers, body, contentType, responseHeld)
        if (config != null) {
            val response = finished.asResponse()
            if (!config.responseFilter(response)) {
                RequestProcessor.discard(handle, requestHeld, responseHeld)
                return
            }
            val reduced = config.responseReducer(response)
            finished = finished.copy(
                importantInResponse = config.responseImportantSelector(reduced),
                responseHeaders = reduced.headers,
                responseBody = reduced.body,
                responseStatus = reduced.status,
                responseTime = reduced.time,
                responseDefaultType = reduced.bodyType,
            )
        }
        RequestProcessor.onFinished(handle, finished, requestHeld, responseHeld)
    }

    private fun finished(
        status: Int,
        headers: Map<String, String>,
        body: IngestedBody,
        contentType: String?,
        held: HeldBody,
    ): TransactionFull {
        val bytes = body.toStored(maxBodySize, held) ?: ByteArray(0)
        val isCut = bytes !== body.bytes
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
        RequestProcessor.onFailed(handle, transaction.updateToError(SavableErrorFull(name, message, stackTrace), now()), requestHeld)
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

    /** For an adapter that cuts messages itself: [bytes] may be the start of a text of [totalSize] bytes. */
    fun onText(bytes: ByteArray, totalSize: Int, isOutgoing: Boolean) =
        recorder.record(recorder.capture(isOutgoing, isBinary = false, data = bytes, totalSize = totalSize))

    fun onBinary(bytes: ByteArray, totalSize: Int, isOutgoing: Boolean) =
        recorder.record(recorder.capture(isOutgoing, isBinary = true, data = bytes, totalSize = totalSize))

    fun onCloseSent(code: Int?, reason: String?) = recorder.onCloseSent(code, reason)
    fun onClosed(code: Int?, reason: String?) = recorder.onClosed(code, reason)
    fun onFailure(message: String) = recorder.onFailure(message)
}
