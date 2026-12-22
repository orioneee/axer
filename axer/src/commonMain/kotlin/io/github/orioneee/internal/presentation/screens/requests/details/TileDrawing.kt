package io.github.orioneee.internal.presentation.screens.requests.details

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.unit.IntSize
import io.github.orioneee.internal.utils.TileGeometry
import io.github.orioneee.internal.utils.TileShape
import io.github.orioneee.internal.utils.VectorTile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.abs

private const val STRIPS = 4
private const val MIN_STEP = 0.6f
private const val DOT_SIZE = 2f
private const val POINTS_IN_PATH = 4_000
private const val FEATURES_BETWEEN_CHECKS = 256

internal data class TileFrame(val size: IntSize, val center: Offset, val side: Float) {
    fun x(tileX: Float): Float = size.width / 2f + (tileX - center.x) * side
    fun y(tileY: Float): Float = size.height / 2f + (tileY - center.y) * side
}

internal suspend fun drawTile(
    tile: VectorTile,
    colors: List<Color>,
    hidden: List<Int>,
    frame: TileFrame,
    density: Float,
): ImageBitmap = coroutineScope {
    val height = frame.size.height / STRIPS + 1
    val strips = List(STRIPS) { strip ->
        async(Dispatchers.Default) { drawStrip(tile, colors, hidden, frame, density, strip * height, height) }
    }.awaitAll()
    ImageBitmap(frame.size.width, frame.size.height).also { image ->
        val canvas = Canvas(image)
        val paint = Paint()
        strips.forEachIndexed { index, strip -> canvas.drawImage(strip, Offset(0f, (index * height).toFloat()), paint) }
    }
}

private suspend fun drawStrip(
    tile: VectorTile,
    colors: List<Color>,
    hidden: List<Int>,
    frame: TileFrame,
    density: Float,
    top: Int,
    height: Int,
): ImageBitmap {
    val context = currentCoroutineContext()
    val image = ImageBitmap(frame.size.width, height)
    val drawing = TileDrawing(Canvas(image), frame, density, top, height)
    var features = 0
    for (geometry in listOf(TileGeometry.Polygon, TileGeometry.Line, TileGeometry.Point)) {
        tile.layers.forEachIndexed { index, layer ->
            if (index in hidden) return@forEachIndexed
            drawing.startLayer(colors[index], layer.extent)
            for (feature in 0 until layer.size) {
                if (features++ % FEATURES_BETWEEN_CHECKS == 0) context.ensureActive()
                if (layer.geometry(feature) == geometry && layer.readShape(feature, drawing.shape)) drawing.drawShape()
            }
            drawing.endLayer()
        }
    }
    return image
}

