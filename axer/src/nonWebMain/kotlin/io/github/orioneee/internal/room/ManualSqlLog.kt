package io.github.orioneee.internal.room

import io.github.orioneee.AxerBundledSQLiteDriver
import io.github.orioneee.internal.domain.database.SqlQuery
import io.github.orioneee.internal.domain.database.SqlTransactionEnd
import io.github.orioneee.internal.utils.AxerLock
import io.github.orioneee.internal.utils.withLock

internal object ManualSqlLog {
    private val lock = AxerLock()
    private val trackers = HashMap<String, SqlTransactionTracker>()

    fun log(database: String, sql: String, arguments: List<Any?>, commitNeedsSuccess: Boolean = false) {
        val transaction = lock.withLock {
            trackers.getOrPut(database) { SqlTransactionTracker(commitNeedsSuccess) }.track(sql)
        }
        val driver = AxerBundledSQLiteDriver.instance
        if (sql.isWriteStatement() || transaction?.end == SqlTransactionEnd.COMMIT) {
            driver._changeDataFlow.tryEmit(database)
        }
        if (driver.allQueryFlow.subscriptionCount.value == 0) return
        val rendered = renderSql(sql) { index ->
            if (index in 1..arguments.size) arguments[index - 1] ?: BoundNull else null
        }
        driver.allQueryFlow.tryEmit(SqlQuery(rendered, transaction))
    }
}
