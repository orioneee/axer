package sample.app

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

actual val isMapSupported = false

@Composable
actual fun SampleMap(visibleLayers: Set<String>, modifier: Modifier) = Unit

@Composable
actual fun OnSystemBack(action: () -> Unit) = Unit
