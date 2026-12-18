package io.github.orioneee

import io.github.orioneee.internal.presentation.axerViewController
import io.github.orioneee.internal.utils.topViewController
import platform.Foundation.NSThread
import platform.UIKit.UIViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.concurrent.Volatile
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference

internal actual fun openAxer() {
    if (NSThread.isMainThread) presentAxer() else dispatch_async(dispatch_get_main_queue()) { presentAxer() }
}

@OptIn(ExperimentalNativeApi::class)
private var shownController: WeakReference<UIViewController>? = null

@OptIn(ExperimentalNativeApi::class)
private fun presentAxer() {
    if (shownController?.get()?.presentingViewController != null) return
    val top = topViewController() ?: run {
        println("Axer: the app has no window yet, the UI can't be opened")
        return
    }
    val controller = axerViewController()
    shownController = WeakReference(controller)
    top.presentViewController(controller, animated = true, completion = null)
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