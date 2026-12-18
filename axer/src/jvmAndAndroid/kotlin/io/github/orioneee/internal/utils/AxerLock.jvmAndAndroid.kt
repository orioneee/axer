package io.github.orioneee.internal.utils

import java.util.concurrent.locks.ReentrantLock

internal actual class AxerLock {
    private val lock = ReentrantLock()
    actual fun lock() = lock.lock()
    actual fun unlock() = lock.unlock()
}
