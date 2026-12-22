package io.github.orioneee.internal.processors

import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.room.dao.WebSocketDao
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Records one WebSocket, as the Ktor plugin or the OkHttp factory reports it. Every method
 * only queues an event: it never blocks and never throws, so it is safe on the socket's threads.
 */
@OptIn(ExperimentalTime::class)
internal class WebSocketRecorder internal constructor(
    internal val handle: RecordHandle,
    maxMessageSize: Long,
) {
    // maxBodySize may be Long.MAX_VALUE ("no limit"): a plain toInt() would make it -1.
    private val limit: Int = maxMessageSize.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    /** Set once the connection's row is gone (requests cleared): later events are dropped. */
    @Volatile
    internal var isDropped = false

    // The close frame the app sent, if it sent one first.
    @Volatile
    private var sentClose: Pair<Int?, String?>? = null

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private fun emit(event: WebSocketEvent) {
        if (!isDropped) WebSocketProcessor.enqueue(this, event)
    }

    fun onOpened() = emit(WebSocketEvent.Opened(now()))

    /**
     * Captures a message now, keeping at most the size limit, so the caller may [record] it
     * once it has really been sent (the frame's bytes may be reused after that).
     */
    fun capture(
        isOutgoing: Boolean,
        isBinary: Boolean,
        data: ByteArray,
        totalSize: Int = data.size,
        time: Long = now(),
    ): WebSocketEvent.Message {
        val keep = minOf(data.size, limit)
        val payload = if (isBinary) Base64.encode(data, 0, keep) else data.decodeToString(0, keep)
        return WebSocketEvent.Message(
            time, isOutgoing, isBinary, payload, totalSize.toLong(), isTruncated = keep < totalSize
        )
    }

    fun captureText(isOutgoing: Boolean, text: String, time: Long = now()): WebSocketEvent.Message {
        val size = text.encodeToByteArray().size.toLong()
        val cut = size > limit
        val payload = if (cut) text.take(limit) else text
        return WebSocketEvent.Message(time, isOutgoing, isBinary = false, payload, size, cut)
    }

    fun record(message: WebSocketEvent.Message) = emit(message)

    /**
     * The app sent a close frame. Whichever side sends one first closed the connection, and
     * its code and reason are the ones shown.
     */
    fun onCloseSent(code: Int?, reason: String?) {
        if (sentClose == null) sentClose = code to reason
    }

    /** The connection closed; [code] and [reason] are the peer's unless the app closed first. */
    fun onClosed(code: Int?, reason: String?) {
        val sent = sentClose
        emit(
            WebSocketEvent.Closed(
                time = now(),
                code = if (sent != null) sent.first ?: code else code,
                reason = (if (sent != null) sent.second else reason)?.takeIf { it.isNotBlank() },
                byClient = sent != null,
                failure = null,
            )
        )
    }

    fun onFailure(error: Throwable) =
        onFailure(listOfNotNull(error::class.simpleName, error.message).joinToString(": "))

    fun onFailure(description: String) = emit(
        WebSocketEvent.Closed(now(), code = null, reason = null, byClient = null, failure = description)
    )
}

internal sealed interface WebSocketEvent {
    class Opened(val time: Long) : WebSocketEvent
    class Message(
        val time: Long,
        val isOutgoing: Boolean,
        val isBinary: Boolean,
        val payload: String,
        val size: Long,
        val isTruncated: Boolean,
    ) : WebSocketEvent {
        fun withoutPayload() = Message(time, isOutgoing, isBinary, payload = "", size, isTruncated = true)
    }

    class Closed(
        val time: Long,
        val code: Int?,
        val reason: String?,
        val byClient: Boolean?,
        val failure: String?,
    ) : WebSocketEvent
}

/**
 * Writes WebSocket activity in batches (one per [FLUSH_INTERVAL_MS]), so a chatty socket costs
 * a few writes a second rather than one per message. Each connection keeps its last
 * [MAX_MESSAGES] messages and at most [MAX_BYTES] of stored payload.
 */
internal object WebSocketProcessor {
    private const val FLUSH_INTERVAL_MS = 300L
    private const val MAX_BATCH = 2_000
    private const val QUEUE_CAPACITY = 20_000
    private const val MAX_MESSAGES = 2_000
    private const val MAX_BYTES = 10L * 1024 * 1024

