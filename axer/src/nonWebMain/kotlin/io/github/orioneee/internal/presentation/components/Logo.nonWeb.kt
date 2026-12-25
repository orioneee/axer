package io.github.orioneee.internal.presentation.components

import io.github.orioneee.Axer
import io.github.orioneee.internal.capture.PluginServers
import io.github.orioneee.internal.remote.server.getLocalIpAddress
import io.github.orioneee.runMcpServerIfNotRunning
import io.github.orioneee.stopMcpServerIfRunning
import io.github.orioneee.runServerIfNotRunning
import io.github.orioneee.stopServerIfRunning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob


val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal actual fun getServerIp(): String? = getLocalIpAddress()
internal actual fun startServerIfCan() = with(PluginServers.debugger) {
    Axer.runServerIfNotRunning(applicationScope, port, readOnly, sendInfoMessages = false)
}

internal actual fun stopServerIfCan() {
    Axer.stopServerIfRunning(sendInfoMessages = false)
}
internal actual fun mcpStatusFlow(): kotlinx.coroutines.flow.Flow<io.github.orioneee.internal.domain.other.AxerServerStatus> =
    io.github.orioneee.axerMcpStatus

internal actual fun startMcpIfCan() = with(PluginServers.mcp) {
    Axer.runMcpServerIfNotRunning(applicationScope, port, readOnly, sendInfoMessages = false)
}

internal actual fun stopMcpIfCan() = Axer.stopMcpServerIfRunning()
