package io.github.orioneee.internal.remote.server

import io.ktor.server.cio.CIOApplicationEngine
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.cinterop.IntVar
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import platform.Foundation.NSNotificationCenter
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.darwin.freeifaddrs
import platform.darwin.getifaddrs
import platform.darwin.ifaddrs
import platform.posix.AF_INET
import platform.posix.IFF_LOOPBACK
import platform.posix.IFF_POINTOPOINT
import platform.posix.IFF_UP
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_REUSEADDR
import platform.posix.bind
import platform.posix.close
import platform.posix.connect
import platform.posix.setsockopt
import platform.posix.sockaddr_in
import platform.posix.socket

@OptIn(ExperimentalForeignApi::class)
internal actual fun getLocalIpAddress(): String? = memScoped {
    val list = alloc<CPointerVar<ifaddrs>>()
    if (getifaddrs(list.ptr) != 0) return null
    val addresses = mutableListOf<InterfaceAddress>()
    var next: CPointer<ifaddrs>? = list.value
    while (next != null) {
        val iface = next.pointed
        next = iface.ifa_next
        val address = iface.ifa_addr ?: continue
        val flags = iface.ifa_flags.toInt()
        if (address.pointed.sa_family.toInt() != AF_INET || flags and IFF_LOOPBACK != 0) continue
        // Network byte order: the first octet is the lowest byte.
        val raw = address.reinterpret<sockaddr_in>().pointed.sin_addr.s_addr
        val ip = (0..3).joinToString(".") { ((raw shr (8 * it)) and 0xFFu).toString() }
        if (ip.startsWith("169.254.")) continue
        addresses += InterfaceAddress(
            interfaceName = iface.ifa_name?.toKString().orEmpty(),
            ip = ip,
            isPhysical = flags and IFF_UP != 0 && flags and IFF_POINTOPOINT == 0,
        )
    }
    freeifaddrs(list.value)
    addresses.pickLanAddress()
}

/** The simulator shares the Mac's ports, so something outside this app may hold one. */
@OptIn(ExperimentalForeignApi::class)
internal actual fun isPortInUse(port: Int): Boolean =
    withSocketAddress(port, LOOPBACK) { fd, address, size -> connect(fd, address, size) == 0 } ||
        withSocketAddress(port, ANY) { fd, address, size -> bind(fd, address, size) != 0 }

private const val ANY = 0u
private const val LOOPBACK = 0x0100007Fu // 127.0.0.1 in network byte order

@OptIn(ExperimentalForeignApi::class)
private fun withSocketAddress(
    port: Int,
    ip: UInt,
    block: (fd: Int, address: CPointer<platform.posix.sockaddr>, size: UInt) -> Boolean,
): Boolean = memScoped {
    val fd = socket(AF_INET, SOCK_STREAM, 0)
    if (fd < 0) return false
    try {
        val enabled = alloc<IntVar>().apply { value = 1 }
        setsockopt(fd, SOL_SOCKET, SO_REUSEADDR, enabled.ptr, sizeOf<IntVar>().convert())
        val address = alloc<sockaddr_in>().apply {
            sin_len = sizeOf<sockaddr_in>().convert()
            sin_family = AF_INET.convert()
            sin_port = (((port and 0xFF) shl 8) or ((port shr 8) and 0xFF)).convert()
            sin_addr.s_addr = ip
        }
        block(fd, address.ptr.reinterpret(), sizeOf<sockaddr_in>().convert())
    } finally {
        close(fd)
    }
}

/** Without it the port stays busy for a while after the server restarts (see [whileAppCanServe]). */
internal actual fun CIOApplicationEngine.Configuration.configureSockets() {
    reuseAddress = true
}

internal actual suspend fun whileAppCanServe(serve: suspend () -> Unit) {
    appIsInForeground().distinctUntilChanged().collectLatest { if (it) serve() }
}

private fun appIsInForeground(): Flow<Boolean> = callbackFlow {
    val center = NSNotificationCenter.defaultCenter
    val observers = listOf(
        UIApplicationDidEnterBackgroundNotification to false,
        UIApplicationWillEnterForegroundNotification to true,
    ).map { (name, isForeground) ->
        center.addObserverForName(name, null, null) { trySend(isForeground) }
    }
    trySend(true)
    awaitClose { observers.forEach { center.removeObserver(it) } }
}
