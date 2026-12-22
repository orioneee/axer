@file:Suppress("EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")
@file:JvmName("RequestProcessorCommon")

package io.github.orioneee.internal.processors

import kotlin.jvm.JvmName

import io.github.orioneee.internal.domain.requests.data.Transaction
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.extentions.byteSize
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.room.dao.RequestDao
import io.github.orioneee.internal.room.emptyJournal
import io.github.orioneee.internal.storage.AxerSettings
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Handle of a request being recorded; resolves to its DB id (or null if recording failed). */
internal typealias RecordHandle = Deferred<Long?>

/**
 * Records HTTP transactions off the caller's thread.
 *
 * Every method returns immediately and never throws: all DB work runs on a
 * single serial background dispatcher (so "send" is always written before its
 * "finish"), failures are logged and swallowed, retention runs at most every
 * [RETENTION_INTERVAL_MS] and notifications are conflated to one update per
 * [NOTIFICATION_INTERVAL_MS].
 */
internal object RequestProcessor {
    private const val RETENTION_INTERVAL_MS = 30_000L
    private const val NOTIFICATION_INTERVAL_MS = 1_000L
    private const val MAX_ROWS = 50_000

    private val errorHandler = CoroutineExceptionHandler { _, e ->
        println("Axer: failed to record request: $e")
    }
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1) + errorHandler
    )
    private val notificationTrigger = Channel<Unit>(Channel.CONFLATED)

    // Only touched on the serial dispatcher.
    private var lastRetentionRun = 0L
    private var lastMapRetentionRun = 0L

    private val dao: RequestDao
        get() = IsolatedContext.koin.get()

    init {
        scope.launch(Dispatchers.IO) {
            for (unit in notificationTrigger) {
                try {
                    if (AxerSettings.isSendNotification.get()) {
                        updateNotification(dao.getFirstFiveNotReadedShort())
                    }
                } catch (e: Throwable) {
                    println("Axer: failed to update notification: $e")
                }
                delay(NOTIFICATION_INTERVAL_MS)
            }
        }
    }

    fun onSend(
        request: TransactionFull,
        maxAgeSeconds: Long,
        maxTotalSizeBytes: Long,
    ): RecordHandle = scope.async {
        try {
            try {
                applyRetentionIfDue(maxAgeSeconds, maxTotalSizeBytes, request.source != null)
            } catch (e: Exception) {
                println("Axer: failed to delete old requests: $e")
            }
            dao.upsert(request).also { if (request.source == null) notificationTrigger.trySend(Unit) }
        } catch (e: Throwable) {
            println("Axer: failed to record request: $e")
            null
        }
    }

    fun onFinished(handle: RecordHandle, request: TransactionFull, vararg bodies: HeldBody) =
        update(handle, request, bodies)

    fun onFailed(handle: RecordHandle, request: TransactionFull, vararg bodies: HeldBody) =
        update(handle, request, bodies)

    fun discard(handle: RecordHandle, vararg bodies: HeldBody) {
        bodies.forEach { it.release() }
        scope.launch {
            val id = handle.await() ?: return@launch
            dao.deleteById(id)
        }
    }

    private fun update(handle: RecordHandle, request: TransactionFull, bodies: Array<out HeldBody>) {
        scope.launch {
            try {
                val id = handle.await() ?: return@launch
                val withId = request.copy(id = id)
                dao.upsert(withId.copy(size = withId.byteSize(), isViewed = dao.isViewed(id) == true))
                if (request.source == null) notificationTrigger.trySend(Unit)
            } finally {
                bodies.forEach { it.release() }
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun applyRetentionIfDue(maxAgeSeconds: Long, maxTotalSizeBytes: Long, isMap: Boolean) {
        val now = Clock.System.now().toEpochMilliseconds()
        if (now - (if (isMap) lastMapRetentionRun else lastRetentionRun) < RETENTION_INTERVAL_MS) return
        if (isMap) lastMapRetentionRun = now else lastRetentionRun = now
        val removed = dao.deleteAllWhichOlderThan(maxAgeSeconds, isMap) +
                dao.trimToMaxSize(maxTotalSizeBytes, isMap) +
                dao.trimToMaxRows(MAX_ROWS)
        if (removed > 0) emptyJournal()
        if (isMap) return
        dao.deleteOrphanWebSocketRows()
        dao.closeWebSocketsOfOtherSessions(SessionManager.sessionId)
    }
}

internal expect suspend fun updateNotification(requests: List<Transaction>)
