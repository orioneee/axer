package io.github.orioneee.internal.utils

internal const val TEXT_STEP = 256 * 1024

internal expect suspend fun pauseForUi()

internal expect suspend fun ByteArray.decodeText(): String

internal fun ByteArray.textEnd(from: Int): Int {
    var end = minOf(from + TEXT_STEP, size)
    if (end < size) {
        val limit = maxOf(from + 1, end - 3)
        while (end > limit && this[end].toInt() and 0xC0 == 0x80) end--
    }
    return end
}
