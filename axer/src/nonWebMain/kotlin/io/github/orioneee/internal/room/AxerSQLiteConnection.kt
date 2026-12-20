package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import io.github.orioneee.internal.domain.database.SqlQuery
import kotlin.concurrent.Volatile

internal class AxerSQLiteConnection(
    private val connection: SQLiteConnection,
    private val isQueryLogEnabled: () -> Boolean,
    private val onQuery: (SqlQuery) -> Unit,
    private val onChangeData: () -> Unit,
) : SQLiteConnection {

    /** Written, but not reported yet: other connections see it only after the commit. */
    @Volatile
    private var hasUnreportedChanges = false

    // Change detection and query logging happen per execution in the statement
    // (not here): Room reuses cached statements without re-preparing them.
    private val transactions = SqlTransactionTracker()

    override fun prepare(sql: String): SQLiteStatement = AxerSqlStatement(
        originalStatement = connection.prepare(sql),
        sql = sql,
        isQueryLogEnabled = isQueryLogEnabled,
        onQuery = onQuery,
        transactions = transactions,
        onWrite = { hasUnreportedChanges = true },
        onFinished = ::reportCommittedChanges,
    )

    private fun reportCommittedChanges() {
        if (!hasUnreportedChanges || connection.inTransaction()) return
        hasUnreportedChanges = false
        onChangeData()
    }

    override fun inTransaction(): Boolean = connection.inTransaction()

    override fun close() {
        // Statements closed after this must not ask a closed connection about its transaction.
        hasUnreportedChanges = false
        connection.close()
    }
}
