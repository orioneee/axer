package io.github.orioneee.internal.utils

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.sign

private const val ALWAYS_SHOWN_FEATURES = 200
private const val SHOWN_FEATURE_BYTES = 300_000
private const val DEFAULT_EXTENT = 4096L

internal enum class TileGeometry(val label: String) {
    Unknown("Unknown"),
    Point("Point"),
    Line("LineString"),
    Polygon("Polygon"),
}

internal class VectorTile(val layers: List<TileLayer>) {
    val featureCount: Int = layers.sumOf { it.size }
}

internal class TileLayer(
    val name: String,
    val version: Long,
    val extent: Long,
    private val bytes: ByteArray,
    private val features: IntArray,
    private val keys: List<String>,
    private val values: List<JsonPrimitive>,
) {
    val size: Int get() = features.size / FEATURE_INTS

    fun byteSize(index: Int): Int = features[index * FEATURE_INTS + 1] - features[index * FEATURE_INTS]

    fun geometry(index: Int): TileGeometry = TileGeometry.entries[features[index * FEATURE_INTS + 2]]

    fun readShape(index: Int, shape: TileShape): Boolean {
        val at = index * FEATURE_INTS
        return shape.read(geometry(index), ProtoReader(bytes, features[at + 3], features[at + 4]))
    }

    fun toJson(index: Int, shape: TileShape): JsonElement {
        val feature = ProtoReader(bytes, features[index * FEATURE_INTS], features[index * FEATURE_INTS + 1])
        var id: Long? = null
        val tags = ArrayList<Long>()
        while (feature.next()) {
            when (feature.field) {
                1 -> id = feature.varint()
                2 -> tags += feature.packed()
                else -> feature.skip()
            }
        }
        return buildJsonObject {
            id?.let { put("id", it) }
            put("type", geometry(index).label)
            put("properties", JsonObject(tags.chunked(2).associate { (key, value) -> keys[key.toInt()] to values[value.toInt()] }))
            if (readShape(index, shape)) put("geometry", shape.toWkt())
        }
    }

    companion object {
        const val FEATURE_INTS = 5
    }
}

internal class TileShape {
    var geometry = TileGeometry.Unknown
        private set
    var points = IntArray(256)
        private set
    var pointCount = 0
        private set
    var partCount = 0
        private set
    private var starts = IntArray(16)

    fun start(part: Int): Int = starts[part]

    fun end(part: Int): Int = if (part + 1 < partCount) starts[part + 1] else pointCount

