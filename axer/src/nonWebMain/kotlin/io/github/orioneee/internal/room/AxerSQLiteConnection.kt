package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

internal class AxerSQLiteConnection(
    private val connection: SQLiteConnection,
    private val isQueryLogEnabled: () -> Boolean,
    private val onQuery: (String) -> Unit,
    private val onChangeData: (String) -> Unit,
) : SQLiteConnection {

    // Change detection and query logging happen per execution in the statement
    // (not here): Room reuses cached statements without re-preparing them.
    override fun prepare(sql: String): SQLiteStatement = AxerSqlStatement(
        originalStatement = connection.prepare(sql),
        sql = sql,
        isQueryLogEnabled = isQueryLogEnabled,
        onQuery = onQuery,
        onChangeData = onChangeData,
    )

    override fun inTransaction(): Boolean = connection.inTransaction()

    override fun close() = connection.close()
}
