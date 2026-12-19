package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import io.github.orioneee.AxerBundledSQLiteDriver
import io.github.orioneee.internal.domain.database.SQLiteColumnType
import io.github.orioneee.internal.ingest.IngestedDatabase
import io.github.orioneee.internal.ingest.IngestedRows
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Databases only the host can query, because it opens them with its own copy of SQLite or with a key.
 * The inspector's statements run on the host's connection, so nothing here may change its state.
 */
internal object HostDatabases {
    private val databases = MutableStateFlow<Map<String, IngestedDatabase>>(emptyMap())

    /** Registering a name again replaces the database: the host has reopened it. */
    fun register(name: String, database: IngestedDatabase) {
        databases.update { it + (name to database) }
        AxerBundledSQLiteDriver.instance.register(name) { _, flags ->
            HostConnection(name, isReadOnly = flags and SQLITE_OPEN_READONLY != 0)
        }
    }

    fun onChanged(name: String) {
        AxerBundledSQLiteDriver.instance._changeDataFlow.tryEmit(name)
    }

    operator fun contains(name: String) = name in databases.value

    fun execute(name: String, sql: String, arguments: List<Any?>): IngestedRows {
        val database = databases.value[name] ?: throw SQLiteException("The app has closed '$name'")
        return database.execute(sql, arguments)
    }
}

internal class HostConnection(private val name: String, private val isReadOnly: Boolean) : SQLiteConnection {
    override fun prepare(sql: String): SQLiteStatement {
        if (TRANSACTION.containsMatchIn(sql)) {
            throw SQLiteException("Transactions can't be controlled here: this is the app's own connection")
        }
        if (isReadOnly && !isReadOnlyStatement(sql)) throw SQLiteException("Only reading is allowed")
        return HostStatement(name, sql)
    }

    override fun inTransaction() = false
    override fun close() = Unit

    internal companion object {
        private val TRANSACTION = Regex("^\\s*(BEGIN|COMMIT|END|ROLLBACK|SAVEPOINT|RELEASE)\\b", RegexOption.IGNORE_CASE)
        private val READ = Regex("^\\s*(SELECT|VALUES|EXPLAIN)\\b", RegexOption.IGNORE_CASE)
        private val READ_WITH = Regex("^\\s*WITH\\b", RegexOption.IGNORE_CASE)
        private val WRITE = Regex("\\b(INSERT|UPDATE|DELETE|REPLACE)\\b", RegexOption.IGNORE_CASE)

        // Other pragmas can change the connection even without "=".
        private val READ_PRAGMA = Regex(
            "^\\s*PRAGMA\\s+(\\w+\\.)?(table_info|table_xinfo|table_list|index_list|index_info|index_xinfo|foreign_key_list|database_list)\\b",
            RegexOption.IGNORE_CASE,
        )

        /** There is no read-only connection to rely on, so what can't be told to be a read is refused. */
        fun isReadOnlyStatement(sql: String): Boolean =
            READ.containsMatchIn(sql) || READ_PRAGMA.containsMatchIn(sql) ||
                    READ_WITH.containsMatchIn(sql) && !WRITE.containsMatchIn(sql)
    }
}

/** The host returns all rows at once, so the statement runs when its first result is needed. */
private class HostStatement(private val name: String, private val sql: String) : SQLiteStatement {
    private val arguments = mutableListOf<Any?>()
    private var result: IngestedRows? = null
    private var row = -1

    private fun result(): IngestedRows =
        result ?: HostDatabases.execute(name, sql, arguments.toList()).also { result = it }

    private fun bind(index: Int, value: Any?) {
        while (arguments.size < index) arguments += null
        arguments[index - 1] = value
    }

    override fun bindBlob(index: Int, value: ByteArray) = bind(index, value)
    override fun bindDouble(index: Int, value: Double) = bind(index, value)
    override fun bindLong(index: Int, value: Long) = bind(index, value)
    override fun bindText(index: Int, value: String) = bind(index, value)
    override fun bindNull(index: Int) = bind(index, null)

    private fun value(index: Int): Any? = result().rows[row][index]

    override fun getBlob(index: Int): ByteArray = value(index) as? ByteArray ?: ByteArray(0)
    override fun getDouble(index: Int): Double = (value(index) as? Number)?.toDouble() ?: 0.0
    override fun getLong(index: Int): Long = when (val value = value(index)) {
        is Number -> value.toLong()
        is Boolean -> if (value) 1 else 0
        else -> 0
    }

    override fun getText(index: Int): String = value(index)?.toString().orEmpty()
    override fun isNull(index: Int): Boolean = value(index) == null
    override fun getColumnCount(): Int = result().columns.size
    override fun getColumnName(index: Int): String = result().columns[index]
    override fun getColumnType(index: Int): Int = when (value(index)) {
        null -> SQLiteColumnType.NULL
        is Double, is Float -> SQLiteColumnType.FLOAT
        is Number, is Boolean -> SQLiteColumnType.INTEGER
        is ByteArray -> SQLiteColumnType.BLOB
        else -> SQLiteColumnType.TEXT
    }.code

    override fun step(): Boolean {
        if (row + 1 >= result().rows.size) return false
        row++
        return true
    }

    override fun reset() {
        result = null
        row = -1
    }

    override fun clearBindings() = arguments.clear()
    override fun close() = Unit
}
