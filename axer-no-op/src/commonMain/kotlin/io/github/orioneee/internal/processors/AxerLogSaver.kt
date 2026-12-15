package io.github.orioneee.internal.processors

import io.github.aakira.napier.Antilog
import io.github.aakira.napier.LogLevel
import io.github.orioneee.internal.logger.PlatformLogger
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * No-op counterpart of Axer's Napier antilog, so `Napier.base(AxerLogSaver())` compiles in
 * release too. Lines go to the platform log only (like `Axer.d/e/...` in no-op); nothing is stored.
 */
open class AxerLogSaver() : Antilog() {

    fun saveLog(
        priority: LogLevel,
        tag: String?,
        throwable: Throwable?,
        message: String?,
        time: Long,
    ) {
    }

    @OptIn(ExperimentalTime::class)
    override fun performLog(
        priority: LogLevel,
        tag: String?,
        throwable: Throwable?,
        message: String?
    ) {
        PlatformLogger.performPlatformLog(
            priority = priority,
            tag = tag,
            throwable = throwable,
            message = message,
            time = Clock.System.now().toEpochMilliseconds()
        )
    }
}
