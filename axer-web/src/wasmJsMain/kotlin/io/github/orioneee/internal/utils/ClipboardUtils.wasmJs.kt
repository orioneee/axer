package io.github.orioneee.internal.utils

// Copying images needs the async Clipboard API with ClipboardItem; not offered on web.
actual suspend fun copyImageToClipboard(imageBytes: ByteArray) = Unit

internal actual fun copyText(text: String) = copyTextToClipboard(text)
