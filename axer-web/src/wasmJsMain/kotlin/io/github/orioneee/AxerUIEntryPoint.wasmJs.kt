package io.github.orioneee

import androidx.compose.runtime.Composable
import io.github.orioneee.internal.AxerDataProvider

@Composable
internal actual fun rememberOnDeviceDataProvider(): AxerDataProvider =
    error("Axer on web shows a remote device: use AxerUIEntryPoint().Screen(provider)")