    private class Queued(val recorder: WebSocketRecorder, val event: WebSocketEvent, val body: HeldBody?)

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1) +
                CoroutineExceptionHandler { _, e -> println("Axer: WebSocket recording stopped: $e") }
    )

    // Past capacity events are dropped: a flood must not take the app's memory.
    private val queue = Channel<Queued>(QUEUE_CAPACITY)

    private val dao: WebSocketDao
        get() = IsolatedContext.koin.get()

    init {
        scope.launch {
            while (true) {
                val batch = mutableListOf(queue.receive())
                delay(FLUSH_INTERVAL_MS)
                while (batch.size < MAX_BATCH) {
                    batch += queue.tryReceive().getOrNull() ?: break
                }
                try {
                    write(batch)
                } catch (e: Throwable) {
                    println("Axer: failed to record WebSocket activity: $e")
                } finally {
                    batch.forEach { it.body?.release() }
                }
            }
        }
    }

    /** Starts recording the WebSocket whose handshake is the request behind [handle]. */
    fun start(handle: RecordHandle, maxMessageSize: Long): WebSocketRecorder =
        WebSocketRecorder(handle, maxMessageSize).also { it.onOpened() }

    internal fun enqueue(recorder: WebSocketRecorder, event: WebSocketEvent) {
        if (event !is WebSocketEvent.Message) {
            queue.trySend(Queued(recorder, event, body = null))
            return
        }
        val body = HeldBody()
        val kept = if (body.fits(event.payload.length.toLong())) event else event.withoutPayload()
        if (queue.trySend(Queued(recorder, kept, body)).isFailure) body.release()
    }

    private suspend fun write(batch: List<Queued>) {
        // groupBy keeps arrival order within each connection.
        for ((recorder, items) in batch.groupBy { it.recorder }) {
            if (recorder.isDropped) continue
            val id = recorder.handle.await()
            if (id == null || !writeConnection(id, items.map { it.event })) {
                recorder.isDropped = true
            }
        }
    }

    /** @return false when the connection's handshake is no longer stored. */
    private suspend fun writeConnection(id: Long, events: List<WebSocketEvent>): Boolean {
        val messages = mutableListOf<WebSocketMessage>()
        var sent = 0
        var received = 0
        var bytes = 0L
        var closed: WebSocketEvent.Closed? = null
        for (event in events) when (event) {
            is WebSocketEvent.Opened -> dao.insertConnection(
                WebSocketConnection(
                    transactionId = id,
                    openedTime = event.time,
                    lastActivityTime = event.time
                )
            )

            is WebSocketEvent.Message -> {
                messages += WebSocketMessage(
                    transactionId = id,
                    isOutgoing = event.isOutgoing,
                    time = event.time,
                    isBinary = event.isBinary,
                    payload = event.payload,
                    size = event.size,
                    isTruncated = event.isTruncated,
                )
                if (event.isOutgoing) sent++ else received++
                bytes += event.payload.length // as stored, the way trim() counts it
            }

            is WebSocketEvent.Closed -> if (closed == null) closed = event
        }

        if (messages.isNotEmpty()) {
            val updated = dao.addActivity(id, sent, received, bytes, messages.last().time)
            if (updated == 0) return false
            dao.insertMessages(messages)
            trim(id)
        }
        closed?.let {
            val updated = dao.markClosed(
                id = id,
                time = it.time,
                code = it.code,
                reason = it.reason,
                byClient = it.byClient,
                failure = it.failure,
            )
            // Closed is the last event: nothing more will come.
            if (updated == 0) return false
        }
        return true
    }

    private suspend fun trim(id: Long) {
        val connection = dao.getConnectionSync(id) ?: return
        if (connection.bytes <= MAX_BYTES && dao.countMessages(id) <= MAX_MESSAGES) return
        val sizes = dao.getMessageSizes(id)
        var keptBytes = 0L
        var keepFrom = sizes.size
        // Walk back from the newest message while both limits hold.
        while (keepFrom > 0) {
            val next = sizes[keepFrom - 1]
            if (sizes.size - keepFrom >= MAX_MESSAGES || keptBytes + next.size > MAX_BYTES) break
            keptBytes += next.size
            keepFrom--
        }
        if (keepFrom > 0) {
            dao.deleteMessagesUpTo(id, sizes[keepFrom - 1].id)
            dao.recomputeBytes(id)
        }
    }
}
