package io.github.orioneee.internal.presentation.screens.requests.details

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerLoading
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerVerticalHairline
import io.github.orioneee.internal.utils.TileLayer
import io.github.orioneee.internal.utils.VectorTile
import io.github.orioneee.internal.utils.decodeVectorTile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow

private const val MAX_ZOOM = 64f
private const val ZOOM_STEP = 2f
private const val WHEEL_STEP = 1.15f
private const val REDRAW_PAUSE_MS = 40L
private const val OUTSIDE_TILE = 0.04f

private class DecodedTile(val tile: VectorTile?)

@Composable
internal fun TileInspector(bytes: ByteArray) {
    val decoded by produceState<DecodedTile?>(null, bytes) {
        value = withContext(Dispatchers.Default) { DecodedTile(decodeVectorTile(bytes)) }
    }
    val tile = (decoded ?: return AxerLoading()).tile ?: return EmptyPanel("Geometry preview unavailable")
    val isDark = AxerDesign.colors.isDark
    val colors = remember(tile, isDark) { tile.layers.mapIndexed { index, layer -> tileLayerColor(layer.name, index, isDark) } }
    var hidden by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val padding = with(LocalDensity.current) { AxerSpace.m.toPx() }
    val view = rememberSaveable(saver = TileView.Saver) { TileView() }
    view.padding = padding

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(44.dp).padding(start = AxerSpace.l, end = AxerSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${tile.layers.size} layers, ${tile.featureCount} objects",
                Modifier.weight(1f),
                style = AxerDesign.type.label,
                color = AxerDesign.colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AxerIconButton(Icons.Outlined.Remove, "Zoom out", enabled = view.zoom > 1f, onClick = { view.zoomBy(1 / ZOOM_STEP) })
            AxerIconButton(Icons.Outlined.Add, "Zoom in", enabled = view.zoom < MAX_ZOOM, onClick = { view.zoomBy(ZOOM_STEP) })
            AxerIconButton(Icons.Outlined.FitScreen, "Fit", enabled = view.zoom > 1f, onClick = { view.zoomBy(1 / MAX_ZOOM) })
        }
        AxerHairline()
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val listHeight = maxHeight * 0.4f
            val onToggle: (Int) -> Unit = { hidden = if (it in hidden) hidden - it else hidden + it }
            if (maxWidth >= 640.dp) {
                Row(Modifier.fillMaxSize()) {
                    TileCanvas(tile, colors, hidden, view, Modifier.weight(1f).fillMaxHeight())
                    AxerVerticalHairline()
                    TileLayers(tile.layers, colors, hidden, onToggle, Modifier.width(240.dp).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    TileCanvas(tile, colors, hidden, view, Modifier.weight(1f).fillMaxWidth())
                    AxerHairline()
                    TileLayers(tile.layers, colors, hidden, onToggle, Modifier.fillMaxWidth().heightIn(max = listHeight))
                }
            }
        }
    }
}

@Composable
private fun TileLayers(
    layers: List<TileLayer>,
    colors: List<Color>,
    hidden: List<Int>,
    onToggle: (Int) -> Unit,
    modifier: Modifier,
) {
    val palette = AxerDesign.colors
    LazyColumn(modifier.padding(vertical = AxerSpace.xs)) {
        itemsIndexed(layers) { index, layer ->
            val isShown = index !in hidden
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = isShown, role = Role.Checkbox) { onToggle(index) }
                    .height(36.dp)
                    .padding(horizontal = AxerSpace.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
            ) {
                val swatch = RoundedCornerShape(3.dp)
                Box(
                    Modifier.size(12.dp).border(1.5.dp, if (isShown) colors[index] else palette.lineStrong, swatch)
                        .background(if (isShown) colors[index].copy(alpha = 0.45f) else Color.Transparent, swatch)
                )
                Text(
                    layer.name,
                    Modifier.weight(1f),
                    style = AxerDesign.type.body,
                    color = if (isShown) palette.ink else palette.inkFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("${layer.size}", style = AxerDesign.type.numeric, color = palette.inkFaint)
            }
        }
    }
}

private class DrawnTile(val image: ImageBitmap, val frame: TileFrame)

@Composable
private fun TileCanvas(
    tile: VectorTile,
    colors: List<Color>,
    hidden: List<Int>,
    view: TileView,
    modifier: Modifier,
) {
    val density = LocalDensity.current.density
    var drawn by remember(tile) { mutableStateOf<DrawnTile?>(null) }
    LaunchedEffect(tile, colors, hidden, density) {
        snapshotFlow { view.frame }.collect { frame ->
            if (frame.side <= 0f) return@collect
            drawn = DrawnTile(drawTile(tile, colors, hidden, frame, density), frame)
            delay(REDRAW_PAUSE_MS)
        }
    }
    Box(modifier) {
        TileImage(drawn, view)
        if (drawn == null) AxerLoading()
    }
}

