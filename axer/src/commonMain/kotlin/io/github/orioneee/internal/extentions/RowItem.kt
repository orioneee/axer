package io.github.orioneee.internal.extentions

import io.github.orioneee.internal.domain.database.RowItem
import io.github.orioneee.internal.domain.database.SQLiteColumnType
import io.github.orioneee.internal.domain.database.SortColumn
import io.github.orioneee.internal.presentation.screens.database.TableDetailsViewModel

internal fun List<RowItem>.sortBySortingItemAndChunck(
    sortColumn: SortColumn?,
    pageSize: Int = TableDetailsViewModel.PAGE_SIZE
) = sortBySortingItem(sortColumn).chunked(pageSize)


internal fun List<RowItem>.sortBySortingItem(
    sortColumn: SortColumn?,
): List<RowItem> {
    val schema = firstOrNull()?.schema ?: return this
    val index = schema.indexOfFirst { it.name == sortColumn?.schemaItem?.name }
    if (sortColumn == null || index == -1) return this
    val type = schema[index].type
    val isNumeric = type == SQLiteColumnType.INTEGER || type == SQLiteColumnType.FLOAT
    val sorted = map { CellKey(it.cells.getOrNull(index)?.value, isNumeric) to it }
    val order = if (sortColumn.isDescending) CELL_ORDER.reversed() else CELL_ORDER
    return sorted.sortedWith { a, b -> order.compare(a.first, b.first) }.map { it.second }
}

private val CELL_ORDER = compareBy<CellKey>({ it.rank }, { it.number }, { it.long }, { it.text })

private class CellKey(val text: String?, isNumeric: Boolean) {
    val number: Double? = if (isNumeric) text?.toDoubleOrNull() else null
    val long: Long? = if (isNumeric) text?.toLongOrNull() else null
    val rank: Int = if (text == null) 0 else if (number != null) 1 else 2
}
