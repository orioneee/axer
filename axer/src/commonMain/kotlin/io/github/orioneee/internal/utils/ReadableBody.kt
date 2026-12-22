package io.github.orioneee.internal.utils

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal val PRETTY_JSON = Json { prettyPrint = true }

private const val HEX_PREVIEW_BYTES = 1024
private const val HEX_ROW = 16
private val GLYPH_RANGE = Regex("\\d+-\\d+")

internal class ReadableBody(val text: String, val isJson: Boolean)

internal fun readableBody(bytes: ByteArray, mime: String): ReadableBody? {
    val type = mime.substringBefore(';').trim().lowercase()
    if (isProtobuf(type)) {
        val decoded = decodeVectorTile(bytes)?.toJson() ?: decodeGlyphs(bytes)
        if (decoded != null) {
            return ReadableBody(PRETTY_JSON.encodeToString(JsonElement.serializer(), decoded), isJson = true)
        }
    }
    if (type.startsWith("text") || "json" in type || "xml" in type || !isBinary(bytes)) return null
    return ReadableBody(hexPreview(bytes, type), isJson = false)
}

internal fun isProtobuf(type: String): Boolean =
    "protobuf" in type || "vector-tile" in type || type.endsWith("+pbf")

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
