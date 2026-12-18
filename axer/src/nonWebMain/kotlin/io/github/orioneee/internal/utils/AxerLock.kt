package io.github.orioneee.internal.utils

/** A reentrant lock: `synchronized` does not exist on iOS. */
internal expect class AxerLock() {
    fun lock()
    fun unlock()
}

internal inline fun <T> AxerLock.withLock(action: () -> T): T {
    lock()
    try {
        return action()
    } finally {
        unlock()
    }
}
