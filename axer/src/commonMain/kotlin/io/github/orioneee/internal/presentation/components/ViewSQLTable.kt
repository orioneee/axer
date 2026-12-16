package io.github.orioneee.internal.presentation.components

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FirstPage
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LastPage
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.close
import io.github.orioneee.axer.generated.resources.copy_value
import io.github.orioneee.axer.generated.resources.delete_row
import io.github.orioneee.axer.generated.resources.first_page
import io.github.orioneee.axer.generated.resources.last_page
import io.github.orioneee.axer.generated.resources.next_page
import io.github.orioneee.axer.generated.resources.nullable
import io.github.orioneee.axer.generated.resources.page_range
import io.github.orioneee.axer.generated.resources.previous_page
import io.github.orioneee.axer.generated.resources.primary_key
import io.github.orioneee.axer.generated.resources.save
import io.github.orioneee.axer.generated.resources.set_null
import io.github.orioneee.internal.domain.database.RowItem
import io.github.orioneee.internal.domain.database.SQLiteColumnType
import io.github.orioneee.internal.domain.database.SchemaItem
import io.github.orioneee.internal.domain.database.SortColumn
import io.github.orioneee.internal.extentions.formate
import io.github.orioneee.internal.presentation.design.AxerBadge
import io.github.orioneee.internal.presentation.design.AxerButton
import io.github.orioneee.internal.presentation.design.AxerButtonKind
import io.github.orioneee.internal.presentation.design.AxerCodeField
import io.github.orioneee.internal.presentation.design.AxerDesign
import io.github.orioneee.internal.presentation.design.AxerHairline
import io.github.orioneee.internal.presentation.design.AxerIconButton
import io.github.orioneee.internal.presentation.design.AxerRadius
import io.github.orioneee.internal.presentation.design.AxerSpace
import io.github.orioneee.internal.presentation.design.AxerSpinner
import io.github.orioneee.internal.presentation.design.AxerTextButton
import io.github.orioneee.internal.presentation.screens.database.TableDetailsViewModel
import org.jetbrains.compose.resources.stringResource

private val HeaderHeight = 44.dp
private val RowHeight = 32.dp
private val CellPadding = 10.dp
private val MinColumn = 72.dp
private val MaxColumn = 320.dp
private const val MeasureChars = 48

private fun RowItem.text(column: Int): String? = cells.getOrNull(column)?.value

private fun SchemaItem.isNumeric(): Boolean =
    type == SQLiteColumnType.INTEGER || type == SQLiteColumnType.FLOAT

/**
 * Spreadsheet view of one page of rows: sticky header with column types,
 * row numbers, numbers right-aligned, NULL set apart from text. Columns size
 * to their content within [MinColumn]..[MaxColumn].
 */
