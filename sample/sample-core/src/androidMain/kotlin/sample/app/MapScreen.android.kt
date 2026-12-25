package sample.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.mapbox.bindgen.Value
import com.mapbox.common.MapboxOptions
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.MapInitOptions
import com.mapbox.maps.MapView
import com.mapbox.maps.Style

actual val isMapSupported = true

var installMapboxRecorder: () -> Unit = {}

private val setUpMapbox by lazy {
    MapboxOptions.accessToken = SampleConfig.MAPBOX_TOKEN
    installMapboxRecorder()
}

@Composable
actual fun SampleMap(visibleLayers: Set<String>, modifier: Modifier) {
    var style by remember { mutableStateOf<Style?>(null) }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            setUpMapbox
            val camera = CameraOptions.Builder()
                .center(Point.fromLngLat(MAP_LONGITUDE, MAP_LATITUDE))
                .zoom(MAP_ZOOM)
                .build()
            MapView(context, MapInitOptions(context, cameraOptions = camera, styleUri = null)).apply {
                mapboxMap.loadStyle(mapStyle) { style = it }
            }
        },
    )
    LaunchedEffect(style, visibleLayers) {
        val loaded = style ?: return@LaunchedEffect
        mapLayers.forEach {
            loaded.setStyleLayerProperty(it, "visibility", Value(if (it in visibleLayers) "visible" else "none"))
        }
    }
}

@Composable
actual fun OnSystemBack(action: () -> Unit) = BackHandler(onBack = action)
