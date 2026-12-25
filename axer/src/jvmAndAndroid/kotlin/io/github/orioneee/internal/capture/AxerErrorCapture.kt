package io.github.orioneee.internal.capture

import io.github.orioneee.Axer
import io.github.orioneee.installErrorHandler

object AxerErrorCapture {
    @JvmStatic
    fun install() {
        try {
            Axer.installErrorHandler()
        } catch (e: Throwable) {
            println("Axer: failed to install the error handler: $e")
        }
    }
}
