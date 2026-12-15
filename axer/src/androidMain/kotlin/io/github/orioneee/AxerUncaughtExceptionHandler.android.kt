package io.github.orioneee

import android.util.Log
import io.github.orioneee.internal.logger.getPlatformStackTrace
import kotlin.system.exitProcess

internal actual fun logAboutException(exception: Throwable) {
    Log.e(
        "AndroidRuntime",
        exception.getPlatformStackTrace(),
    )
    android.os.Process.killProcess(android.os.Process.myPid())
    exitProcess(10)
}