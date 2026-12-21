package io.github.orioneee.internal.extentions

import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream

actual fun ByteArray.isValidImage(): Boolean =
    runCatching {
        MemoryCacheImageInputStream(inputStream()).use { ImageIO.getImageReaders(it).hasNext() }
    }.getOrDefault(false)
