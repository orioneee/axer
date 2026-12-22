package io.github.orioneee.internal.remote

import io.github.orioneee.internal.domain.requests.data.TransactionFull
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.contextual
import kotlin.io.encoding.Base64

internal const val BODIES_PARAMETER = "bodies"
internal const val BASE64_BODIES = "base64"
internal const val PARTS_PARAMETER = "parts"

private const val PART_BYTES = 256 * 1024
private const val REQUEST_PART: Byte = 0
private const val RESPONSE_PART: Byte = 1

internal object Base64Bytes : KSerializer<ByteArray> {
    override val descriptor = PrimitiveSerialDescriptor("io.github.orioneee.Base64Bytes", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ByteArray) = encoder.encodeString(Base64.encode(value))

    override fun deserialize(decoder: Decoder): ByteArray {
        val element = (decoder as JsonDecoder).decodeJsonElement()
        return if (element is JsonArray) {
            ByteArray(element.size) { element[it].jsonPrimitive.int.toByte() }
        } else {
            Base64.decode(element.jsonPrimitive.content)
        }
    }
}

internal val base64Bodies = SerializersModule { contextual(Base64Bytes) }

internal suspend fun TransactionFull.sendBodies(send: suspend (ByteArray) -> Unit) {
    sendParts(REQUEST_PART, requestBody, send)
    sendParts(RESPONSE_PART, responseBody, send)
}

internal fun TransactionFull.withoutBodies(): TransactionFull = copy(requestBody = null, responseBody = null)

internal fun TransactionFull.withBodies(parts: List<ByteArray>): TransactionFull =
    if (parts.isEmpty()) this
    else copy(requestBody = joinParts(REQUEST_PART, parts), responseBody = joinParts(RESPONSE_PART, parts))

private suspend fun sendParts(kind: Byte, body: ByteArray?, send: suspend (ByteArray) -> Unit) {
    if (body == null) return
    var from = 0
    do {
        val to = minOf(from + PART_BYTES, body.size)
        val part = ByteArray(to - from + 1)
        part[0] = kind
        body.copyInto(part, 1, from, to)
        send(part)
        from = to
    } while (from < body.size)
}

private fun joinParts(kind: Byte, parts: List<ByteArray>): ByteArray? {
    val own = parts.filter { it[0] == kind }
    if (own.isEmpty()) return null
    val body = ByteArray(own.sumOf { it.size - 1 })
    var at = 0
    own.forEach {
        it.copyInto(body, at, 1)
        at += it.size - 1
    }
    return body
}
