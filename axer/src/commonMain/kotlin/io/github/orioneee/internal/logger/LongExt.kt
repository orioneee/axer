package io.github.orioneee.internal.logger

internal expect fun Long.formatLocal(pattern: String): String

internal fun Long.formateAsTime(): String = formatLocal("HH:mm:ss")

internal fun Long.formateAsDate(): String = formatLocal("dd.MM.yyyy HH:mm:ss:SSS")

internal fun Long.formateAsDay(): String = formatLocal("dd.MM.yyyy")

/** Wall-clock time with milliseconds, for log lines that land within the same second. */
internal fun Long.formateAsPreciseTime(): String = formatLocal("HH:mm:ss.SSS")
