package io.github.orioneee.internal.mapbox

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import platform.posix.RTLD_LAZY
import platform.posix.dlopen
import platform.posix.dlsym
import platform.zlib.ZLIB_VERSION
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2_
import platform.zlib.z_stream

private const val GZIP_WINDOW_BITS = 31
private const val COMPRESSION_BROTLI = 0xB02

@OptIn(ExperimentalForeignApi::class)
private typealias DecodeBuffer =
    CFunction<(CPointer<ByteVar>, ULong, CPointer<ByteVar>, ULong, COpaquePointer?, Int) -> ULong>

@OptIn(ExperimentalForeignApi::class)
private val decodeBuffer: CPointer<DecodeBuffer>? by lazy {
    dlopen("/usr/lib/libcompression.dylib", RTLD_LAZY)
        ?.let { dlsym(it, "compression_decode_buffer") }
        ?.reinterpret()
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun unbrotli(bytes: ByteArray, maxSize: Int): ByteArray? {
    val decode = decodeBuffer ?: return null
    val output = ByteArray(maxSize)
    val written = output.usePinned { target ->
        bytes.usePinned { source ->
            decode(target.addressOf(0), maxSize.convert(), source.addressOf(0), bytes.size.convert(), null, COMPRESSION_BROTLI)
        }
    }.toInt()
    return if (written == 0) null else output.copyOf(written)
}

@OptIn(ExperimentalForeignApi::class)
internal actual fun gunzip(bytes: ByteArray, maxSize: Int): ByteArray? = memScoped {
    val stream = alloc<z_stream>()
    if (inflateInit2_(stream.ptr, GZIP_WINDOW_BITS, ZLIB_VERSION, sizeOf<z_stream>().toInt()) != Z_OK) return null
    try {
        val chunks = ArrayList<ByteArray>()
        var total = 0
        bytes.usePinned { input ->
            stream.next_in = input.addressOf(0).reinterpret()
            stream.avail_in = bytes.size.convert()
            while (total < maxSize) {
                val chunk = ByteArray(minOf(65536, maxSize - total))
                val status = chunk.usePinned { output ->
                    stream.next_out = output.addressOf(0).reinterpret()
                    stream.avail_out = chunk.size.convert()
                    inflate(stream.ptr, Z_NO_FLUSH)
                }
                if (status != Z_OK && status != Z_STREAM_END) return null
                val written = chunk.size - stream.avail_out.toInt()
                chunks += if (written == chunk.size) chunk else chunk.copyOf(written)
                total += written
                if (status == Z_STREAM_END) break
            }
        }
        val result = ByteArray(total)
        var offset = 0
        chunks.forEach {
            it.copyInto(result, offset)
            offset += it.size
        }
        result
    } finally {
        inflateEnd(stream.ptr)
    }
}
