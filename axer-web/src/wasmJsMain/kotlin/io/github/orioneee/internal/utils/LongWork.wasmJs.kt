package io.github.orioneee.internal.utils

import kotlinx.browser.window
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private const val SLICE_MS = 12

private var sliceEnd = 0.0

private fun afterUi(block: () -> Unit): Unit = js(
    """{
    const channel = new MessageChannel();
    channel.port1.onmessage = () => { channel.port1.close(); block(); };
    channel.port2.postMessage(0);
}"""
)

internal actual suspend fun pauseForUi() {
    currentCoroutineContext().ensureActive()
    if (window.performance.now() < sliceEnd) return
    suspendCancellableCoroutine { continuation -> afterUi { continuation.resume(Unit) } }
    sliceEnd = window.performance.now() + SLICE_MS
}

internal actual suspend fun ByteArray.decodeText(): String {
    if (size <= TEXT_STEP) return decodeToString()
    val text = StringBuilder(size)
    var from = 0
    while (from < size) {
        pauseForUi()
        val to = textEnd(from)
        text.append(decodeToString(from, to))
        from = to
    }
    return text.toString()
}