@Composable
private fun TileImage(drawn: DrawnTile?, view: TileView) {
    val palette = AxerDesign.colors
    Canvas(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .background(palette.canvas)
            .onSizeChanged { view.size = it }
            .semantics { contentDescription = "Tile geometry" }
            .pointerInput(view) { dragAndPinch(view) }
            .pointerInput(view) { detectTapGestures(onDoubleTap = { view.zoomBy(ZOOM_STEP, it) }) }
            .pointerInput(view) { wheel(view) }
    ) {
        val frame = view.frame
        if (frame.side <= 0f) return@Canvas
        val corner = Offset(frame.x(0f), frame.y(0f))
        val square = Size(frame.side, frame.side)
        drawRect(palette.surface, corner, square)
        drawn?.let {
            val scale = frame.side / it.frame.side
            withTransform({
                translate(frame.x(0f) - it.frame.x(0f) * scale, frame.y(0f) - it.frame.y(0f) * scale)
                scale(scale, scale, Offset.Zero)
            }) {
                drawImage(it.image)
            }
        }
        drawRect(palette.lineStrong, corner, square, style = Stroke(1.dp.toPx()))
    }
}

private suspend fun PointerInputScope.dragAndPinch(view: TileView) = awaitEachGesture {
    var dragged = Offset.Zero
    var pinched = 1f
    var isMoving = false
    awaitFirstDown(requireUnconsumed = false)
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.none { it.pressed } || event.changes.any { it.isConsumed }) break
        if (view.zoom <= 1f && event.changes.count { it.pressed } < 2) continue
        val pan = event.calculatePan()
        val zoom = event.calculateZoom()
        if (!isMoving) {
            dragged += pan
            pinched *= zoom
            val pinch = abs(1 - pinched) * event.calculateCentroidSize(useCurrent = false)
            isMoving = maxOf(dragged.getDistance(), pinch) > viewConfiguration.touchSlop
        }
        if (isMoving) {
            view.zoomBy(zoom, event.calculateCentroid(useCurrent = false), pan)
            event.changes.forEach { if (it.positionChanged()) it.consume() }
        }
    }
}

private suspend fun PointerInputScope.wheel(view: TileView) = awaitPointerEventScope {
    while (true) {
        val event = awaitPointerEvent()
        if (event.type != PointerEventType.Scroll) continue
        val change = event.changes.first()
        view.zoomBy(WHEEL_STEP.pow(-change.scrollDelta.y).coerceIn(0.5f, 2f), change.position)
        change.consume()
    }
}

@Stable
private class TileView(center: Offset = Offset(0.5f, 0.5f), zoom: Float = 1f) {
    private var center by mutableStateOf(center)
    var zoom by mutableFloatStateOf(zoom)
        private set
    var size by mutableStateOf(IntSize.Zero)
    var padding by mutableFloatStateOf(0f)

    val frame: TileFrame
        get() = TileFrame(size, center, (minOf(size.width, size.height) - 2 * padding).coerceAtLeast(0f) * zoom)

    fun zoomBy(factor: Float, anchor: Offset = Offset(size.width / 2f, size.height / 2f), pan: Offset = Offset.Zero) {
        val before = frame
        if (before.side <= 0f || !(anchor + pan).isValid()) return
        zoom = (zoom * factor).coerceIn(1f, MAX_ZOOM)
        val side = frame.side
        center = if (zoom == 1f) Offset(0.5f, 0.5f) else Offset(
            inside(before.center.x + (anchor.x - size.width / 2f) / before.side - (anchor.x + pan.x - size.width / 2f) / side, size.width / side),
            inside(before.center.y + (anchor.y - size.height / 2f) / before.side - (anchor.y + pan.y - size.height / 2f) / side, size.height / side),
        )
    }

    private fun inside(center: Float, visible: Float): Float {
        val nearest = visible / 2 - OUTSIDE_TILE
        return if (nearest >= 0.5f) 0.5f else center.coerceIn(nearest, 1 - nearest)
    }

    companion object {
        val Saver = listSaver<TileView, Float>(
            save = { listOf(it.center.x, it.center.y, it.zoom) },
            restore = { TileView(Offset(it[0], it[1]), it[2]) },
        )
    }
}

private fun Offset.isValid() = x.isFinite() && y.isFinite()
