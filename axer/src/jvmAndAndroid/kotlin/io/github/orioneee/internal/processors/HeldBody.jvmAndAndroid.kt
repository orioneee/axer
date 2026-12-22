package io.github.orioneee.internal.processors

private const val MB = 1024L * 1024

internal actual val heldBodiesLimit: Long =
    (Runtime.getRuntime().maxMemory() / 4).coerceIn(16 * MB, 128 * MB)
