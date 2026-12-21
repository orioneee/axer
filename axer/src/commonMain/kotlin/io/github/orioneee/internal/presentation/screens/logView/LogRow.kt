package io.github.orioneee.internal.presentation.screens.logView

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.aakira.napier.LogLevel
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.clear_selection
import io.github.orioneee.axer.generated.resources.copy
import io.github.orioneee.axer.generated.resources.copy_all
import io.github.orioneee.axer.generated.resources.export_lines_selected
import io.github.orioneee.axer.generated.resources.less
import io.github.orioneee.axer.generated.resources.logs_app_started
import io.github.orioneee.axer.generated.resources.logs_message
import io.github.orioneee.axer.generated.resources.logs_tag
import io.github.orioneee.axer.generated.resources.logs_time
import io.github.orioneee.axer.generated.resources.more
import io.github.orioneee.axer.generated.resources.save_to_file
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.logger.formateAsPreciseTime
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerSyntax
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.design.letter
import io.github.orioneee.internal.presentation.design.levelColor
import io.github.orioneee.internal.presentation.design.syntax
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Immutable
internal class LogColumns(val time: Dp, val level: Dp, val tag: Dp?)

@Composable
internal fun rememberLogColumns(width: Dp): LogColumns {
    val density = LocalDensity.current
    val fontSize = AxerDesign.type.code.fontSize
    val isWide = width >= 640.dp
    return remember(density, fontSize, isWide) {
        val character = with(density) { fontSize.toDp() } * 0.6f
        LogColumns(
            time = character * 12 + AxerSpace.m,
            level = character + AxerSpace.m,
            tag = if (isWide) character * 18 + AxerSpace.m else null,
        )
    }
}

@Composable
internal fun LogTableHeader(
    columns: LogColumns,
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = AxerDesign.colors
    val isSelecting = selectedCount > 0
    val label = AxerDesign.type.label.copy(color = colors.inkMuted)
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .height(36.dp)
                .background(if (isSelecting) colors.accentSoft else colors.surfaceRaised)
                .padding(start = if (isSelecting) AxerSpace.xs else AxerSpace.l, end = AxerSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSelecting) {
                AxerIconButton(Icons.Outlined.Close, stringResource(Res.string.clear_selection), onClick = onClearSelection)
                Text(
                    pluralStringResource(Res.plurals.export_lines_selected, selectedCount, selectedCount),
                    Modifier.weight(1f).padding(start = AxerSpace.xs),
                    style = label.copy(color = colors.ink),
                    maxLines = 1,
                )
            } else {
                Text(stringResource(Res.string.logs_time), Modifier.width(columns.time + columns.level), style = label)
                Text(
                    stringResource(Res.string.logs_tag),
                    if (columns.tag == null) Modifier.weight(1f) else Modifier.width(columns.tag),
                    style = label,
                )
                if (columns.tag != null) {
                    Text(stringResource(Res.string.logs_message), Modifier.weight(1f), style = label)
                }
            }
            AxerIconButton(Icons.Outlined.FileDownload, stringResource(Res.string.save_to_file), onClick = onSave)
            AxerIconButton(
                Icons.Outlined.ContentCopy,
                stringResource(if (isSelecting) Res.string.copy else Res.string.copy_all),
                onClick = onCopy,
            )
        }
        AxerHairline()
    }
}

