package io.github.orioneee.internal.processors

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
internal object SessionManager {
    val sessionId by lazy {
        Uuid.random().toString() + currentProcessId()?.let { ":$it" }.orEmpty()
    }

    fun isAlive(id: String, time: Long): Boolean {
        val pid = id.substringAfter(':', "").toLongOrNull() ?: return false
        return id == sessionId || pid != currentProcessId() && isProcessAlive(pid, time)
    }
}

internal expect fun currentProcessId(): Long?

internal expect fun isProcessAlive(pid: Long, time: Long): Boolean
