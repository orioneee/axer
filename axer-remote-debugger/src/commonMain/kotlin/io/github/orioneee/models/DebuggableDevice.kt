package io.github.orioneee.models

import io.github.orioneee.AXER_SERVER_PORT
import io.github.orioneee.internal.domain.other.DeviceData
import kotlinx.serialization.Serializable

data class AdbDevice(
    val serial: String,
    val name: String,
)

@Serializable
data class ConnectionInfo(
    val ip: String,
    val port: Int = AXER_SERVER_PORT,
    val isCustomAdded: Boolean = port != AXER_SERVER_PORT,
    /** Set when the device is opened, if it asks for one. */
    val token: String? = null,
){
    fun toAddress(): String {
        return "http://$ip:$port"
    }
}

@Serializable
data class Device(
    val connection: ConnectionInfo,
    val data: DeviceData
){
    fun toNavArguments(): NavArgumentsDTO {
        return NavArgumentsDTO(
            device_isAxer = data.isAxer,
            device_osName = data.osName,
            device_osVersion = data.osVersion,
            device_deviceModel = data.deviceModel,
            device_deviceManufacturer = data.deviceManufacturer,
            device_deviceName = data.deviceName,
            device_axerVersion = data.axerVersion,

            info_ip = connection.ip,
            info_port = connection.port,
            info_baseAppName = data.baseAppName,
            info_token = connection.token
        )
    }
}

@Serializable
data class NavArgumentsDTO(
    val device_isAxer: Boolean,
    val device_osName: String,
    val device_osVersion: String,
    val device_deviceModel: String,
    val device_deviceManufacturer: String,
    val device_deviceName: String,
    val device_axerVersion: String,

    val info_ip: String,
    val info_port: Int,
    val info_baseAppName: String?,
    val info_token: String? = null,
){
    fun toDevice(): Device {
        return Device(
            connection = ConnectionInfo(
                ip = info_ip,
                port = info_port,
                token = info_token
            ),
            data = DeviceData(
                isAxer = device_isAxer,
                osName = device_osName,
                osVersion = device_osVersion,
                deviceModel = device_deviceModel,
                deviceManufacturer = device_deviceManufacturer,
                deviceName = device_deviceName,
                axerVersion = device_axerVersion,
                baseAppName = info_baseAppName
            )
        )
    }
}