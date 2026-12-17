package io.github.orioneee

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.LocalAxerDataProvider
import io.github.orioneee.internal.room.AxerDatabase
import org.koin.compose.koinInject

@Composable
internal actual fun rememberOnDeviceDataProvider(): AxerDataProvider {
    val database: AxerDatabase = koinInject()
    // One provider (and one set of inspector connections) per screen, closed on dispose.
    val provider = remember(database) { LocalAxerDataProvider(database) }
    DisposableEffect(provider) {
        onDispose { provider.release() }
    }
    return provider
}
