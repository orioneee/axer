package io.github.orioneee.internal.remote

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