    fun read(geometry: TileGeometry, reader: ProtoReader): Boolean {
        this.geometry = geometry
        pointCount = 0
        partCount = 0
        return try {
            readCommands(reader)
            pointCount > 0 && geometry != TileGeometry.Unknown
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun readCommands(reader: ProtoReader) {
        var x = 0
        var y = 0
        while (reader.hasMore()) {
            val command = reader.varint().toInt()
            when (command and 7) {
                1, 2 -> repeat(command ushr 3) {
                    x += zigzag(reader.varint())
                    y += zigzag(reader.varint())
                    if (command and 7 == 1) startPart()
                    require(partCount > 0)
                    add(x, y)
                }

                7 -> Unit
                else -> throw IllegalArgumentException()
            }
        }
    }

    private fun startPart() {
        if (partCount == starts.size) starts = starts.copyOf(partCount * 2)
        starts[partCount++] = pointCount
    }

    private fun add(x: Int, y: Int) {
        if (pointCount * 2 == points.size) points = points.copyOf(points.size * 2)
        points[pointCount * 2] = x
        points[pointCount * 2 + 1] = y
        pointCount++
    }

    private fun zigzag(value: Long): Int = (value.toInt() ushr 1) xor -(value.toInt() and 1)

    fun toWkt(): String = buildString {
        when (geometry) {
            TileGeometry.Unknown -> Unit
            TileGeometry.Point -> if (partCount == 1) {
                append("POINT ")
                appendPart(0)
            } else {
                append("MULTIPOINT ")
                appendList(0 until partCount) { appendPart(it) }
            }

            TileGeometry.Line -> if (partCount == 1) {
                append("LINESTRING ")
                appendPart(0)
            } else {
                append("MULTILINESTRING ")
                appendList(0 until partCount) { appendPart(it) }
            }

            TileGeometry.Polygon -> {
                val polygons = polygons()
                if (polygons.size == 1) {
                    append("POLYGON ")
                    appendList(polygons[0]) { appendPart(it) }
                } else {
                    append("MULTIPOLYGON ")
                    appendList(polygons) { rings -> appendList(rings) { appendPart(it) } }
                }
            }
        }
    }

    private fun polygons(): List<IntRange> {
        val outer = winding(0)
        val firsts = (0 until partCount).filter { it == 0 || winding(it) == outer }
        return firsts.mapIndexed { index, first -> first until (firsts.getOrNull(index + 1) ?: partCount) }
    }

    private fun winding(part: Int): Double {
        var area = 0.0
        var previous = end(part) - 1
        for (point in start(part) until end(part)) {
            area += points[previous * 2].toDouble() * points[point * 2 + 1] - points[point * 2].toDouble() * points[previous * 2 + 1]
            previous = point
        }
        return area.sign
    }

    private fun <T> StringBuilder.appendList(items: Iterable<T>, append: (T) -> Unit) {
        append('(')
        items.forEachIndexed { index, item ->
            if (index > 0) append(", ")
            append(item)
        }
        append(')')
    }

    private fun StringBuilder.appendPart(part: Int) {
        append('(')
        for (point in start(part) until end(part)) {
            if (point > start(part)) append(", ")
            appendPoint(point)
        }
        if (geometry == TileGeometry.Polygon) {
            append(", ")
            appendPoint(start(part))
        }
        append(')')
    }

    private fun StringBuilder.appendPoint(point: Int) {
        append(points[point * 2]).append(' ').append(points[point * 2 + 1])
    }
}

internal fun isVectorTile(bytes: ByteArray, type: String): Boolean = isProtobuf(type) && runCatching {
    val tile = ProtoReader(bytes)
    if (!tile.next() || tile.field != 3) return@runCatching false
    val layer = tile.message()
    var hasName = false
    var hasVersion = false
    while (!(hasName && hasVersion) && layer.next()) {
        if (layer.field == 1) hasName = true
        if (layer.field == 15) hasVersion = true
        layer.skip()
    }
    hasName && hasVersion
}.getOrDefault(false)

internal fun decodeVectorTile(bytes: ByteArray): VectorTile? = runCatching {
    val layers = ArrayList<TileLayer>()
    val tile = ProtoReader(bytes)
    while (tile.next()) {
        if (tile.field == 3) layers += decodeLayer(bytes, tile.message()) else tile.skip()
    }
    if (layers.isEmpty()) null else VectorTile(layers)
}.getOrNull()

private fun decodeLayer(bytes: ByteArray, layer: ProtoReader): TileLayer {
    var name: String? = null
    var version: Long? = null
    var extent = DEFAULT_EXTENT
    val keys = ArrayList<String>()
    val values = ArrayList<JsonPrimitive>()
    var features = IntArray(64 * TileLayer.FEATURE_INTS)
    var used = 0
    while (layer.next()) {
        when (layer.field) {
            1 -> name = layer.string()
            2 -> {
                if (used == features.size) features = features.copyOf(used * 2)
                locateFeature(layer.message(), features, used)
                used += TileLayer.FEATURE_INTS
            }

            3 -> keys += layer.string()
            4 -> values += decodeValue(layer.message())
            5 -> extent = layer.varint()
            15 -> version = layer.varint()
            else -> layer.skip()
        }
    }
    return TileLayer(requireNotNull(name), requireNotNull(version), extent, bytes, features.copyOf(used), keys, values)
}

private fun locateFeature(feature: ProtoReader, into: IntArray, at: Int) {
    into[at] = feature.position
    into[at + 1] = feature.end
    while (feature.next()) {
        when {
            feature.field == 3 -> into[at + 2] = feature.varint().toInt().takeIf { it in 0..3 } ?: 0
            feature.field == 4 && feature.wire == 2 -> {
                val geometry = feature.message()
                into[at + 3] = geometry.position
                into[at + 4] = geometry.end
            }

            else -> feature.skip()
        }
    }
}

private fun decodeValue(value: ProtoReader): JsonPrimitive {
    var result = JsonPrimitive("")
    while (value.next()) {
        when (value.field) {
            1 -> result = JsonPrimitive(value.string())
            2 -> result = number(Float.fromBits(value.fixed(4).toInt()).toString())
            3 -> result = number(Double.fromBits(value.fixed(8)).toString())
            4 -> result = JsonPrimitive(value.varint())
            5 -> result = JsonPrimitive(value.varint().toULong().toString().let { it.toLongOrNull() ?: it.toDouble() })
            6 -> result = JsonPrimitive(value.varint().let { (it ushr 1) xor -(it and 1) })
            7 -> result = JsonPrimitive(value.varint() != 0L)
            else -> value.skip()
        }
    }
    return result
}

private fun number(text: String): JsonPrimitive =
    text.toDouble().let { if (it.isNaN() || it.isInfinite()) JsonPrimitive(text) else JsonPrimitive(it) }

internal fun VectorTile.toJson(): JsonElement? = runCatching {
    val shape = TileShape()
    var room = SHOWN_FEATURE_BYTES
    buildJsonObject {
        put("format", "Mapbox Vector Tile")
        put("layers", JsonObject(layers.associate { layer ->
            var shown = 0
            while (shown < layer.size && (shown < ALWAYS_SHOWN_FEATURES || layer.byteSize(shown) <= room)) {
                room -= layer.byteSize(shown)
                shown++
            }
            layer.name to buildJsonObject {
                put("version", layer.version)
                put("extent", layer.extent)
                put("featureCount", layer.size)
                if (shown < layer.size) put("featuresShown", shown)
                put("features", JsonArray(List(shown) { layer.toJson(it, shape) }))
            }
        }))
    }
}.getOrNull()
