package io.github.orioneee.internal.remote.server

import io.ktor.server.cio.CIOApplicationEngine
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.InetAddress
import java.net.ServerSocket

internal actual fun getLocalIpAddress(): String? =
    runCatching { NetworkInterface.getNetworkInterfaces().toList() }.getOrDefault(emptyList())
        .flatMap { iface ->
            val isPhysical = runCatching { iface.isUp && !iface.isPointToPoint && !iface.isVirtual }.getOrDefault(false)
            iface.inetAddresses.toList()
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                .mapNotNull { address -> address.hostAddress?.let { InterfaceAddress(iface.name, it, isPhysical) } }
        }
        .pickLanAddress()

internal actual fun isPortInUse(port: Int): Boolean {
    return try {
        ServerSocket(port).close()
        ServerSocket(port, 1, InetAddress.getByName("127.0.0.1")).close()
        false // port is free
    } catch (e: Exception) {
        true // port is in use
    }
}

internal actual fun CIOApplicationEngine.Configuration.configureSockets() = Unit

internal actual suspend fun whileAppCanServe(serve: suspend () -> Unit) = serve()
