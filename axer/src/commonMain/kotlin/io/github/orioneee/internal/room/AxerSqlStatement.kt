package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteStatement

private val WRITE_PREFIXES = listOf("INSERT", "UPDATE", "DELETE", "REPLACE", "CREATE", "DROP", "ALTER")

internal fun String.isWriteStatement(): Boolean {
    val head = trimStart().take(7).uppercase()
    return WRITE_PREFIXES.any { head.startsWith(it) }
}

private object BoundNull

/**
 * Wraps a statement of the host app's database.
 *
 * Room 2.8 caches prepared statements and reuses them via `reset()` /
 * `clearBindings()` instead of `close()`, so everything here is tracked per
 * execution: the first `step()` of an execution reports it, `reset()` starts a
 * new one. Bound values are kept as references and the SQL text is only
 * rendered when somebody listens to the query feed.
 */
internal class AxerSqlStatement(
    private val originalStatement: SQLiteStatement,
    private val sql: String,
    private val isQueryLogEnabled: () -> Boolean,
    private val onQuery: (String) -> Unit,
    private val onChangeData: (String) -> Unit,
) : SQLiteStatement by originalStatement {
    private val isWrite = sql.isWriteStatement()
    private val bindings = HashMap<Int, Any>()
    private var executionReported = false

    override fun bindBlob(index: Int, value: ByteArray) {
        originalStatement.bindBlob(index, value)
        bindings[index] = value
    }

    override fun bindDouble(index: Int, value: Double) {
        originalStatement.bindDouble(index, value)
        bindings[index] = value
    }

    override fun bindLong(index: Int, value: Long) {
        originalStatement.bindLong(index, value)
        bindings[index] = value
    }

    override fun bindText(index: Int, value: String) {
        originalStatement.bindText(index, value)
        bindings[index] = value
    }

    override fun bindNull(index: Int) {
        originalStatement.bindNull(index)
        bindings[index] = BoundNull
    }

    override fun clearBindings() {
        originalStatement.clearBindings()
        bindings.clear()
    }

    override fun reset() {
        originalStatement.reset()
        executionReported = false
    }

    override fun step(): Boolean {
        val hasRow = originalStatement.step()
        if (!executionReported) {
            executionReported = true
            if (isWrite) onChangeData(sql)
            if (isQueryLogEnabled()) onQuery(render())
        }
        return hasRow
    }

    /** Substitutes `?` / `?NNN` placeholders outside of string literals with the bound values. */
    private fun render(): String {
        if (bindings.isEmpty()) return sql
        val out = StringBuilder(sql.length + 16)
        var position = 0
        var inQuote: Char? = null
        var i = 0
        while (i < sql.length) {
            val c = sql[i]
            when {
                inQuote != null -> {
                    if (c == inQuote) inQuote = null
                    out.append(c)
                }

                c == '\'' || c == '"' || c == '`' -> {
                    inQuote = c
                    out.append(c)
                }

                c == '?' -> {
                    var end = i + 1
                    while (end < sql.length && sql[end].isDigit()) end++
                    val index = if (end > i + 1) sql.substring(i + 1, end).toInt() else ++position
                    out.append(bindings[index]?.let(::literal) ?: sql.substring(i, end))
                    i = end
                    continue
                }

                else -> out.append(c)
            }
            i++
        }
        return out.toString()
    }

    private fun literal(value: Any): String = when (value) {
        BoundNull -> "NULL"
        is String -> "'${value.replace("'", "''")}'"
        is ByteArray -> "X'…' /* ${value.size} bytes */"
        else -> value.toString()
    }
}
