package sample.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

expect val isMapSupported: Boolean

@Composable
expect fun SampleMap(visibleLayers: Set<String>, modifier: Modifier)

@Composable
expect fun OnSystemBack(action: () -> Unit)

private val rasterLayers = setOf("satellite")
private val vectorLayers = setOf("water", "roads", "buildings", "labels")
private val terrainLayers = setOf("hillshade")

val mapLayers = rasterLayers + vectorLayers + terrainLayers

const val MAP_LATITUDE = 47.05
const val MAP_LONGITUDE = 8.31
const val MAP_ZOOM = 12.0

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapScreen(onBack: () -> Unit, onOpenAxerUi: () -> Unit) {
    OnSystemBack(onBack)
    var raster by rememberSaveable { mutableStateOf(false) }
    var vector by rememberSaveable { mutableStateOf(true) }
    var terrain by rememberSaveable { mutableStateOf(false) }
    val visible = buildSet {
        if (raster) addAll(rasterLayers)
        if (vector) addAll(vectorLayers)
        if (terrain) addAll(terrainLayers)
    }
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Map") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenAxerUi) {
                        Icon(Icons.Default.BugReport, contentDescription = "Open Axer UI")
                    }
                }
            )
        }
    ) { padding ->
        if (SampleConfig.MAPBOX_TOKEN.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Add AxerToken to local.properties")
            }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(raster, { raster = !raster }, { Text("Raster") })
                FilterChip(vector, { vector = !vector }, { Text("Vector") })
                FilterChip(terrain, { terrain = !terrain }, { Text("Terrain") })
            }
            SampleMap(visible, Modifier.fillMaxSize())
        }
    }
}

val mapStyle = """
{
  "version": 8,
  "glyphs": "mapbox://fonts/mapbox/{fontstack}/{range}.pbf",
  "sources": {
    "satellite": { "type": "raster", "url": "mapbox://mapbox.satellite", "tileSize": 256 },
    "streets": { "type": "vector", "url": "mapbox://mapbox.mapbox-streets-v8" },
    "dem": { "type": "raster-dem", "url": "mapbox://mapbox.mapbox-terrain-dem-v1", "tileSize": 512 }
  },
  "layers": [
    { "id": "background", "type": "background", "paint": { "background-color": "#eef0eb" } },
    { "id": "satellite", "type": "raster", "source": "satellite", "layout": { "visibility": "none" } },
    { "id": "water", "type": "fill", "source": "streets", "source-layer": "water", "layout": { "visibility": "none" }, "paint": { "fill-color": "#8fc1e3" } },
    { "id": "hillshade", "type": "hillshade", "source": "dem", "layout": { "visibility": "none" } },
    { "id": "roads", "type": "line", "source": "streets", "source-layer": "road", "layout": { "visibility": "none" }, "paint": { "line-color": "#e08a3c", "line-width": 1.5 } },
    { "id": "buildings", "type": "fill", "source": "streets", "source-layer": "building", "layout": { "visibility": "none" }, "paint": { "fill-color": "#b9b4a8" } },
    { "id": "labels", "type": "symbol", "source": "streets", "source-layer": "place_label", "layout": { "visibility": "none", "text-field": ["get", "name"], "text-font": ["DIN Pro Medium", "Arial Unicode MS Regular"], "text-size": 14 }, "paint": { "text-halo-color": "#ffffff", "text-halo-width": 1 } }
  ]
}
""".trimIndent()