@Composable
internal fun LogDivider(divider: LogItem.Divider) {
    val colors = AxerDesign.colors
    DisableSelection {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.m),
        ) {
            AxerHairline(Modifier.weight(1f))
            Text(
                if (divider.isLaunch) stringResource(Res.string.logs_app_started, divider.day) else divider.day,
                style = AxerDesign.type.caption,
                color = colors.inkMuted,
            )
            AxerHairline(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun LogRow(
    log: LogLine,
    columns: LogColumns,
    query: String,
    isSelected: Boolean,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
) {
    val colors = AxerDesign.colors
    val row = Modifier
        .fillMaxWidth()
        .drawBehind {
            if (isSelected) {
                drawRect(colors.accentSoft)
                drawRect(colors.accent, size = Size(2.dp.toPx(), size.height))
            }
            val inset = AxerSpace.l.toPx()
            drawRect(
                color = colors.line,
                topLeft = Offset(inset, size.height - 1.dp.toPx()),
                size = Size(size.width - inset, 1.dp.toPx()),
            )
        }
        .clickable(onClick = onClick)
        .padding(start = AxerSpace.l, end = AxerSpace.m, top = 5.dp, bottom = 6.dp)

    if (columns.tag != null) {
        Row(row) {
            LogOrigin(log, columns, query)
            LogMessage(log, query, isExpanded, onToggle, Modifier.weight(1f))
        }
    } else {
        Column(row) {
            Row(Modifier.fillMaxWidth()) { LogOrigin(log, columns, query) }
            LogMessage(log, query, isExpanded, onToggle, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LogOrigin(log: LogLine, columns: LogColumns, query: String) {
    val colors = AxerDesign.colors
    val style = AxerDesign.type.code
    val syntax = colors.syntax
    DisableSelection {
        Text(
            remember(log.time) { log.time.formateAsPreciseTime() },
            Modifier.width(columns.time),
            style = style, color = colors.inkFaint, maxLines = 1, softWrap = false,
        )
        Text(
            log.level.letter(),
            Modifier.width(columns.level),
            style = style.copy(fontWeight = FontWeight.SemiBold), color = colors.levelColor(log.level), maxLines = 1,
        )
        Text(
            remember(log.tag, query, syntax) { highlighted(log.tag.orEmpty(), query, syntax) },
            Modifier.width(columns.tag ?: Dp.Unspecified).padding(end = AxerSpace.m),
            style = style, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LogMessage(
    log: LogLine,
    query: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier,
) {
    val colors = AxerDesign.colors
    val syntax = colors.syntax
    val previewEnd = remember(log.message) { previewEnd(log.message) }
    val isLong = previewEnd < log.message.length
    val hasHiddenMatch = remember(log.message, query) {
        isLong && query.isNotBlank() && log.message.indexOf(query, previewEnd, ignoreCase = true) >= 0
    }
    val isShortened = isLong && !isExpanded && !hasHiddenMatch
    val text = remember(log.message, isShortened, query, syntax) {
        highlighted(if (isShortened) log.message.substring(0, previewEnd) else log.message, query, syntax)
    }
    Column(modifier) {
        Text(
            text,
            style = AxerDesign.type.code,
            color = when (log.level) {
                LogLevel.ERROR, LogLevel.ASSERT -> colors.danger
                else -> colors.ink
            },
        )
        if (isLong && !hasHiddenMatch) {
            DisableSelection {
                AxerTextButton(
                    text = stringResource(if (isExpanded) Res.string.less else Res.string.more),
                    onClick = onToggle,
                    color = colors.inkMuted,
                    modifier = Modifier.padding(top = AxerSpace.xxs).offset(x = -AxerSpace.s),
                )
            }
        }
    }
}

private const val PREVIEW_LINES = 8
private const val PREVIEW_CHARACTERS = 600

private fun previewEnd(message: String): Int {
    var end = -1
    var lines = 0
    while (lines < PREVIEW_LINES && end < message.length) {
        end = message.indexOf('\n', end + 1).let { if (it < 0) message.length else it }
        lines++
    }
    if (end > PREVIEW_CHARACTERS) end = PREVIEW_CHARACTERS
    val rest = message.length - end
    val isAlmostWhole = rest < PREVIEW_CHARACTERS / 4 && message.indexOf('\n', end + 1) < 0
    return when {
        isAlmostWhole -> message.length
        message[end - 1].isHighSurrogate() -> end - 1
        else -> end
    }
}

private fun highlighted(text: String, query: String, syntax: AxerSyntax): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        var at = text.indexOf(query, ignoreCase = true)
        while (at >= 0) {
            addStyle(SpanStyle(background = syntax.match, color = syntax.onMatch), at, at + query.length)
            at = text.indexOf(query, at + query.length, ignoreCase = true)
        }
    }
}
