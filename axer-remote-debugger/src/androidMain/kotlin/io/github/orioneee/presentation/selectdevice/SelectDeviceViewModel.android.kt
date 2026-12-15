package io.github.orioneee.presentation.selectdevice

import kotlinx.coroutines.Job

import io.github.orioneee.models.AdbDevice
import io.github.orioneee.models.Device
import io.ktor.client.HttpClient

internal actual fun DeviceScanViewModel.lookForAdbConnectAxer(): Job = Job().apply { complete() }

internal actual fun DeviceScanViewModel.removeCreatedPortForwards() = Unit

actual suspend fun DeviceScanViewModel.checkIsAxerOnAdb(device: AdbDevice, port: Int, localClient: HttpClient): Result<Device> {
    return Result.failure(
        IllegalStateException("This function is not implemented for Android platform")
    )
}