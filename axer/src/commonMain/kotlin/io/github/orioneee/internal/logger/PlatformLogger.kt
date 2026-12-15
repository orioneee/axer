package io.github.orioneee.internal.logger

import io.github.aakira.napier.LogLevel
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

internal expect object PlatformLogger {
    suspend fun log(
        priority: LogLevel,
        tag: String?,
        throwable: Throwable?,
        message: String?,
        time: Long,
    )
}
// One serial queue: lines keep their order and a failing platform log never
// reaches the caller (no new scope per line, no unhandled exceptions).
private val platformLogScope = CoroutineScope(
    SupervisorJob() + Dispatchers.IO.limitedParallelism(1) + CoroutineExceptionHandler { _, _ -> }
)

internal fun PlatformLogger.performPlatformLog(
    priority: LogLevel,
    tag: String?,
    throwable: Throwable?,
    message: String?,
    time: Long,
) {
    platformLogScope.launch {
        PlatformLogger.log(priority, tag, throwable, message, time)
    }
}
