package io.github.orioneee.internal.remote.server

import io.github.orioneee.axer.generated.configs.BuildKonfig
import io.github.orioneee.internal.domain.other.DeviceData

private val deviceData by lazy {
    val os = System.getProperty("os.name").lowercase()
    when {
        os.contains("mac") -> getMacDeviceData(false)
        os.contains("win") -> getWindowsDeviceData(false)
        os.contains("nix") || os.contains("nux") || os.contains("aix") -> getLinuxDeviceData(false)
        else -> getFallbackDeviceData(false)
    }
}

internal actual fun getDeviceData(isReadOnly: Boolean): DeviceData =
    deviceData.copy(baseAppName = desktopAppName(), isReadOnly = isReadOnly)

fun runCommand(command: String): String? {
    return try {
        val parts = command.split(" ")
        val process = ProcessBuilder(parts)
            .redirectErrorStream(true)
            .start()
        process.inputStream.bufferedReader().readText()
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

fun getFallbackDeviceData(isReadOnly: Boolean): DeviceData {
    return DeviceData(
        osName = System.getProperty("os.name") ?: "Unknown OS",
        osVersion = System.getProperty("os.version") ?: "Unknown Version",
        deviceModel = System.getProperty("os.arch") ?: "Unknown Model",
        deviceManufacturer = System.getProperty("java.vendor") ?: "Unknown Manufacturer",
        deviceName = System.getProperty("user.name") ?: "Unknown Device",
        axerVersion = BuildKonfig.VERSION_NAME,
        baseAppName = desktopAppName(),
        isReadOnly = isReadOnly,
    )
}

fun getLinuxDeviceData(isReadOnly: Boolean): DeviceData {
    val model = runCommand("cat /sys/devices/virtual/dmi/id/product_name")?.trim()
    val manufacturer = runCommand("cat /sys/devices/virtual/dmi/id/sys_vendor")?.trim()

    return DeviceData(
        osName = runCommand("lsb_release -d")?.split(":")?.getOrNull(1)?.trim() ?: "Linux",
        osVersion = runCommand("lsb_release -r")?.split(":")?.getOrNull(1)?.trim() ?: "Unknown",
        deviceModel = model ?: "Unknown Model",
        deviceManufacturer = manufacturer ?: "Unknown Manufacturer",
        deviceName = runCommand("hostname")?.trim() ?: "Unknown",
        axerVersion = BuildKonfig.VERSION_NAME,
        baseAppName = desktopAppName(),
        isReadOnly = isReadOnly,
    )
}

fun getWindowsDeviceData(isReadOnly: Boolean): DeviceData {
    return DeviceData(
        osName = System.getProperty("os.name") ?: "Windows",
        osVersion = System.getProperty("os.version") ?: "Unknown",
        deviceModel = runCommand("wmic computersystem get model")?.lines()?.getOrNull(1)?.trim()
            ?: "Unknown Model",
        deviceManufacturer = runCommand("wmic computersystem get manufacturer")?.lines()
            ?.getOrNull(1)?.trim() ?: "Unknown Manufacturer",
        deviceName = runCommand("hostname")?.trim() ?: "Unknown",
        axerVersion = BuildKonfig.VERSION_NAME,
        baseAppName = desktopAppName(),
        isReadOnly = isReadOnly,
    )
}

fun getMacDeviceData(isReadOnly: Boolean): DeviceData {
    return DeviceData(
        osName = runCommand("sw_vers -productName")?.trim() ?: "macOS",
        osVersion = runCommand("sw_vers -productVersion")?.trim() ?: "Unknown",
        deviceModel = runCommand("sysctl -n hw.model")?.trim() ?: "Unknown Model",
        deviceManufacturer = "Apple Inc.",
        deviceName = runCommand("scutil --get ComputerName")?.trim() ?: "Unknown",
        axerVersion = BuildKonfig.VERSION_NAME,
        baseAppName = desktopAppName(),
        isReadOnly = isReadOnly,
    )
}

/** [io.github.orioneee.AxerConfig.appName], else the launcher name of a jpackage-built app, else the jar name. */
internal fun desktopAppName(): String? {
    io.github.orioneee.Axer.getConfig().appName?.takeIf { it.isNotBlank() }?.let { return it }
    System.getProperty("jpackage.app-path")?.let { java.io.File(it).nameWithoutExtension }
        ?.takeIf { it.isNotBlank() }?.let { return it }
    return System.getProperty("sun.java.command")?.substringBefore(' ')
        ?.takeIf { it.endsWith(".jar") }
        ?.let { java.io.File(it).nameWithoutExtension }
}
