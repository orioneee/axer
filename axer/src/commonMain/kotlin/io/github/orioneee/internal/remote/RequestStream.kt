package io.github.orioneee.internal.remote

import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readByte
import io.ktor.utils.io.readFully
import io.ktor.utils.io.readInt
import io.ktor.utils.io.writeByte
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writeInt
import kotlinx.serialization.json.Json

private const val REQUEST_BODY: Byte = 0
private const val RESPONSE_BODY: Byte = 1
private const val REQUEST: Byte = 2
private const val FAILURE: Byte = 3
private const val END: Byte = 4
private const val STEP = 256 * 1024

internal suspend fun ByteWriteChannel.writeRequest(request: TransactionFull, json: Json) {
    request.requestBody?.let { writeBlock(REQUEST_BODY, it) }
    request.responseBody?.let { writeBlock(RESPONSE_BODY, it) }
    writeBlock(REQUEST, json.encodeToString(request.withoutBodies()).encodeToByteArray())
}

internal suspend fun ByteWriteChannel.writeFailure(message: String) = writeBlock(FAILURE, message.encodeToByteArray())

internal suspend fun ByteWriteChannel.writeEnd() = writeByte(END)

internal suspend fun ByteReadChannel.readRequest(json: Json): TransactionFull? {
    var requestBody: ByteArray? = null
    var responseBody: ByteArray? = null
    while (true) {
        when (readByte()) {
            REQUEST_BODY -> requestBody = readBlock()
            RESPONSE_BODY -> responseBody = readBlock()
            REQUEST -> return json.decodeFromString<TransactionFull>(readBlock().decodeToString())
                .copy(requestBody = requestBody, responseBody = responseBody)

            FAILURE -> throw IllegalStateException(readBlock().decodeToString())
            END -> return null
            else -> throw IllegalStateException("Incompatible Axer version on the device")
        }
    }
}

private suspend fun ByteWriteChannel.writeBlock(kind: Byte, bytes: ByteArray) {
    writeByte(kind)
    writeInt(bytes.size)
    for (from in bytes.indices step STEP) writeFully(bytes, from, minOf(from + STEP, bytes.size))
}

private suspend fun ByteReadChannel.readBlock(): ByteArray = ByteArray(readInt()).also { readFully(it) }
