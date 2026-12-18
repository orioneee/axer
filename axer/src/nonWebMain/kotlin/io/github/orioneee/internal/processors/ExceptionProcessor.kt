package io.github.orioneee.internal.processors

import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.domain.requests.data.SavableErrorFull
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.logger.getSavableError
import io.github.orioneee.internal.room.dao.AxerExceptionDao
import io.github.orioneee.internal.storage.AxerSettings
import kotlinx.coroutines.runBlocking
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

internal class ExceptionProcessor() {
    private val dao: AxerExceptionDao by IsolatedContext.koin.inject()

    fun onException(
        exception: Throwable,
        isFatal: Boolean,
        onRecorded: () -> Unit = {}
    ) = record({ exception.getSavableError() }, isFatal, onRecorded = onRecorded)

    /** [time] and [sessionId] differ from the defaults for a crash reported on the next launch. */
    @OptIn(ExperimentalTime::class)
    fun record(
        error: () -> SavableErrorFull,
        isFatal: Boolean,
        time: Long = Clock.System.now().toEpochMilliseconds(),
        sessionId: String = SessionManager.sessionId,
        onRecorded: () -> Unit = {}
    ) {
        try {
            // The process is about to die: write the queued log lines first.
            if (isFatal) LogProcessor.flushBlocking()
            runBlocking {
                val record = AxerException(
                    time = time,
                    isFatal = isFatal,
                    error = error(),
                    sessionIdentifier = sessionId
                )
                dao.upsert(record)
                if (AxerSettings.isSendNotification.get()) {
                    notifyAboutException(record)
                }
            }
        } catch (e: Throwable) {
            println("Axer: failed to record exception: ${e.message}")
        } finally {
            onRecorded()
        }
    }
}

internal expect fun notifyAboutException(exception: AxerException)

