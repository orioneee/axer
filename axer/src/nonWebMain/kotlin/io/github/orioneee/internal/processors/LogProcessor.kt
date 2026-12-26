package io.github.orioneee.internal.processors

import io.github.aakira.napier.LogLevel
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.logger.getPlatformStackTrace
import io.github.orioneee.internal.room.dao.LogsDAO
import io.github.orioneee.internal.room.emptyJournal
import io.github.orioneee.internal.storage.AxerSettings
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Persists log lines.
 *
 * Lines go to a bounded queue (oldest dropped under a log storm) and a single
 * consumer writes them in batches, so order is kept and the database sees one
 * transaction per batch. Retention (age + row count) runs periodically, not per
 * line. Nothing here may throw into the caller: logging must never crash the app.
 */
internal object LogProcessor {
    private const val QUEUE_CAPACITY = 5_000
    private const val BATCH_SIZE = 500
    private const val MAX_MESSAGE_LENGTH = 5_000
    private const val MAX_ROWS = 50_000
    private const val RETENTION_INTERVAL_MS = 60_000L

    private val logsDAO by lazy { IsolatedContext.koin.get<LogsDAO>() }
    private val queue = Channel<LogLine>(QUEUE_CAPACITY, BufferOverflow.DROP_OLDEST)
    private val writeMutex = Mutex()
    private var lastRetention = 0L

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
            println("Axer: log writer failed: ${e.getPlatformStackTrace()}")
        }
    )

    private val consumer by lazy {
        scope.launch {
            for (first in queue) {
                write(drainInto(mutableListOf(first)))
            }
        }
    }

    internal fun onLog(
        tag: String?,
        message: String?,
        level: LogLevel,
        throwable: Throwable?,
        time: Long
    ) {
        try {
            if (!AxerSettings.enableLogMonitor.get() || !AxerSettings.isRecordingLogs.get()) return
            val text = message.orEmpty() + (throwable?.let { "\n${it.getPlatformStackTrace()}" } ?: "")
            val line = LogLine(
                tag = tag,
                message = if (text.length > MAX_MESSAGE_LENGTH) {
                    text.take(MAX_MESSAGE_LENGTH) + "... (truncated)"
                } else {
                    text
                },
                level = level,
                time = time,
                sessionIdentifier = SessionManager.sessionId
            )
            consumer.start()
            queue.trySend(line)
        } catch (e: Throwable) {
            println("Axer: failed to record log: ${e.message}")
        }
    }

    /**
     * Writes what is still queued, synchronously (bounded by a timeout).
     * Called before a fatal crash is recorded so the last lines are not lost.
     */
    internal fun flushBlocking() {
        try {
            runBlocking {
                withTimeoutOrNull(1_000) { write(drainInto(mutableListOf())) }
            }
        } catch (_: Throwable) {
        }
    }

    private fun drainInto(batch: MutableList<LogLine>): List<LogLine> {
        while (batch.size < BATCH_SIZE) {
            batch += queue.tryReceive().getOrNull() ?: break
        }
        return batch
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun write(batch: List<LogLine>) {
        if (batch.isEmpty()) return
        writeMutex.withLock {
            try {
                logsDAO.insertAll(batch)
                val now = Clock.System.now().toEpochMilliseconds()
                if (now - lastRetention >= RETENTION_INTERVAL_MS) {
                    lastRetention = now
                    val removed = logsDAO.deleteAllWhichOlderThan() + logsDAO.keepLast(MAX_ROWS)
                    if (removed > 0) emptyJournal()
                }
            } catch (e: Exception) {
                println("Axer: failed to save logs: ${e.getPlatformStackTrace()}")
            }
        }
    }
}
