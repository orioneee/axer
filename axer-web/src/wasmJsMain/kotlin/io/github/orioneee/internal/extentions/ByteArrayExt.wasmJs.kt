package io.github.orioneee.internal.extentions

import org.jetbrains.compose.resources.decodeToImageBitmap

actual fun ByteArray.isValidImage(): Boolean =
    runCatching { decodeToImageBitmap() }.isSuccess
