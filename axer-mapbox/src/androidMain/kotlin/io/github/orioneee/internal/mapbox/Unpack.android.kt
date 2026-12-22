package io.github.orioneee.internal.mapbox

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import org.brotli.dec.BrotliInputStream

internal actual fun gunzip(bytes: ByteArray, maxSize: Int): ByteArray? =
    read(maxSize) { GZIPInputStream(bytes.inputStream()) }

internal actual fun unbrotli(bytes: ByteArray, maxSize: Int): ByteArray? =
    read(maxSize) { BrotliInputStream(bytes.inputStream()) }

private fun read(maxSize: Int, open: () -> InputStream): ByteArray? = runCatching {
    open().use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (output.size() < maxSize) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxSize - output.size()))
            if (read < 0) break
            output.write(buffer, 0, read)
        }
        output.toByteArray()
    }
}.getOrNull()
