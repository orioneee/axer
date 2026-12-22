package io.github.orioneee.internal.utils

internal class ProtoReader(private val bytes: ByteArray, position: Int = 0, val end: Int = bytes.size) {
    var position = position
        private set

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
