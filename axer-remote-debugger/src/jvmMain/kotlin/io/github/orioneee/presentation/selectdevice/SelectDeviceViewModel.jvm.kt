package io.github.orioneee.presentation.selectdevice

import androidx.lifecycle.viewModelScope
import com.malinskiy.adam.AndroidDebugBridgeClientFactory
import com.malinskiy.adam.request.device.AsyncDeviceMonitorRequest
import com.malinskiy.adam.request.device.Device
import com.malinskiy.adam.request.device.DeviceState
import com.malinskiy.adam.request.forwarding.ListPortForwardsRequest
import com.malinskiy.adam.request.forwarding.LocalTcpPortSpec
import com.malinskiy.adam.request.forwarding.PortForwardRequest
import com.malinskiy.adam.request.forwarding.PortForwardingMode
import com.malinskiy.adam.request.forwarding.PortForwardingRule
import com.malinskiy.adam.request.forwarding.RemoteTcpPortSpec
import com.malinskiy.adam.request.forwarding.RemovePortForwardRequest
import com.malinskiy.adam.request.prop.GetSinglePropRequest
import io.github.orioneee.internal.domain.other.DeviceData
import io.github.orioneee.models.AdbDevice
import io.github.orioneee.models.CreatedPortForwardingRules
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.ServerSocket
import kotlin.time.Duration.Companion.seconds

private val adb = AndroidDebugBridgeClientFactory().build()

internal actual fun DeviceScanViewModel.lookForAdbConnectAxer(): Job = viewModelScope.launch {
    // One monitor connection for the screen's lifetime; reconnects if adb restarts
    // or is not running yet.
    while (isActive) {
        try {
            val deviceEventsChannel: ReceiveChannel<List<Device>> = adb.execute(
                request = AsyncDeviceMonitorRequest(),
                scope = this
            )
            for (currentDeviceList in deviceEventsChannel) {
                val online = currentDeviceList.filter { it.state == DeviceState.DEVICE }
                // Always publish, so unplugged devices disappear too.
                _adbDevices.value = online.map {
                    async {
                        try {
                            val deviceName: String = adb.execute(
                                request = GetSinglePropRequest(name = "ro.product.model"),
                                serial = it.serial
                            )
                            AdbDevice(
                                serial = it.serial,
                                name = deviceName.ifEmpty { "Unknown Device" }.replace("\n", "")
                            )
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            println("Error getting device info for ${it.serial}: ${e.message}")
                            null
                        }
                    }
                }.awaitAll().filterNotNull()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            println("adb device monitor failed: ${e.message}")
        }
        _adbDevices.value = emptyList()
        delay(5.seconds)
    }
}

internal actual fun DeviceScanViewModel.removeCreatedPortForwards() {
    val rules = _createPortForwaringRules.value
    _createPortForwaringRules.value = emptyList()
    if (rules.isEmpty()) return
    // The view model scope is already cancelled here.
    CoroutineScope(Dispatchers.IO).launch {
        rules.forEach { removeForward(it.serial, it.localPort) }
    }
}

private suspend fun removeForward(serial: String, localPort: Int) {
    try {
        adb.execute(request = RemovePortForwardRequest(local = LocalTcpPortSpec(localPort), serial = serial))
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        // Already gone (device unplugged, adb restarted): nothing to do.
    }
}

internal actual suspend fun DeviceScanViewModel.checkIsAxerOnAdb(
    device: AdbDevice,
    port: Int,
    localClient: HttpClient
): Result<io.github.orioneee.models.Device> {
    try {
        // Drop only our earlier forward for this device/port, and forget it: removing
        // rules that no longer exist used to fail every check after the second one.
        val stale = _createPortForwaringRules.value.filter {
            it.serial == device.serial && it.remotePort == port
        }
        stale.forEach { removeForward(it.serial, it.localPort) }
        _createPortForwaringRules.update { it - stale.toSet() }
        val existingRules: List<PortForwardingRule> = adb.execute(ListPortForwardsRequest(device.serial))

        val desiredRemoteSpec = RemoteTcpPortSpec(port)
        val existingRule = existingRules.firstOrNull { it.remoteSpec == desiredRemoteSpec }

        val forwardedPort = if (existingRule != null) {
            (existingRule.localSpec as? LocalTcpPortSpec)?.port ?: findFreePort()
        } else {
            val availablePort = findFreePort()
            adb.execute(
                request = PortForwardRequest(
                    local = LocalTcpPortSpec(availablePort), // host port
                    remote = RemoteTcpPortSpec(port),        // device port
                    mode = PortForwardingMode.DEFAULT,
                    serial = device.serial
                )
            )
            availablePort
        }

        val result = checkIfAxerAvailable(forwardedPort, localClient)

        result.onFailure {
            println("Axer check failed on port $forwardedPort: ${it.message}")
            removeForward(device.serial, forwardedPort)
        }

        return result.fold(
            onSuccess = {
                println("Axer is available on port $forwardedPort: $it")
                _createPortForwaringRules.update { rules ->
                    rules + CreatedPortForwardingRules(
                        serial = device.serial,
                        localPort = forwardedPort,
                        remotePort = port
                    )
                }
                Result.success(
                    io.github.orioneee.models.Device(
                        data = it,
                        connection = io.github.orioneee.models.ConnectionInfo(
                            ip = "127.0.0.1",
                            port = forwardedPort,
                        )
                    )
                )
            },
            onFailure = {
                Result.failure(it)
            }
        )
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        println("Unexpected error during Axer check: ${e.message}")
        return Result.failure(e)
    }
}

private fun findFreePort(): Int {
    ServerSocket(0).use { socket ->
        return socket.localPort
    }
}

private suspend fun checkIfAxerAvailable(port: Int, client: HttpClient): Result<DeviceData> {
    try {
        val response: DeviceData = client.get("http://localhost:$port/isAxerServer").body()
        return Result.success(response)
    } catch (e: Exception) {
        e.printStackTrace()
        return Result.failure(e)
    }
}