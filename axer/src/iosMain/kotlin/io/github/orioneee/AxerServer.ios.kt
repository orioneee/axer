package io.github.orioneee

import androidx.compose.material3.SnackbarDuration
import io.github.orioneee.internal.remote.server.getLocalIpAddress
import io.github.orioneee.internal.snackbarProcessor.SnackBarController

/** The address of this device on the local network. */
fun Axer.getServerDetails(): String? = getLocalIpAddress()

internal actual fun serverNotify(message: String, duration: SnackbarDuration) {
    println("Axer: $message")
    SnackBarController.showSnackBar(message, duration)
}

internal actual suspend fun sendNotificationAboutRunningServer(ip: String, port: Int, isRunning: Boolean) = Unit
