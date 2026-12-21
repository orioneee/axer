package io.github.orioneee.internal.utils

expect suspend fun copyImageToClipboard(imageBytes: ByteArray)

internal expect fun copyText(text: String)