@Composable
internal fun SqlGrid(
    schema: List<SchemaItem>,
    rows: List<RowItem>,
    sortColumn: SortColumn?,
    onSort: (SchemaItem) -> Unit,
    selectedRow: RowItem?,
    selectedColumn: Int?,
    onCellClick: (row: RowItem, column: Int) -> Unit,
    firstRowNumber: Int,
    modifier: Modifier = Modifier,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val columnWidths: List<Dp> = remember(schema, rows, type, density) {
        schema.mapIndexed { index, item ->
            val header = maxOf(
                measurer.measure(item.name, type.label).size.width,
                measurer.measure(item.type.textName, type.caption).size.width,
            )
            val cells = rows.maxOfOrNull { row ->
                val text = (row.text(index) ?: "NULL").lineSequence().first().take(MeasureChars)
                measurer.measure(text, type.code, maxLines = 1).size.width
            } ?: 0
            val icons = (if (item.isPrimary) 16.dp else 0.dp) + 18.dp
            with(density) {
                (maxOf(header, cells).toDp() + CellPadding * 2 + icons).coerceIn(MinColumn, MaxColumn)
            }
        }
    }
    val gutterWidth = remember(rows.size, firstRowNumber, type, density) {
        val widest = measurer.measure((firstRowNumber + rows.size).toString(), type.numeric).size.width
        with(density) { max(widest.toDp() + CellPadding * 2, 40.dp) }
    }
    val horizontal = rememberScrollState()
    val vertical = rememberScrollState()
    BoxWithConstraints(modifier.fillMaxSize()) {
        val contentWidth = gutterWidth + columnWidths.fold(0.dp) { acc, w -> acc + w }
        val gridWidth = max(contentWidth, maxWidth)
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .horizontalScroll(horizontal)
                .width(gridWidth)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HeaderHeight)
                    .background(colors.surfaceRaised)
                    .bottomLine(colors.lineStrong),
            ) {
                Box(Modifier.width(gutterWidth).fillMaxHeight().endLine(colors.line))
                schema.forEachIndexed { index, item ->
                    val sorted = sortColumn?.schemaItem?.name == item.name
                    HeaderCell(
                        item = item,
                        width = columnWidths[index],
                        sorted = sorted,
                        descending = sorted && sortColumn?.isDescending == true,
                        onClick = { onSort(item) },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(vertical)
            ) {
                rows.forEachIndexed { rowIndex, row ->
                    val isRowSelected = selectedRow == row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(RowHeight)
                            .background(if (isRowSelected) colors.surfaceRaised else colors.surface)
                            .bottomLine(colors.line),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(gutterWidth)
                                .fillMaxHeight()
                                .endLine(colors.line)
                                .padding(horizontal = CellPadding),
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Text(
                                text = (firstRowNumber + rowIndex).toString(),
                                style = type.numeric,
                                color = colors.inkFaint,
                                maxLines = 1,
                            )
                        }
                        schema.forEachIndexed { column, item ->
                            val value = row.text(column)
                            GridCell(
                                text = value,
                                width = columnWidths[column],
                                alignEnd = item.isNumeric() && value != null,
                                selected = isRowSelected && selectedColumn == column,
                                onClick = { onCellClick(row, column) },
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            PlatformHorizontalScrollBar(horizontal)
        }
    }
}

private fun Modifier.bottomLine(color: androidx.compose.ui.graphics.Color) = drawBehind {
    val y = size.height - 0.5.dp.toPx()
    drawLine(color, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
}

private fun Modifier.endLine(color: androidx.compose.ui.graphics.Color) = drawBehind {
    val x = size.width - 0.5.dp.toPx()
    drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
}

@Composable
private fun HeaderCell(
    item: SchemaItem,
    width: Dp,
    sorted: Boolean,
    descending: Boolean,
    onClick: () -> Unit,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    Row(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .endLine(colors.line)
            .clickable(onClick = onClick)
            .padding(horizontal = CellPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AxerSpace.xs),
    ) {
        if (item.isPrimary) {
            Icon(
                imageVector = Icons.Outlined.Key,
                contentDescription = stringResource(Res.string.primary_key),
                tint = colors.warning,
                modifier = Modifier.size(12.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = type.label,
                color = if (sorted) colors.accent else colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.type.textName,
                style = type.caption,
                color = colors.inkFaint,
                maxLines = 1,
            )
        }
        if (sorted) {
            Icon(
                imageVector = if (descending) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
private fun GridCell(
    text: String?,
    width: Dp,
    alignEnd: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AxerDesign.colors
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .then(
                if (selected) {
                    Modifier
                        .background(colors.accentSoft)
                        .border(1.5.dp, colors.accent)
                } else {
                    Modifier.endLine(colors.line)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = CellPadding),
        contentAlignment = if (alignEnd) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Text(
            text = text?.lineSequence()?.first() ?: "NULL",
            style = AxerDesign.type.code,
            color = if (text == null) colors.inkFaint else colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Footer: which rows are shown and page controls. */
@Composable
internal fun PaginationUI(
    totalItems: Int,
    page: Int,
    currentItemsSize: Int,
    onSetPage: (Int) -> Unit
) {
    val pageSize = TableDetailsViewModel.PAGE_SIZE
    val first = page * pageSize
    val last = first + currentItemsSize - 1
    val canGoBack = page > 0
    val canGoForward = (page + 1) * pageSize < totalItems
    val lastPage = ((totalItems - 1).coerceAtLeast(0)) / pageSize
    val animatedTotal by animateIntAsState(totalItems, label = "rowCount")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .padding(start = AxerSpace.l, end = AxerSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (currentItemsSize == 0) {
                animatedTotal.formate()
            } else {
                stringResource(
                    Res.string.page_range,
                    (first + 1).formate(),
                    (last + 1).formate(),
                    animatedTotal.formate(),
                )
            },
            style = AxerDesign.type.numeric,
            color = AxerDesign.colors.inkMuted,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        AxerIconButton(
            icon = Icons.Outlined.FirstPage,
            label = stringResource(Res.string.first_page),
            onClick = { onSetPage(0) },
            enabled = canGoBack,
        )
        AxerIconButton(
            icon = Icons.Outlined.ChevronLeft,
            label = stringResource(Res.string.previous_page),
            onClick = { onSetPage((page - 1).coerceAtLeast(0)) },
            enabled = canGoBack,
        )
        AxerIconButton(
            icon = Icons.Outlined.ChevronRight,
            label = stringResource(Res.string.next_page),
            onClick = { onSetPage(page + 1) },
            enabled = canGoForward,
        )
        AxerIconButton(
            icon = Icons.Outlined.LastPage,
            label = stringResource(Res.string.last_page),
            onClick = { onSetPage(lastPage) },
            enabled = canGoForward,
        )
    }
}

/**
 * Docked panel for the selected cell: full value, column facts, and what can
 * be done with it. Read-only when [editable] is false (query results, keys).
 */
@Composable
internal fun CellInspector(
    column: SchemaItem,
    value: String?,
    editable: Boolean,
    busy: Boolean,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onSetNull: () -> Unit,
    onDeleteRow: (() -> Unit)?,
    onClose: () -> Unit,
) {
    val colors = AxerDesign.colors
    val type = AxerDesign.type
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
    ) {
        AxerHairline(color = colors.lineStrong)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(start = AxerSpace.l, end = AxerSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
        ) {
            Text(
                text = column.name,
                style = type.protocol,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            AxerBadge(text = column.type.textName, color = colors.inkMuted)
            if (column.isPrimary) {
                AxerBadge(text = stringResource(Res.string.primary_key), color = colors.warning)
            }
            if (column.isNullable) {
                AxerBadge(text = stringResource(Res.string.nullable), color = colors.inkFaint)
            }
            Spacer(Modifier.weight(1f))
            if (busy) AxerSpinner(size = 14)
            AxerIconButton(
                icon = Icons.Outlined.ContentCopy,
                label = stringResource(Res.string.copy_value),
                onClick = { clipboard.setText(AnnotatedString(value ?: "NULL")) },
            )
            AxerIconButton(
                icon = Icons.Outlined.Close,
                label = stringResource(Res.string.close),
                onClick = onClose,
            )
        }
        if (editable) {
            AxerCodeField(
                value = value.orEmpty(),
                onValueChange = onValueChange,
                placeholder = "NULL",
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp, max = 160.dp)
                    .padding(horizontal = AxerSpace.l),
            )
        } else {
            val shape = RoundedCornerShape(AxerRadius.m)
            SelectionContainer(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AxerSpace.l)
                    .clip(shape)
                    .background(colors.surfaceRaised)
                    .heightIn(max = 160.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = value ?: "NULL",
                    style = type.code,
                    color = if (value == null) colors.inkFaint else colors.ink,
                    modifier = Modifier.padding(horizontal = AxerSpace.m, vertical = 10.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AxerSpace.l, vertical = AxerSpace.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AxerSpace.s),
        ) {
            if (onDeleteRow != null) {
                AxerTextButton(
                    text = stringResource(Res.string.delete_row),
                    onClick = onDeleteRow,
                    color = colors.danger,
                )
            }
            Spacer(Modifier.weight(1f))
            if (editable) {
                if (column.isNullable) {
                    AxerButton(
                        text = stringResource(Res.string.set_null),
                        onClick = onSetNull,
                        enabled = !busy,
                    )
                }
                AxerButton(
                    text = stringResource(Res.string.save),
                    onClick = onSave,
                    kind = AxerButtonKind.Primary,
                    enabled = !busy,
                )
            }
        }
    }
}
