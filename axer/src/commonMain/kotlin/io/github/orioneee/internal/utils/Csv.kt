package io.github.orioneee.internal.utils

import io.github.orioneee.internal.domain.database.QueryResponse

internal fun QueryResponse.toCsv(): String = buildString {
    appendCsvRow(schema.map { it.name })
    rows.forEach { row -> appendCsvRow(row.cells.map { it?.value }) }
}

private fun StringBuilder.appendCsvRow(values: List<String?>) {
    values.joinTo(this, ",") { value ->
        when {
            value == null -> ""
            value.any { it == ',' || it == '"' || it == '\n' || it == '\r' } -> "\"${value.replace("\"", "\"\"")}\""
            else -> value
        }
    }
    append("\r\n")
}
