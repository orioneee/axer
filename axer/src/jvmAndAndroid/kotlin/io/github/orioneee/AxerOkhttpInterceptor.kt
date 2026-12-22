package io.github.orioneee

import io.github.orioneee.internal.domain.mock.MockMark
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BODY_SKIPPED
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.extentions.isValidImage
import io.github.orioneee.internal.extentions.toBodyType
import io.github.orioneee.internal.logger.getSavableError
import io.github.orioneee.internal.mock.MockPlan
import io.github.orioneee.internal.mock.Mocks
import io.github.orioneee.internal.mock.answer
import io.github.orioneee.internal.okhttp.OkHttpWebSocketLink
import io.github.orioneee.internal.processors.HeldBody
import io.github.orioneee.internal.processors.RecordHandle
import io.github.orioneee.internal.processors.RequestProcessor
import io.github.orioneee.internal.processors.SessionManager
import io.github.orioneee.internal.storage.AxerSettings
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Sink
import okio.Source
import okio.Timeout
import okio.buffer
import kotlin.time.Duration.Companion.hours
import java.util.concurrent.TimeUnit

class AxerOkhttpInterceptor private constructor(
    private val requestImportantSelector: (Request) -> List<String>,
    private val responseImportantSelector: (io.github.orioneee.Response) -> List<String>,
    private val requestFilter: (Request) -> Boolean,
    private val responseFilter: (io.github.orioneee.Response) -> Boolean,
    private val requestReducer: (Request) -> Request = { request -> request },
    private val responseReducer: (io.github.orioneee.Response) -> io.github.orioneee.Response,
    private val requestMaxAgeInSeconds: Long,
    private val retentionSizeInBytes: Long,
    private val maxBodySize: Long = 5_000_000 // ~5 MB
) : Interceptor {

    constructor() : this(
        requestImportantSelector = { emptyList() },
        responseImportantSelector = { emptyList() },
        requestFilter = { true },
        responseFilter = { true },
        requestReducer = { it },
        responseReducer = { it },
        requestMaxAgeInSeconds = 12.hours.inWholeSeconds, // 12 hour
        retentionSizeInBytes = 1024 * 1024 * 100, // 100 MB
        maxBodySize = 5_000_000 // ~5 MB
    )

    class Builder() {
        private var requestImportantSelector: (Request) -> List<String> = { emptyList() }
        private var responseImportantSelector: (io.github.orioneee.Response) -> List<String> =
            { emptyList() }
        private var requestFilter: (Request) -> Boolean = { true }
        private var requestReducer: (Request) -> Request = { it }
        private var responseFilter: (io.github.orioneee.Response) -> Boolean =
            { true }
        private var responseReducer: (io.github.orioneee.Response) -> io.github.orioneee.Response =
            { it }
        private var requestMaxAgeInSeconds: Long = 60 * 60 * 12 // 12 hour
        private var retentionSizeInBytes: Long = 1024 * 1024 * 100 // 100 MB
        private var maxBodySize: Long = 5_000_000 // ~5 MB

        fun setMaxBodySize(sizeInBytes: Long) = apply {
            this.maxBodySize = sizeInBytes
        }

        fun setRequestImportantSelector(selector: (Request) -> List<String>) = apply {
            this.requestImportantSelector = selector
        }


        fun setRequestReducer(reducer: (Request) -> Request) = apply {
            this.requestReducer = reducer
        }

        fun setResponseFilter(filter: (io.github.orioneee.Response) -> Boolean) =
            apply {
                this.responseFilter = filter
            }

        fun setResponseImportantSelector(selector: (io.github.orioneee.Response) -> List<String>) =
            apply {
                this.responseImportantSelector = selector
            }

        fun setRequestFilter(filter: (Request) -> Boolean) = apply {
            this.requestFilter = filter
        }


        fun setResponseReducer(reducer: (io.github.orioneee.Response) -> io.github.orioneee.Response) =
            apply {
                this.responseReducer = reducer
            }

        fun setRetentionTime(seconds: Long) = apply {
            this.requestMaxAgeInSeconds = seconds
        }

        fun setRetentionSize(sizeInBytes: Long) = apply {
            this.retentionSizeInBytes = sizeInBytes
        }

        fun build() = AxerOkhttpInterceptor(
            requestImportantSelector = requestImportantSelector,
            responseImportantSelector = responseImportantSelector,
            requestFilter = requestFilter,
            responseFilter = responseFilter,
            requestReducer = requestReducer,
            responseReducer = responseReducer,
            requestMaxAgeInSeconds = requestMaxAgeInSeconds,
            retentionSizeInBytes = retentionSizeInBytes,
            maxBodySize = maxBodySize,
        )
    }

    private class Recording(
        var transaction: TransactionFull,
        val handle: RecordHandle,
        /** Header names the app set itself, before reducers: anything else in the sent request was added by OkHttp. */
        val appHeaderNames: Set<String>,
        val requestHeld: HeldBody,
    )

    /**
     * Axer must never change or break the host's call, except as a mock rule asks (see [Mocks]):
     * every capture step is guarded, and only exceptions thrown by [Interceptor.Chain.proceed]
     * reach the caller (unchanged).
     */
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        // Rules see the request itself: recording may be filtered out, or reduced to hide secrets.
        val plan = planMock(request)
        val recording = try {
            startRecording(request, plan?.mark)
        } catch (e: Throwable) {
            println("Axer: failed to capture request: $e")
            null
        }
        if (recording == null && plan == null) return chain.proceed(request)

        val response = try {
            if (plan == null) {
                chain.proceed(request)
            } else {
                plan.answer(chain) { recording?.run { transaction = transaction.withMockProblem(it) } }
            }
        } catch (e: Throwable) {
            if (recording != null) try {
                RequestProcessor.onFailed(
                    recording.handle,
                    recording.transaction.updateToError(
                        e.getSavableError(),
                        System.currentTimeMillis()
                    ),
                    recording.requestHeld,
                )
            } catch (_: Throwable) {
                recording.requestHeld.release()
            }
            throw e
        }

        if (recording == null) return response
        return try {
            captureResponse(recording, response, System.currentTimeMillis())
        } catch (e: Throwable) {
            println("Axer: failed to capture response: $e")
            recording.requestHeld.release()
            response
        }
    }

    private fun planMock(request: okhttp3.Request): MockPlan? {
        if (request.header("Upgrade").equals("websocket", ignoreCase = true)) return null
        return Mocks.plan(request.method, request.url.scheme, request.url.hostAndPort(), request.url.pathAndQuery()) {
            request.body?.takeIf { !it.isOneShot() && !it.isDuplex() && it.contentLength() <= maxBodySize }
                ?.let(::copyOf)?.takeIf { it.total <= maxBodySize }?.captured?.readByteArray()
        }
    }

    private fun startRecording(request: okhttp3.Request, mock: MockMark?): Recording? {
        if (!AxerSettings.enableRequestMonitor.get()) return null
        val held = HeldBody()
        return try {
            startRecording(request, mock, held).also { if (it == null) held.release() }
        } catch (e: Throwable) {
            held.release()
            throw e
        }
    }

    private fun startRecording(request: okhttp3.Request, mock: MockMark?, held: HeldBody): Recording? {
        val webSocket = request.tag(OkHttpWebSocketLink::class.java)

        val url = request.url
        val headers = request.headers.toCaptured().toMutableMap()
        request.body?.contentType()?.let { type ->
            if (headers.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
                headers["Content-Type"] = type.toString()
            }
        }

        var transaction = TransactionFull(
            sendTime = System.currentTimeMillis(),
            method = request.method,
            host = url.hostAndPort(),
            path = url.pathAndQuery(),
            // OkHttp turns ws:// into http:// on the request; keep what the app opened.
            scheme = when {
                webSocket == null -> url.scheme
                url.isHttps -> "wss"
                else -> "ws"
            },
            requestHeaders = headers,
            requestBody = captureRequestBody(request.body, held),
            sessionIdentifier = SessionManager.sessionId,
            mock = mock,
        )

        val requestModel = transaction.asRequest()
        if (!requestFilter(requestModel)) return null
        // Selectors see the reduced request, so a reducer that masks a token
        // also keeps it out of "important" values.
        val reducedRequest = requestReducer(requestModel)
        transaction = transaction.copy(
            importantInRequest = requestImportantSelector(reducedRequest),
            requestHeaders = reducedRequest.headers,
            requestBody = reducedRequest.body,
            method = reducedRequest.method,
            host = reducedRequest.host,
            path = reducedRequest.path,
            sendTime = reducedRequest.sendTime
        )
        val handle = RequestProcessor.onSend(transaction, requestMaxAgeInSeconds, retentionSizeInBytes)
        webSocket?.onHandshakeRecorded(handle, maxBodySize)
        return Recording(transaction, handle, request.headers.names().mapTo(HashSet()) { it.lowercase() }, held)
    }

    /** Never consumes one-shot/duplex bodies and never holds more than [maxBodySize] bytes. */
    private fun captureRequestBody(body: RequestBody?, held: HeldBody): ByteArray? {
        body ?: return null
        if (body.isOneShot()) return "(one-shot request body is not captured)".encodeToByteArray()
        if (body.isDuplex()) return "(duplex request body is not captured)".encodeToByteArray()
        val length = body.contentLength()
        if (length > maxBodySize) return tooLarge(length)
        if (!held.fits(length)) return BODY_SKIPPED.encodeToByteArray()

        val sink = copyOf(body)
        return when {
            sink.total > maxBodySize -> tooLarge(sink.total)
            !held.fits(sink.total) -> BODY_SKIPPED.encodeToByteArray()
            else -> sink.captured.readByteArray()
        }
    }

    private fun copyOf(body: RequestBody): CappingSink =
        CappingSink(maxBodySize).also { sink -> sink.buffer().use { body.writeTo(it) } }

    private fun captureResponse(recording: Recording, response: Response, responseTime: Long): Response {
        val headers = response.headers.toCaptured()
        val addedByOkHttp = headersAddedByOkHttp(recording, response)
        val body = response.body
        val contentType = body.contentType()
        val contentLength = body.contentLength()

        val held = HeldBody()

        fun finish(bytes: ByteArray?, totalBytes: Long, failure: Throwable? = null) {
            try {
                val stored = when {
                    totalBytes > maxBodySize -> tooLarge(totalBytes)
                    else -> bytes ?: BODY_SKIPPED.encodeToByteArray()
                }
                val type = when {
                    totalBytes > maxBodySize || bytes == null -> BodyType.RAW_TEXT
                    bytes.isValidImage() -> BodyType.IMAGE
                    else -> contentType.toBodyType()
                }
                finishRecording(recording, response.code, responseTime, headers, stored, type, addedByOkHttp, failure, held)
            } catch (e: Throwable) {
                recording.requestHeld.release()
                held.release()
                println("Axer: failed to record response: $e")
            }
        }

        val hasNoBody = response.request.method == "HEAD" ||
                response.code == 204 || response.code == 304 || response.code in 100..199 ||
                contentLength == 0L
        if (hasNoBody) {
            finish(ByteArray(0), 0)
            return response
        }
        if (contentLength > maxBodySize) {
            finish(ByteArray(0), contentLength)
            return response
        }

        // Tee the body as the app reads it: no extra buffering, streaming
        // (SSE, @Streaming downloads) keeps working, recorded on EOF/close.
        val tee = TeeSource(body.source(), maxBodySize, contentLength, held, ::finish)
        return response.newBuilder()
            .body(TeeResponseBody(contentType, contentLength, tee))
            .build()
    }

    private fun finishRecording(
        recording: Recording,
        status: Int,
        responseTime: Long,
        headers: Map<String, String>,
        body: ByteArray,
        bodyType: BodyType,
        addedRequestHeaders: Map<String, String>,
        failure: Throwable?,
        held: HeldBody,
    ) {
        val sent = recording.transaction.let { it.copy(requestHeaders = it.requestHeaders + addedRequestHeaders) }
        val finished = sent.updateToFinished(
            responseBody = body,
            responseTime = responseTime,
            responseHeaders = headers,
            responseStatus = status,
            bodyType = bodyType,
        )
        val responseModel = finished.asResponse()
        if (!responseFilter(responseModel)) {
            RequestProcessor.discard(recording.handle, recording.requestHeld, held)
            return
        }
        val reducedResponse = responseReducer(responseModel)
        RequestProcessor.onFinished(
            recording.handle,
            finished.copy(
                importantInResponse = responseImportantSelector(reducedResponse),
                responseHeaders = reducedResponse.headers,
                responseBody = reducedResponse.body,
                responseStatus = reducedResponse.status,
                responseTime = reducedResponse.time,
                responseDefaultType = reducedResponse.bodyType,
                error = failure?.getSavableError(),
            ),
            recording.requestHeld,
            held,
        )
    }

    /**
     * An application interceptor runs before OkHttp adds Host, User-Agent, Accept-Encoding and cookies.
     * The network request has them: record those too, through the same request reducer.
     */
    private fun headersAddedByOkHttp(recording: Recording, response: Response): Map<String, String> {
        val sent = response.networkResponse?.request?.headers?.toCaptured() ?: return emptyMap()
        val added = sent.filterKeys { it.lowercase() !in recording.appHeaderNames }
        if (added.isEmpty()) return emptyMap()
        return runCatching { requestReducer(recording.transaction.asRequest().copy(headers = added)).headers }
            .getOrDefault(emptyMap())
    }

    private fun tooLarge(size: Long): ByteArray = tooLarge(maxBodySize, size)
}

