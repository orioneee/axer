package sample.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import platform.UIKit.UIView

interface NativeMap {
    val view: UIView
    fun showLayers(visible: Set<String>)
}

interface NativeMapFactory {
    fun create(accessToken: String): NativeMap
}

internal var nativeMapFactory: NativeMapFactory? = null

actual val isMapSupported get() = nativeMapFactory != null

@Composable
actual fun SampleMap(visibleLayers: Set<String>, modifier: Modifier) {
    val map = remember { nativeMapFactory?.create(SampleConfig.MAPBOX_TOKEN) } ?: return
    UIKitView(factory = { map.view }, modifier = modifier)
    LaunchedEffect(visibleLayers) { map.showLayers(visibleLayers) }
}

@Composable
actual fun OnSystemBack(action: () -> Unit) = Unit
