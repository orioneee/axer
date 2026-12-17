package io.github.orioneee.internal.presentation.components

import io.github.orioneee.internal.domain.other.AxerServerStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// The browser shows a remote device: there is no local server or MCP to run.
internal actual fun getServerIp(): String? = null
internal actual fun startServerIfCan() = Unit
internal actual fun stopServerIfCan() = Unit

internal actual fun mcpStatusFlow(): Flow<AxerServerStatus> = flowOf(AxerServerStatus.NotSupported)
internal actual fun startMcpIfCan() = Unit
internal actual fun stopMcpIfCan() = Unit
