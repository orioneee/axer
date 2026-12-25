package io.github.orioneee.internal.capture

import io.github.orioneee.AXER_MCP_PORT
import io.github.orioneee.AXER_SERVER_PORT

internal class ServerOptions(val port: Int, val readOnly: Boolean = false)

internal object PluginServers {
    var debugger = ServerOptions(AXER_SERVER_PORT)
    var mcp = ServerOptions(AXER_MCP_PORT)
}
