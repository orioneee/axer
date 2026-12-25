package io.github.orioneee.internal.capture

import io.github.orioneee.internal.presentation.components.applicationScope
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.startMcpServer
import io.github.orioneee.startServer

internal expect fun afterAppStart(block: () -> Unit)

object AxerServerCapture {
    @JvmStatic
    fun start(
        token: String,
        isServerEnabled: Boolean, serverPort: Int, isServerReadOnly: Boolean, serverMessages: Boolean,
        isMcpEnabled: Boolean, mcpPort: Int, isMcpReadOnly: Boolean, mcpMessages: Boolean,
    ) {
        try {
            applyToken(token)
            PluginServers.debugger = ServerOptions(serverPort, isServerReadOnly)
            PluginServers.mcp = ServerOptions(mcpPort, isMcpReadOnly)
            if (!isServerEnabled && !isMcpEnabled) return
            afterAppStart {
                if (isServerEnabled) {
                    startServer(applicationScope, serverPort, isServerReadOnly, serverMessages, isAuto = true)
                }
                if (isMcpEnabled) {
                    startMcpServer(applicationScope, mcpPort, isMcpReadOnly, mcpMessages, isAuto = true)
                }
            }
        } catch (e: Throwable) {
            println("Axer: failed to start the servers: $e")
        }
    }

    private fun applyToken(token: String) {
        val previous = AxerSettings.pluginAccessToken.get()
        if (token.isNotEmpty()) {
            AxerSettings.accessToken.set(token)
        } else if (previous.isNotEmpty() && AxerSettings.accessToken.get() == previous) {
            AxerSettings.accessToken.set("")
        }
        if (token != previous) AxerSettings.pluginAccessToken.set(token)
    }
}
