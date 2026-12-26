package io.github.orioneee.internal.domain.mock

internal actual fun Regex.replaceIn(body: String, replacement: String): String? =
    if (containsMatchIn(body)) replace(body, replacement) else null
