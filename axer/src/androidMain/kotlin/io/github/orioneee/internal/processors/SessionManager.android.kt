package io.github.orioneee.internal.processors

import android.os.Process
import android.system.ErrnoException
import android.system.Os

internal actual fun currentProcessId(): Long? = Process.myPid().toLong()

internal actual fun isProcessAlive(pid: Long, time: Long): Boolean = try {
    Os.kill(pid.toInt(), 0)
    true
} catch (_: ErrnoException) {
    false
}