private fun HttpUrl.hostAndPort() = if (port != HttpUrl.defaultPort(scheme)) "$host:$port" else host

private fun HttpUrl.pathAndQuery() = encodedPath + (encodedQuery?.let { "?$it" } ?: "")

/** Header map that keeps the original name casing (unlike [Headers.toMultimap]). */
private fun Headers.toCaptured(): Map<String, String> =
    names().associateWith { values(it).joinToString(", ") }

/** Keeps the first [limit] bytes written to it and only counts the rest. */
private class CappingSink(private val limit: Long) : Sink {
    val captured = Buffer()
    var total = 0L
        private set

    override fun write(source: Buffer, byteCount: Long) {
        val keep = minOf(byteCount, (limit - captured.size).coerceAtLeast(0))
        if (keep > 0) source.read(captured, keep)
        source.skip(byteCount - keep)
        total += byteCount
    }

    override fun flush() = Unit
    override fun timeout(): Timeout = Timeout.NONE
    override fun close() = Unit
}

/** Copies up to [limit] bytes of what the app reads and reports once on completion or close. */
private class TeeSource(
    upstream: Source,
    private val limit: Long,
    private val expectedLength: Long,
    private val held: HeldBody,
    private val onDone: (captured: ByteArray?, totalBytes: Long, failure: Throwable?) -> Unit,
) : ForwardingSource(upstream) {
    private val copy = Buffer()
    private var total = 0L
    private var done = false
    private var isDropped = false

    override fun read(sink: Buffer, byteCount: Long): Long {
        val read = try {
            super.read(sink, byteCount)
        } catch (e: Throwable) {
            finish(e)
            throw e
        }
        if (read == -1L) {
            finish()
            return -1L
        }
        if (done) return read
        keep(sink, read)
        // A caller reading exactly Content-Length may never request EOF.
        if (total == expectedLength) finish()
        return read
    }

    override fun close() {
        // The app closed a small, known-length body without reading it (e.g. a
        // Unit/Void response): read the remainder so the record is complete.
        // OkHttp discards it anyway before reusing the connection.
        if (!done && expectedLength in 1..limit && total < expectedLength) drain()
        finish()
        super.close()
    }

    private fun drain() {
        val timeout = timeout()
        val deadline = if (timeout.hasDeadline()) timeout.deadlineNanoTime() else null
        val limitedTo = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(DRAIN_TIMEOUT_MS)
        timeout.deadlineNanoTime(if (deadline == null) limitedTo else minOf(deadline, limitedTo))
        try {
            val scratch = Buffer()
            while (total < expectedLength) {
                val read = delegate.read(scratch, 8_192)
                if (read == -1L) break
                keep(scratch, read)
                scratch.clear()
            }
        } catch (_: Exception) {
        } finally {
            if (deadline == null) timeout.clearDeadline() else timeout.deadlineNanoTime(deadline)
        }
    }

    private fun finish(failure: Throwable? = null) {
        if (done) return
        done = true
        val captured = if (isDropped) null else try {
            copy.readByteArray()
        } catch (_: Throwable) {
            drop()
            null
        }
        onDone(captured, total, failure)
    }

    private fun keep(source: Buffer, count: Long) {
        total += count
        if (isDropped) return
        try {
            val expected = expectedLength.takeIf { it <= limit } ?: 0
            if (total > limit || !held.fits(total, expected)) {
                drop()
            } else {
                source.copyTo(copy, source.size - count, count)
            }
        } catch (_: Throwable) {
            drop()
        }
    }

    private fun drop() {
        isDropped = true
        copy.clear()
        held.release()
    }

    private companion object {
        const val DRAIN_TIMEOUT_MS = 100L
    }
}

private class TeeResponseBody(
    private val contentType: MediaType?,
    private val contentLength: Long,
    source: Source,
) : ResponseBody() {
    private val buffered: BufferedSource = source.buffer()
    override fun contentType(): MediaType? = contentType
    override fun contentLength(): Long = contentLength
    override fun source(): BufferedSource = buffered
}