private class TileDrawing(
    private val canvas: Canvas,
    private val frame: TileFrame,
    density: Float,
    stripTop: Int,
    private val height: Int,
) {
    val shape = TileShape()
    private val path = Path().apply { fillType = PathFillType.EvenOdd }
    private var pointsInPath = 0
    private var scale = 1f
    private val left = frame.x(0f)
    private val top = frame.y(0f) - stripTop
    private var minX = 0f
    private var minY = 0f
    private var maxX = 0f
    private var maxY = 0f
    private val radius = 2.5f * density
    private val margin = 4 * density
    private val fill = Paint()
    private val dot = Paint()
    private val outline = Paint().apply {
        style = PaintingStyle.Stroke
        strokeWidth = 0f
    }
    private val line = Paint().apply {
        style = PaintingStyle.Stroke
        strokeWidth = 1.25f * density
        strokeJoin = StrokeJoin.Bevel
    }

    fun startLayer(color: Color, extent: Long) {
        scale = frame.side / extent.coerceAtLeast(1)
        fill.color = color.copy(alpha = 0.28f)
        outline.color = color.copy(alpha = 0.8f)
        line.color = color
        dot.color = color
    }

    fun drawShape() {
        measure()
        val isOutside = maxX < -margin || maxY < -margin || minX > frame.size.width + margin || minY > height + margin
        if (isOutside) return
        when (shape.geometry) {
            TileGeometry.Point -> for (point in 0 until shape.pointCount) {
                canvas.drawCircle(Offset(x(point), y(point)), radius, dot)
            }

            TileGeometry.Line -> {
                addParts(isClosed = false)
                if (pointsInPath >= POINTS_IN_PATH) endLayer()
            }

            TileGeometry.Polygon -> if (maxX - minX < DOT_SIZE && maxY - minY < DOT_SIZE) {
                canvas.drawRect(minX, minY, maxX, maxY, outline)
            } else {
                addParts(isClosed = true)
                canvas.drawPath(path, fill)
                canvas.drawPath(path, outline)
                clear()
            }

            TileGeometry.Unknown -> Unit
        }
    }

    fun endLayer() {
        if (pointsInPath > 0) canvas.drawPath(path, line)
        clear()
    }

    private fun clear() {
        path.rewind()
        path.fillType = PathFillType.EvenOdd
        pointsInPath = 0
    }

    private fun x(point: Int) = left + shape.points[point * 2] * scale

    private fun y(point: Int) = top + shape.points[point * 2 + 1] * scale

    private fun measure() {
        minX = Float.MAX_VALUE
        minY = Float.MAX_VALUE
        maxX = -Float.MAX_VALUE
        maxY = -Float.MAX_VALUE
        for (point in 0 until shape.pointCount) {
            val x = x(point)
            val y = y(point)
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
    }

    private fun addParts(isClosed: Boolean) {
        for (part in 0 until shape.partCount) {
            val start = shape.start(part)
            val last = shape.end(part) - 1
            var lastX = x(start)
            var lastY = y(start)
            path.moveTo(lastX, lastY)
            for (point in start + 1..last) {
                val x = x(point)
                val y = y(point)
                if (point < last && abs(x - lastX) + abs(y - lastY) < MIN_STEP) continue
                path.lineTo(x, y)
                pointsInPath++
                lastX = x
                lastY = y
            }
            if (isClosed) path.close()
        }
    }
}

private class LayerColor(val light: Color, val dark: Color, vararg val words: String)

private val KNOWN_LAYERS = listOf(
    LayerColor(Color(0xFF2B77CC), Color(0xFF6FB1FF), "water", "ocean", "marine", "river", "depth"),
    LayerColor(Color(0xFFD9731A), Color(0xFFFFAE66), "road", "street", "highway", "motorway", "transportation", "path"),
    LayerColor(Color(0xFF7A5BD0), Color(0xFFB9A3FF), "transit", "rail", "aero", "airport", "ferry"),
    LayerColor(Color(0xFFC03A78), Color(0xFFFF8FBE), "admin", "boundar", "border"),
    LayerColor(Color(0xFF9C7446), Color(0xFFD8B68C), "building", "structure", "house"),
    LayerColor(Color(0xFF3B9152), Color(0xFF7BD492), "land", "park", "wood", "forest", "grass", "natural", "contour", "hillshade"),
    LayerColor(Color(0xFF0F8A86), Color(0xFF5FD8D0), "poi", "place", "label", "name"),
)

private val OTHER_LAYERS = listOf(
    LayerColor(Color(0xFF5D6B82), Color(0xFFA6B4CB)),
    LayerColor(Color(0xFFA08300), Color(0xFFE5C84A)),
    LayerColor(Color(0xFFB84A3A), Color(0xFFF29A8C)),
)

internal fun tileLayerColor(name: String, index: Int, isDark: Boolean): Color {
    val lower = name.lowercase()
    val color = KNOWN_LAYERS.firstOrNull { known -> known.words.any { it in lower } } ?: OTHER_LAYERS[index % OTHER_LAYERS.size]
    return if (isDark) color.dark else color.light
}
