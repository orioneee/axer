package io.github.orioneee.internal.remote.server

import android.content.Context
import android.os.Build
import io.github.orioneee.axer.generated.configs.BuildKonfig
import io.github.orioneee.internal.domain.other.DeviceData
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.koin.getContext

fun getHostAppName(context: Context): String {
    val applicationInfo = context.applicationContext.applicationInfo
    val packageManager = context.applicationContext.packageManager
    return packageManager.getApplicationLabel(applicationInfo).toString()
}

internal actual fun getDeviceData(isReadOnly: Boolean): DeviceData {
    val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
    val model = Build.MODEL.replaceFirstChar { it.uppercase() }
    val osVersion = Build.VERSION.RELEASE

    return DeviceData(
        osName = "Android",
        osVersion = osVersion,
        deviceModel = model,
        deviceManufacturer = manufacturer,
        deviceName = "$manufacturer $model",
        axerVersion = BuildKonfig.VERSION_NAME,
        baseAppName = io.github.orioneee.Axer.getConfig().appName?.takeIf { it.isNotBlank() }
            ?: getHostAppName(context = IsolatedContext.getContext()),
        isReadOnly = isReadOnly,
    )
}
