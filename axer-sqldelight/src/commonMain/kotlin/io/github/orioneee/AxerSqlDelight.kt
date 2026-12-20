package io.github.orioneee

import app.cash.sqldelight.Transacter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

fun SqlDriver.withAxer(): SqlDriver = this as? AxerSqlDriver ?: AxerSqlDriver(this)

@OptIn(ExperimentalUuidApi::class)
private class AxerSqlDriver(private val delegate: SqlDriver) : SqlDriver by delegate {
    private val database = Uuid.random().toString()

    override fun execute(
        identifier: Int?,
        sql: String,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<Long> = logged(sql) { arguments ->
        delegate.execute(identifier, sql, parameters, arguments.wrap(binders))
    }

    override fun <R> executeQuery(
        identifier: Int?,
        sql: String,
        mapper: (SqlCursor) -> QueryResult<R>,
        parameters: Int,
        binders: (SqlPreparedStatement.() -> Unit)?,
    ): QueryResult<R> = logged(sql) { arguments ->
        delegate.executeQuery(identifier, sql, mapper, parameters, arguments.wrap(binders))
    }

    override fun newTransaction(): QueryResult<Transacter.Transaction> {
        if (delegate.currentTransaction() != null) return delegate.newTransaction()
        log("BEGIN", emptyList())
        return when (val result = delegate.newTransaction()) {
            is QueryResult.Value -> result.also { track(it.value) }
            is QueryResult.AsyncValue -> QueryResult.AsyncValue { result.await().also(::track) }
        }
    }

    private fun track(transaction: Transacter.Transaction) {
        transaction.afterCommit { log("COMMIT", emptyList()) }
        transaction.afterRollback { log("ROLLBACK", emptyList()) }
    }

    private fun <T> logged(sql: String, run: (BoundArguments) -> QueryResult<T>): QueryResult<T> {
        val arguments = BoundArguments()
        val result = try {
            run(arguments)
        } catch (t: Throwable) {
            log(sql, arguments.values())
            throw t
        }
        return when (result) {
            is QueryResult.Value -> result.also { log(sql, arguments.values()) }
            is QueryResult.AsyncValue -> QueryResult.AsyncValue {
                try {
                    result.await()
                } finally {
                    log(sql, arguments.values())
                }
            }
        }
    }

    private fun log(sql: String, arguments: List<Any?>) {
        runCatching { Axer.logSqlQuery(sql, arguments, database) }
    }
}

private class BoundArguments {
    private val bound = HashMap<Int, Any?>()

    fun values(): List<Any?> {
        val last = bound.keys.maxOrNull() ?: return emptyList()
        return (0..last).map { bound[it] }
    }

    fun wrap(binders: (SqlPreparedStatement.() -> Unit)?): (SqlPreparedStatement.() -> Unit)? =
        binders?.let { original ->
            {
                bound.clear()
                original(RecordingStatement(this, bound))
            }
        }
}

private class RecordingStatement(
    private val delegate: SqlPreparedStatement,
    private val bound: MutableMap<Int, Any?>,
) : SqlPreparedStatement {
    override fun bindBytes(index: Int, bytes: ByteArray?) {
        bound[index] = bytes
        delegate.bindBytes(index, bytes)
    }

    override fun bindLong(index: Int, long: Long?) {
        bound[index] = long
        delegate.bindLong(index, long)
    }

    override fun bindDouble(index: Int, double: Double?) {
        bound[index] = double
        delegate.bindDouble(index, double)
    }

    override fun bindString(index: Int, string: String?) {
        bound[index] = string
        delegate.bindString(index, string)
    }

    override fun bindBoolean(index: Int, boolean: Boolean?) {
        bound[index] = boolean
        delegate.bindBoolean(index, boolean)
    }
}
