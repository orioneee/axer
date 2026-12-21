package io.github.orioneee.internal.presentation.components

import io.github.orioneee.internal.domain.other.AxerServerStatus
import kotlinx.coroutines.flow.Flow

internal expect fun mcpStatusFlow(): Flow<AxerServerStatus>
internal expect fun startMcpIfCan()
internal expect fun stopMcpIfCan()
