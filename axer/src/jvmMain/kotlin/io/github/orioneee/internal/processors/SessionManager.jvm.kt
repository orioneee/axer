package io.github.orioneee.internal.processors

import kotlin.jvm.optionals.getOrNull

internal actual fun currentProcessId(): Long? = ProcessHandle.current().pid()

internal actual fun isProcessAlive(pid: Long, time: Long): Boolean {
    val process = ProcessHandle.of(pid).getOrNull()?.takeIf { it.isAlive } ?: return false
    val started = process.info().startInstant().getOrNull() ?: return true
    return started.toEpochMilli() <= time
}
