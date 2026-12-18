package io.github.orioneee.internal.remote.server

import io.ktor.server.cio.CIOApplicationEngine

/** VPN tunnels, cellular, containers and VMs: their addresses are not reachable from the local network. */
private val unreachableInterfacePrefixes = listOf(
    "utun", "tun", "tap", "ppp", "ipsec", "wg", "tailscale", "zt", "docker", "br-", "veth",
    "vboxnet", "vmnet", "virbr", "bridge", "llw", "awdl", "anpi", "dummy", "pdp_ip",
)

/** An IPv4 address of this device. [isPhysical] is false for interfaces known to be down or virtual. */
internal class InterfaceAddress(val interfaceName: String, val ip: String, val isPhysical: Boolean)

/** 10/8, 172.16/12 and 192.168/16. */
private fun isSiteLocal(ip: String): Boolean {
    val parts = ip.split('.').mapNotNull { it.toIntOrNull() }
    if (parts.size != 4) return false
    return parts[0] == 10 || (parts[0] == 172 && parts[1] in 16..31) || (parts[0] == 192 && parts[1] == 168)
}

/** Prefers the Wi-Fi or Ethernet interface: VPN tunnels and virtual adapters come first on some machines. */
internal fun List<InterfaceAddress>.pickLanAddress(): String? {
    val physical = filter { address ->
        address.isPhysical && unreachableInterfacePrefixes.none { address.interfaceName.startsWith(it) }
    }
    val best = physical.firstOrNull { isSiteLocal(it.ip) } ?: physical.firstOrNull() ?: firstOrNull()
    return best?.ip
}

/** The address other machines on the LAN reach this device at. */
internal expect fun getLocalIpAddress(): String?

internal expect fun isPortInUse(port: Int): Boolean

internal expect fun CIOApplicationEngine.Configuration.configureSockets()

/**
 * Runs [serve] for as long as the platform lets the app keep a listening socket. iOS takes it away
 * in the background, so there [serve] is cancelled and started again when the app comes back.
 */
internal expect suspend fun whileAppCanServe(serve: suspend () -> Unit)
