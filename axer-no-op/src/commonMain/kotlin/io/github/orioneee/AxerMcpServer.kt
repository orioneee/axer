package io.github.orioneee

import kotlinx.coroutines.CoroutineScope

/**
 * @suppress
 */
const val AXER_MCP_PORT = 53215

fun Axer.runMcpServerIfNotRunning(
    scope: CoroutineScope,
    port: Int = AXER_MCP_PORT,
    readOnly: Boolean = false,
    sendInfoMessages: Boolean = true,
) {
}

fun Axer.stopMcpServerIfRunning() {
}
