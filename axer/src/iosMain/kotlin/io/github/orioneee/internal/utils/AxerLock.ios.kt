package io.github.orioneee.internal.utils

import platform.Foundation.NSRecursiveLock

internal actual class AxerLock {
    private val lock = NSRecursiveLock()
    actual fun lock() = lock.lock()
    actual fun unlock() = lock.unlock()
}
