package io.github.orioneee.internal.presentation.components

internal actual fun getServerIp(): String? = null
internal actual fun startServerIfCan(){

}

internal actual fun stopServerIfCan() {
}
internal actual fun mcpStatusFlow(): kotlinx.coroutines.flow.Flow<io.github.orioneee.internal.domain.other.AxerServerStatus> =
    kotlinx.coroutines.flow.flowOf(io.github.orioneee.internal.domain.other.AxerServerStatus.NotSupported)

internal actual fun startMcpIfCan() {}

internal actual fun stopMcpIfCan() {}
