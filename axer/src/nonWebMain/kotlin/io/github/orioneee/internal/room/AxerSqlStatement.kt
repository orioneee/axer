package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteStatement
import io.github.orioneee.internal.domain.database.SqlQuery

private val WRITE_PREFIXES = listOf("INSERT", "UPDATE", "DELETE", "REPLACE", "CREATE", "DROP", "ALTER")
private val WRITE_AFTER_WITH = Regex("\\b(INSERT|UPDATE|DELETE|REPLACE)\\b", RegexOption.IGNORE_CASE)

internal fun String.isWriteStatement(): Boolean {
    val head = trimStart().take(7).uppercase()
    return WRITE_PREFIXES.any { head.startsWith(it) } ||
            head.startsWith("WITH") && WRITE_AFTER_WITH.containsMatchIn(this)
}

internal object BoundNull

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
    private val onQuery: (SqlQuery) -> Unit,
    private val transactions: SqlTransactionTracker,
    private val onWrite: () -> Unit,
    /** The execution is over: outside a transaction its changes are committed. */
    private val onFinished: () -> Unit,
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
        onFinished()
    }

    override fun close() {
        originalStatement.close()
        onFinished()
    }

    override fun step(): Boolean {
        val hasRow = try {
            originalStatement.step()
        } finally {
            // A failed statement is reported too.
            if (!executionReported) {
                executionReported = true
                if (isWrite) onWrite()
                val transaction = transactions.track(sql)
                if (isQueryLogEnabled()) onQuery(SqlQuery(renderSql(sql) { bindings[it] }, transaction))
            }
        }
        if (!hasRow) onFinished()
        return hasRow
    }
}

internal fun renderSql(sql: String, argument: (Int) -> Any?): String {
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
                out.append(argument(index)?.let(::sqlLiteral) ?: sql.substring(i, end))
                i = end
                continue
            }

            else -> out.append(c)
        }
        i++
    }
    return out.toString()
}

private fun sqlLiteral(value: Any): String = when (value) {
    BoundNull -> "NULL"
    is String -> "'${value.replace("'", "''")}'"
    is ByteArray -> "X'…' /* ${value.size} bytes */"
    is Boolean -> if (value) "1" else "0"
    else -> value.toString()
}
