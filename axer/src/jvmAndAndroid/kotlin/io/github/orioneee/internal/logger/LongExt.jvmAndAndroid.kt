package io.github.orioneee.internal.logger

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal actual fun Long.formatLocal(pattern: String): String =
    SimpleDateFormat(pattern, Locale.US).format(Date(this))
