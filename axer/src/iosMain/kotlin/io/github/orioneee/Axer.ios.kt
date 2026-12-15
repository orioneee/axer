package io.github.orioneee

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIApplication
import kotlin.concurrent.Volatile
import kotlin.experimental.ExperimentalNativeApi

internal actual fun openAxer() {
    val topController =
        UIApplication.sharedApplication.keyWindow?.rootViewController
            ?: throw IllegalStateException("No root view controller found")

    topController.presentViewController(
        ComposeUIViewController {
            Scaffold {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = it.calculateTopPadding())
                ) {
                    AxerUIEntryPoint().Screen()
                }
            }
        },
        animated = true,
        completion = null
    )
}

@Volatile
private var errorHandlerInstalled = false

/** Idempotent: repeated calls do not wrap the hook again. */
@OptIn(ExperimentalNativeApi::class)
fun Axer.installErrorHandler() {
    if (errorHandlerInstalled) return
    errorHandlerInstalled = true
    val current = getUnhandledExceptionHook()
    setUnhandledExceptionHook { exception ->
        try {
            recordAsFatal(exception)
        } catch (_: Throwable) {
            // Recording must never prevent the previous hook / termination.
        } finally {
            if (current != null) {
                current.invoke(exception)
            } else {
                terminateWithUnhandledException(exception)
            }
        }
    }
}

internal actual fun installErrorHandler() {
    Axer.installErrorHandler()
}