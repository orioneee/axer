package sample.app

import io.github.orioneee.Axer
import io.github.orioneee.getServerDetails
import io.github.orioneee.runMcpServerIfNotRunning
import io.github.orioneee.runServerIfNotRunning
import io.github.orioneee.stopMcpServerIfRunning
import io.github.orioneee.stopServerIfRunning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

actual fun getAxerServerIp() = Axer.getServerDetails()
actual fun stopServerIfCan() {
    Axer.stopServerIfRunning()
}

actual fun runServerIfCan(): Boolean {
    Axer.runServerIfNotRunning(CoroutineScope(Dispatchers.IO))
    return true
}

// MCP for AI agents, on its own port (AXER_MCP_PORT = 53215), next to the remote-debugger server.
actual fun runMcpIfCan() {
    Axer.runMcpServerIfNotRunning(CoroutineScope(Dispatchers.IO))
}

actual fun stopMcpIfCan() {
    Axer.stopMcpServerIfRunning()
}
