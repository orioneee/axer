package io.github.orioneee.internal.logger

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.FormatStringsInDatetimeFormats
import kotlinx.datetime.format.byUnicodePattern
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(FormatStringsInDatetimeFormats::class, ExperimentalTime::class)
internal fun Long.formateAsTime(): String {
    val instant = Instant.fromEpochMilliseconds(this)
    val timeZone = TimeZone.currentSystemDefault()
    val dateTime = instant.toLocalDateTime(timeZone)

    val format = LocalDateTime.Format {
        byUnicodePattern("HH:mm:ss")
    }

    return dateTime.format(format)
}

@OptIn(FormatStringsInDatetimeFormats::class, ExperimentalTime::class)
internal fun Long.formateAsDate(): String {
    val instant = Instant.fromEpochMilliseconds(this)
    val timeZone = TimeZone.currentSystemDefault()
    val dateTime = instant.toLocalDateTime(timeZone)

    val format = LocalDateTime.Format {
        byUnicodePattern("dd.MM.yyyy HH:mm:ss:SSS")
    }

    return dateTime.format(format)
}
/** Wall-clock time with milliseconds, for log lines that land within the same second. */
@OptIn(FormatStringsInDatetimeFormats::class, ExperimentalTime::class)
internal fun Long.formateAsPreciseTime(): String {
    val dateTime = Instant.fromEpochMilliseconds(this)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    val format = LocalDateTime.Format {
        byUnicodePattern("HH:mm:ss.SSS")
    }
    return dateTime.format(format)
}
