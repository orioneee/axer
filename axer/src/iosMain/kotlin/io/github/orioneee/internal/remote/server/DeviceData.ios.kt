package io.github.orioneee.internal.remote.server

import io.github.orioneee.Axer
import io.github.orioneee.axer.generated.configs.BuildKonfig
import io.github.orioneee.internal.domain.other.DeviceData
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toKString
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIDevice
import platform.posix.uname
import platform.posix.utsname

internal actual fun getDeviceData(isReadOnly: Boolean): DeviceData {
    val device = UIDevice.currentDevice
    val simulator = NSProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] as? String
    return DeviceData(
        osName = device.systemName,
        osVersion = device.systemVersion,
        deviceModel = simulator?.let { "$it Simulator" } ?: hardwareModel() ?: device.model,
        deviceManufacturer = "Apple",
        deviceName = device.name,
        axerVersion = BuildKonfig.VERSION_NAME,
        baseAppName = Axer.getConfig().appName?.takeIf { it.isNotBlank() } ?: bundleName(),
        isReadOnly = isReadOnly,
    )
}

private fun bundleName(): String? = listOf("CFBundleDisplayName", "CFBundleName")
    .firstNotNullOfOrNull { (NSBundle.mainBundle.objectForInfoDictionaryKey(it) as? String)?.takeIf(String::isNotBlank) }

/** For example "iPhone17,3". */
@OptIn(ExperimentalForeignApi::class)
private fun hardwareModel(): String? = memScoped {
    val info = alloc<utsname>()
    if (uname(info.ptr) == 0) info.machine.toKString().takeIf { it.isNotBlank() } else null
}
