package io.github.orioneee.internal.utils

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal val PRETTY_JSON = Json { prettyPrint = true }

private const val MAX_FEATURES_PER_LAYER = 200
private const val HEX_PREVIEW_BYTES = 1024
private const val HEX_ROW = 16
private val GLYPH_RANGE = Regex("\\d+-\\d+")

internal class ReadableBody(val text: String, val isJson: Boolean)

internal fun readableBody(bytes: ByteArray, mime: String): ReadableBody? {
    val type = mime.substringBefore(';').trim().lowercase()
    if ("protobuf" in type || "vector-tile" in type || type.endsWith("+pbf")) {
        val decoded = decodeVectorTile(bytes) ?: decodeGlyphs(bytes)
        if (decoded != null) {
            return ReadableBody(PRETTY_JSON.encodeToString(JsonElement.serializer(), decoded), isJson = true)
        }
    }
    if (type.startsWith("text") || "json" in type || "xml" in type || !isBinary(bytes)) return null
    return ReadableBody(hexPreview(bytes, type), isJson = false)
}

private fun isBinary(bytes: ByteArray): Boolean {
    val sample = bytes.asSequence().take(HEX_PREVIEW_BYTES)
    return sample.any { it in 0..8 || it in 14..26 || it in 28..31 }
}

private fun hexPreview(bytes: ByteArray, type: String): String = buildString {
    append("${type.ifEmpty { "Binary" }}, ${bytes.size} bytes")
    if (bytes.size > HEX_PREVIEW_BYTES) append(", first $HEX_PREVIEW_BYTES shown")
    append("\n\n")
    for (start in 0 until minOf(bytes.size, HEX_PREVIEW_BYTES) step HEX_ROW) {
        val row = bytes.copyOfRange(start, minOf(start + HEX_ROW, bytes.size, HEX_PREVIEW_BYTES))
        append(start.toString(16).padStart(8, '0')).append("  ")
        append(row.joinToString(" ") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }.padEnd(HEX_ROW * 3 + 1))
        row.forEach { append(if (it in 32..126) it.toInt().toChar() else '.') }
        append('\n')
    }
}.trimEnd()

private class ProtoReader(private val bytes: ByteArray, private var position: Int = 0, private val end: Int = bytes.size) {
    var field = 0
        private set
    var wire = 0
        private set

    fun next(): Boolean {
        if (position >= end) return false
        val tag = varint().toInt()
        field = tag ushr 3
        wire = tag and 7
        require(field > 0)
        return true
    }

    fun hasMore() = position < end

    fun varint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            require(position < end && shift < 64)
            val byte = bytes[position++].toInt()
            result = result or ((byte and 0x7f).toLong() shl shift)
            if (byte and 0x80 == 0) return result
            shift += 7
        }
    }

    fun fixed(size: Int): Long {
        require(size <= end - position)
        var result = 0L
        repeat(size) { result = result or ((bytes[position++].toLong() and 0xff) shl (8 * it)) }
        return result
    }

    fun message(): ProtoReader {
        require(wire == 2)
        val length = varint()
        require(length in 0..(end - position).toLong())
        val start = position
        position += length.toInt()
        return ProtoReader(bytes, start, position)
    }

    fun string(): String {
        val content = message()
        return bytes.decodeToString(content.position, content.end, throwOnInvalidSequence = true)
    }

    fun packed(): List<Long> {
        if (wire == 0) return listOf(varint())
        val content = message()
        return buildList { while (content.hasMore()) add(content.varint()) }
    }

    fun skip() {
        when (wire) {
            0 -> varint()
            1 -> fixed(8)
            2 -> message()
            5 -> fixed(4)
            else -> throw IllegalArgumentException()
        }
    }
}

private fun decodeVectorTile(bytes: ByteArray): JsonElement? = runCatching {
    val layers = LinkedHashMap<String, JsonElement>()
    val tile = ProtoReader(bytes)
    while (tile.next()) {
        if (tile.field == 3) {
            val (name, layer) = decodeLayer(tile.message())
            layers[name] = layer
        } else {
            tile.skip()
        }
    }
    if (layers.isEmpty()) null else buildJsonObject {
        put("format", "Mapbox Vector Tile")
        put("layers", JsonObject(layers))
    }
}.getOrNull()

private fun decodeLayer(layer: ProtoReader): Pair<String, JsonElement> {
    var name: String? = null
    var version: Long? = null
    var extent = 4096L
    val keys = ArrayList<String>()
    val values = ArrayList<JsonPrimitive>()
    val features = ArrayList<ProtoReader>()
    while (layer.next()) {
        when (layer.field) {
            1 -> name = layer.string()
            2 -> features += layer.message()
            3 -> keys += layer.string()
            4 -> values += decodeValue(layer.message())
            5 -> extent = layer.varint()
            15 -> version = layer.varint()
            else -> layer.skip()
        }
    }
    return requireNotNull(name) to buildJsonObject {
        put("version", requireNotNull(version))
        put("extent", extent)
        put("featureCount", features.size)
        if (features.size > MAX_FEATURES_PER_LAYER) put("featuresShown", MAX_FEATURES_PER_LAYER)
        put("features", JsonArray(features.take(MAX_FEATURES_PER_LAYER).map { decodeFeature(it, keys, values) }))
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

private fun decodeFeature(feature: ProtoReader, keys: List<String>, values: List<JsonPrimitive>): JsonElement {
    var id: Long? = null
    var type = 0L
    val tags = ArrayList<Long>()
    while (feature.next()) {
        when (feature.field) {
            1 -> id = feature.varint()
            2 -> tags += feature.packed()
            3 -> type = feature.varint()
            else -> feature.skip()
        }
    }
    return buildJsonObject {
        id?.let { put("id", it) }
        put("type", listOf("Unknown", "Point", "LineString", "Polygon").getOrElse(type.toInt()) { "Unknown" })
        put("properties", JsonObject(tags.chunked(2).associate { (key, value) -> keys[key.toInt()] to values[value.toInt()] }))
    }
}

private fun decodeGlyphs(bytes: ByteArray): JsonElement? = runCatching {
    val stacks = ArrayList<JsonElement>()
    val glyphs = ProtoReader(bytes)
    while (glyphs.next()) {
        if (glyphs.field == 1) stacks += decodeFontStack(glyphs.message()) else glyphs.skip()
    }
    if (stacks.isEmpty()) null else buildJsonObject {
        put("format", "Font glyphs")
        put("stacks", JsonArray(stacks))
    }
}.getOrNull()

private fun decodeFontStack(stack: ProtoReader): JsonElement {
    var name: String? = null
    var range: String? = null
    val characters = StringBuilder()
    var count = 0
    while (stack.next()) {
        when (stack.field) {
            1 -> name = stack.string()
            2 -> range = stack.string().also { require(GLYPH_RANGE.matches(it)) }
            3 -> {
                count++
                val glyph = stack.message()
                while (glyph.next()) {
                    if (glyph.field == 1) {
                        val code = glyph.varint().toInt()
                        if (code in 33..0xD7FF || code in 0xE000..0xFFFD) characters.append(code.toChar())
                    } else {
                        glyph.skip()
                    }
                }
            }
            else -> stack.skip()
        }
    }
    return buildJsonObject {
        put("name", requireNotNull(name))
        put("range", requireNotNull(range))
        put("glyphCount", count)
        put("characters", characters.toString())
    }
}
