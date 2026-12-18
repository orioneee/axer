package io.github.orioneee

import io.github.orioneee.internal.remote.server.getLocalIpAddress

private val errorHandlerInstalled = java.util.concurrent.atomic.AtomicBoolean(false)

/** Idempotent: repeated calls (e.g. from `Activity.onCreate`) do not wrap the handler again. */
fun Axer.installErrorHandler() {
    if (!errorHandlerInstalled.compareAndSet(false, true)) return
    if (Thread.getDefaultUncaughtExceptionHandler() is AxerUncaughtExceptionHandler) return
    Thread.setDefaultUncaughtExceptionHandler(AxerUncaughtExceptionHandler())
}

internal actual fun installErrorHandler() {
    Axer.installErrorHandler()
}

fun Axer.getServerDetails(): String? {
    return getLocalIpAddress()
}