package io.github.orioneee.internal.logger

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.format.FormatStringsInDatetimeFormats
import kotlinx.datetime.format.byUnicodePattern
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(FormatStringsInDatetimeFormats::class)
private fun pattern(pattern: String) = LocalDateTime.Format { byUnicodePattern(pattern) }

private val time = pattern("HH:mm:ss")
private val preciseTime = pattern("HH:mm:ss.SSS")
private val day = pattern("dd.MM.yyyy")
private val date = pattern("dd.MM.yyyy HH:mm:ss:SSS")

@OptIn(ExperimentalTime::class)
private fun Long.toLocal(): LocalDateTime =
    Instant.fromEpochMilliseconds(this).toLocalDateTime(TimeZone.currentSystemDefault())

internal fun Long.formateAsTime(): String = toLocal().format(time)

internal fun Long.formateAsDate(): String = toLocal().format(date)

internal fun Long.formateAsDay(): String = toLocal().format(day)

/** Wall-clock time with milliseconds, for log lines that land within the same second. */
internal fun Long.formateAsPreciseTime(): String = toLocal().format(preciseTime)
