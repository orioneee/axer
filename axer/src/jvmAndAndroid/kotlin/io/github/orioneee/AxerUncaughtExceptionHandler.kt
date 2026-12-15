package io.github.orioneee

import java.lang.Thread.UncaughtExceptionHandler

open class AxerUncaughtExceptionHandler : UncaughtExceptionHandler {
    private val defaultHandler: UncaughtExceptionHandler? = Thread.getDefaultUncaughtExceptionHandler()

    override fun uncaughtException(p0: Thread, p1: Throwable) {
        try {
            Axer.recordAsFatal(p1)
        } catch (_: Throwable) {
            // Recording must never prevent the previous handler (crash reporter,
            // the platform's kill handler) from running.
        } finally {
            if (defaultHandler == null) {
                logAboutException(p1)
            } else {
                defaultHandler.uncaughtException(p0, p1)
            }
        }
    }
}

/** Called when there was no previous handler: behave like the platform default. */
internal expect fun logAboutException(exception: Throwable)
