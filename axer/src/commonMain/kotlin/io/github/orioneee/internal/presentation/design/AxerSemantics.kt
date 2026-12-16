package io.github.orioneee.internal.presentation.design

import androidx.compose.ui.graphics.Color
import io.github.aakira.napier.LogLevel

/** Log levels read like logcat: one letter, colored only when it needs attention. */
internal fun AxerPalette.levelColor(level: LogLevel): Color = when (level) {
    LogLevel.VERBOSE -> inkFaint
    LogLevel.DEBUG -> inkMuted
    LogLevel.INFO -> redirect
    LogLevel.WARNING -> warning
    LogLevel.ERROR, LogLevel.ASSERT -> danger
}

internal fun LogLevel.letter(): String = when (this) {
    LogLevel.VERBOSE -> "V"
    LogLevel.DEBUG -> "D"
    LogLevel.INFO -> "I"
    LogLevel.WARNING -> "W"
    LogLevel.ERROR -> "E"
    LogLevel.ASSERT -> "A"
}

internal fun LogLevel.label(): String = name.lowercase().replaceFirstChar { it.uppercase() }

/** JSON syntax colors for the body inspector, tuned per theme. */
internal class AxerSyntax(
    val key: Color,
    val string: Color,
    val number: Color,
    val literal: Color,
    val match: Color,
    val onMatch: Color,
)

private val LightSyntax = AxerSyntax(
    key = Color(0xFFB52020),
    string = Color(0xFF064CB7),
    number = Color(0xFF11703A),
    literal = Color(0xFF7836A5),
    match = Color(0xFFFFD469),
    onMatch = Color(0xFF16181D),
)

private val DarkSyntax = AxerSyntax(
    key = Color(0xFFFFA09C),
    string = Color(0xFF9DC5FF),
    number = Color(0xFF9DE0AE),
    literal = Color(0xFFDAB2FF),
    match = Color(0xFFFFD469),
    onMatch = Color(0xFF16181D),
)

internal val AxerPalette.syntax: AxerSyntax get() = if (isDark) DarkSyntax else LightSyntax
