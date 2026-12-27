package io.github.orioneee.internal.processors

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.SQLITE_OPEN_FULLMUTEX
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE
import androidx.sqlite.execSQL
import io.github.orioneee.AxerBundledSQLiteDriver
import io.github.orioneee.internal.domain.database.DatabaseWrapped
import io.github.orioneee.internal.domain.database.EditableRowItem
import io.github.orioneee.internal.domain.database.QueryResponse
import io.github.orioneee.internal.domain.database.RoomCell
import io.github.orioneee.internal.domain.database.RowItem
import io.github.orioneee.internal.domain.database.SQLiteColumnType
import io.github.orioneee.internal.domain.database.SchemaItem
import io.github.orioneee.internal.domain.database.Table
import io.github.orioneee.internal.room.HostConnection
import io.github.orioneee.internal.room.HostDatabases
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

internal class RawQueryResult(
    val response: QueryResponse,
    /** True when every statement only read data; such queries are re-run on changes. */
    val isReadOnly: Boolean,
)

/**
 * Database inspector over the host app's databases.
 *
 * - One connection per database file, opened with the plain bundled driver (so the
 *   inspector's own queries stay out of the "All queries" feed), without CREATE
 *   (a deleted database is not re-created), with `foreign_keys` and `busy_timeout`.
 * - Connections are not thread-safe: every operation runs under [mutex] on IO,
 *   never on the main thread.
 * - Identifiers are always quoted; databases are addressed by their full path.
 */
internal class RoomReader {
    val axerDriver = AxerBundledSQLiteDriver.instance
    private val connections = LinkedHashMap<String, SQLiteConnection>()
    private val openErrors = LinkedHashMap<String, String>()
    private val mutex = Mutex()

    private suspend fun <T> withDb(block: () -> T): T =
        mutex.withLock { withContext(Dispatchers.IO) { block() } }

    /** Closes all connections. Safe to call from any thread. */
    fun release() {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            mutex.withLock {
                connections.values.forEach { runCatching { it.close() } }
                connections.clear()
            }
        }
    }

    // region connections

    private fun refreshConnections() {
        val iterator = connections.entries.iterator()
        while (iterator.hasNext()) {
            val (file, connection) = iterator.next()
            if (!isAvailable(file)) {
                runCatching { connection.close() }
                iterator.remove()
            }
        }
        openErrors.clear()
        for (file in axerDriver.dbFiles) {
            if (file in connections || !isAvailable(file)) continue
            val connection = try {
                axerDriver.openForInspection(file, SQLITE_OPEN_READWRITE or SQLITE_OPEN_FULLMUTEX)
            } catch (e: Exception) {
                openErrors[file] = e.message ?: e.toString()
                continue
            }
            if (connection !is HostConnection) runCatching {
                connection.execSQL("PRAGMA foreign_keys = ON")
                connection.execSQL("PRAGMA busy_timeout = 3000")
            }
            connections[file] = connection
        }
    }

    private fun resolve(file: String): Pair<String, SQLiteConnection> {
        refreshConnections()
        connections[file]?.let { return file to it }
        // Older clients address a database by its display name.
        displayNames(connections.keys + openErrors.keys).entries.firstOrNull { it.value == file }?.let { (path, _) ->
            return path to (connections[path] ?: error(openErrors.getValue(path)))
        }
        val sameName = connections.keys.filter { displayName(it) == file }
        require(sameName.isEmpty()) { "Several databases are called '$file': ${sameName.joinToString()}" }
        throw NoSuchElementException("Database '$file' is not open")
    }

    private fun connection(file: String): SQLiteConnection = resolve(file).second

    private fun notifyChanged(file: String) {
        axerDriver._changeDataFlow.tryEmit(file)
    }

    // endregion

    suspend fun getTablesFromAllDatabase(): List<DatabaseWrapped> = withDb {
        refreshConnections()
        val names = displayNames(connections.keys + openErrors.keys)
        connections.map { (file, connection) ->
            val tables = runCatching { tables(connection) }
            DatabaseWrapped(
                tables = tables.getOrDefault(emptyList()),
                name = names.getValue(file),
                error = tables.exceptionOrNull()?.let { it.message ?: it.toString() },
            )
        } + openErrors.map { (file, error) ->
            DatabaseWrapped(tables = emptyList(), name = names.getValue(file), error = error)
        }
    }

    suspend fun getAllTables(file: String): List<Table> = withDb { tables(connection(file)) }

    suspend fun getTableSize(file: String, tableName: String): Int = withDb {
        count(connection(file), tableName)
    }

    suspend fun getColumnCount(file: String, tableName: String): Int = withDb {
        schema(connection(file), tableName).size
    }

    suspend fun getTableSchema(file: String, tableName: String): List<SchemaItem> = withDb {
        schema(connection(file), tableName)
    }

    suspend fun getTableContent(
        file: String,
        tableName: String,
        page: Int?,
        pageSize: Int?,
        sortColumn: String? = null,
        descending: Boolean = false,
    ): List<List<RoomCell?>> = withDb {
        val connection = connection(file)
        val order = sortColumn?.let { " ORDER BY ${quote(it)} ${if (descending) "DESC" else "ASC"}" } ?: ""
        val paged = page != null && pageSize != null
        // BLOBs are shown by size only: let SQLite compute it instead of copying the value out.
        val columns = schema(connection, tableName).joinToString { item ->
            val c = quote(item.name)
            "CASE WHEN typeof($c) = 'blob' THEN 'ByteArray(' || length($c) || ')' ELSE $c END AS $c"
        }.ifEmpty { "*" }
        val sql = "SELECT $columns FROM ${quote(tableName)}$order" + if (paged) " LIMIT ? OFFSET ?" else ""
        connection.prepare(sql).use { statement ->
            if (paged) {
                statement.bindLong(1, pageSize!!.toLong())
                statement.bindLong(2, (page!! * pageSize).toLong())
            }
            val columnCount = statement.getColumnCount()
            val result = mutableListOf<List<RoomCell?>>()
            while (statement.step()) {
                result += (0 until columnCount).map { statement.cell(it) }
            }
            result
        }
    }

    suspend fun clearTable(file: String, tableName: String) = withDb {
        val (path, connection) = resolve(file)
        connection.execSQL("DELETE FROM ${quote(tableName)}")
        notifyChanged(path)
    }

    suspend fun updateCell(file: String, tableName: String, editableItem: EditableRowItem) = withDb {
        val (path, connection) = resolve(file)
        val schema = editableItem.item.schema
        val column = schema[editableItem.selectedColumnIndex]
        val matcher = rowMatcher(tableName, schema, editableItem.item.cells)
        connection.prepare(
            "UPDATE ${quote(tableName)} SET ${quote(column.name)} = ? WHERE ${matcher.where}"
        ).use { statement ->
            statement.bindCell(1, editableItem.editedValue, column.type)
            matcher.bind(statement, 2)
            statement.step()
        }
        requireSingleChange(connection)
        notifyChanged(path)
    }

    suspend fun deleteRow(file: String, tableName: String, row: RowItem) = withDb {
        val (path, connection) = resolve(file)
        val matcher = rowMatcher(tableName, row.schema, row.cells)
        connection.prepare("DELETE FROM ${quote(tableName)} WHERE ${matcher.where}").use { statement ->
            matcher.bind(statement, 1)
            statement.step()
        }
        requireSingleChange(connection)
        notifyChanged(path)
    }

    /**
     * Runs every statement of [query]. The result is the last statement that
     * returned columns, or a "rows affected" table for pure writes. With
     * [readOnly] the query runs on a read-only connection, so no statement can
     * modify the database.
     */
    suspend fun executeRawQuery(
        file: String,
        query: String,
        readOnly: Boolean = false,
    ): RawQueryResult = withDb {
        val statements = splitStatements(query)
        require(statements.isNotEmpty()) { "Query is empty" }
        val (path, connection) = resolve(file)
        if (readOnly) {
            val readOnlyConnection = axerDriver.openForInspection(path, SQLITE_OPEN_READONLY)
            try {
                runStatements(readOnlyConnection, statements)
            } finally {
                readOnlyConnection.close()
            }
        } else {
            runWritable(path, connection, statements)
        }
    }

    /**
     * A script of several statements runs inside a savepoint, so it applies all or nothing.
     * Scripts that manage transactions themselves (or use VACUUM/ATTACH/PRAGMA, which cannot run
     * inside one) run as written; if they fail midway the app is still told about the rows that changed.
     */
    private fun runWritable(path: String, connection: SQLiteConnection, statements: List<String>): RawQueryResult {
        // On the app's own connection a savepoint would also roll back what the app wrote meanwhile.
        val atomic = statements.size > 1 && connection !is HostConnection &&
                statements.none { TRANSACTION_SENSITIVE.containsMatchIn(it) }
        if (atomic) {
            connection.execSQL("SAVEPOINT axer_script")
            val result = try {
                runStatements(connection, statements)
            } catch (e: Throwable) {
                runCatching { connection.execSQL("ROLLBACK TO axer_script") }
                runCatching { connection.execSQL("RELEASE axer_script") }
                throw e
            }
            connection.execSQL("RELEASE axer_script")
            return result.also { if (!it.isReadOnly) notifyChanged(path) }
        }
        val before = totalChanges(connection)
        try {
            return runStatements(connection, statements).also {
                check(connection is HostConnection || !connection.inTransaction()) { "The script did not end its transaction" }
                if (!it.isReadOnly) notifyChanged(path)
            }
        } catch (e: Throwable) {
            // A failed script must not leave its own BEGIN open: that would lock the app out of the database.
            val rolledBack = connection.inTransaction() && runCatching { connection.execSQL("ROLLBACK") }.isSuccess
            val changed = totalChanges(connection) - before
            if (changed > 0) notifyChanged(path)
            throw when {
                rolledBack -> IllegalStateException("${e.message}. The open transaction was rolled back.", e)
                changed > 0 -> IllegalStateException("${e.message}. Statements before it were already applied ($changed rows changed).", e)
                else -> e
            }
        }
    }

    // region helpers (called with the mutex held)

    private fun tables(connection: SQLiteConnection): List<Table> {
        val names = connection.prepare("SELECT name FROM sqlite_master WHERE type = 'table'").use {
            buildList { while (it.step()) add(it.getText(0)) }
        }
        return names.map { name ->
            val columns = runCatching { schema(connection, name) }.getOrDefault(emptyList())
            Table(
                name = name,
                rowCount = runCatching { count(connection, name) }.getOrDefault(0),
                columnCount = columns.size,
                columns = columns,
            )
        }
    }

    private fun count(connection: SQLiteConnection, tableName: String): Int =
        connection.prepare("SELECT COUNT(*) FROM ${quote(tableName)}").use {
            if (it.step()) it.getLong(0).toInt() else 0
        }

    private fun schema(connection: SQLiteConnection, tableName: String): List<SchemaItem> =
        connection.prepare("PRAGMA table_info(${quote(tableName)})").use { statement ->
            buildList {
                while (statement.step()) {
                    add(
                        SchemaItem(
                            name = statement.getText(1),
                            isPrimary = statement.getLong(5) > 0, // part of a (composite) primary key
                            isNullable = statement.getLong(3) == 0L,
                            type = affinityOf(if (statement.isNull(2)) "" else statement.getText(2)),
                            declaredType = if (statement.isNull(2)) "" else statement.getText(2),
                        )
                    )
                }
            }
        }

    private class RowMatcher(val where: String, val bind: (SQLiteStatement, Int) -> Unit)

    /** WHERE clause that targets exactly the given row. */
    private fun rowMatcher(tableName: String, schema: List<SchemaItem>, cells: List<RoomCell?>): RowMatcher {
        val keys = schema.withIndex().filter { it.value.isPrimary }
        val isKeyUnique = keys.isNotEmpty() && keys.none { cells.getOrNull(it.index) == null }
        val matchColumns = if (isKeyUnique) {
            require(keys.none { it.value.type == SQLiteColumnType.BLOB }) {
                "Rows with a BLOB primary key cannot be edited"
            }
            keys
        } else {
            // No usable primary key: match the whole row (BLOBs are not comparable here)
            // and target a single rowid of it.
            schema.withIndex().filter { it.value.type != SQLiteColumnType.BLOB }
                .also { require(it.isNotEmpty()) { "This row cannot be identified" } }
        }
        val condition = matchColumns.joinToString(" AND ") { "${quote(it.value.name)} IS ?" }
        val where = if (isKeyUnique) condition
        else "rowid = (SELECT rowid FROM ${quote(tableName)} WHERE $condition LIMIT 1)"
        return RowMatcher(where) { statement, start ->
            matchColumns.forEachIndexed { n, (index, item) ->
                statement.bindCell(start + n, cells.getOrNull(index), item.type)
            }
        }
    }

    private fun requireSingleChange(connection: SQLiteConnection) {
        val changes = connection.prepare("SELECT changes()").use { if (it.step()) it.getLong(0) else 0 }
        check(changes > 0) { "Row not found: it may have been changed or deleted" }
    }

    private fun totalChanges(connection: SQLiteConnection): Long =
        connection.prepare("SELECT total_changes()").use { if (it.step()) it.getLong(0) else 0 }

    private fun runStatements(connection: SQLiteConnection, statements: List<String>): RawQueryResult {
        val before = totalChanges(connection)
        var response: QueryResponse? = null
        var allReturnRows = true
        for (sql in statements) {
            connection.prepare(sql).use { statement ->
                val columnCount = statement.getColumnCount()
                if (columnCount == 0) {
                    allReturnRows = false
                    while (statement.step()) Unit
                    return@use
                }
                val types = arrayOfNulls<SQLiteColumnType>(columnCount)
                val rows = mutableListOf<List<RoomCell?>>()
                var isTruncated = false
                while (statement.step()) {
                    if (rows.size == MAX_RAW_QUERY_ROWS) {
                        isTruncated = true
                        break
                    }
                    rows += (0 until columnCount).map { i ->
                        if (types[i] == null || types[i] == SQLiteColumnType.NULL) {
                            types[i] = SQLiteColumnType.fromCode(statement.getColumnType(i))
                        }
                        statement.cell(i)
                    }
                }
                val schema = (0 until columnCount).map { i ->
                    SchemaItem(
                        name = statement.getColumnName(i),
                        isPrimary = false,
                        isNullable = true,
                        type = types[i] ?: SQLiteColumnType.NULL
                    )
                }
                response = QueryResponse(schema = schema, rows = rows.map { RowItem(schema, it) }, isTruncated = isTruncated)
            }
        }
        val changed = totalChanges(connection) - before
        val result = response ?: run {
            val schema = listOf(SchemaItem("rows affected", false, false, SQLiteColumnType.INTEGER))
            QueryResponse(schema, listOf(RowItem(schema, listOf(RoomCell(changed.toString())))))
        }
        return RawQueryResult(result, isReadOnly = allReturnRows && changed == 0L)
    }

    // endregion

    companion object {
        const val MAX_RAW_QUERY_ROWS = 5_000

        private val TRANSACTION_SENSITIVE = Regex(
            "^\\s*(BEGIN|COMMIT|END|ROLLBACK|SAVEPOINT|RELEASE|VACUUM|ATTACH|DETACH|PRAGMA)\\b",
            RegexOption.IGNORE_CASE,
        )

        private val CREATE_TRIGGER = Regex("^\\s*CREATE\\s+(TEMP\\s+|TEMPORARY\\s+)?TRIGGER\\b", RegexOption.IGNORE_CASE)
        private val TRIGGER_END = Regex(";\\s*END\\s*$", RegexOption.IGNORE_CASE)

        fun displayName(file: String): String = file.substringAfterLast('/').removeSuffix(".db")

        fun displayNames(files: Collection<String>): Map<String, String> =
            files.groupBy(::displayName).flatMap { (name, group) ->
                if (group.size == 1) return@flatMap listOf(group.single() to name)
                val folders = group.map { it.split('/').dropLast(1) }
                val depth = (1..folders.maxOf { it.size })
                    .firstOrNull { depth -> folders.distinctBy { it.takeLast(depth) }.size == group.size }
                group.mapIndexed { i, file ->
                    file to if (depth == null) file else "$name (${folders[i].takeLast(depth).joinToString("/")})"
                }
            }.toMap()

        private fun isAvailable(file: String) = file in HostDatabases || isInspectable(file) && fileExists(file)

        private fun isInspectable(file: String) = file.isNotBlank() && !file.contains(":memory:")

        private fun fileExists(file: String): Boolean =
            runCatching { SystemFileSystem.exists(Path(file)) }.getOrDefault(true)

        fun quote(identifier: String): String = "\"" + identifier.replace("\"", "\"\"") + "\""

        /** SQLite type affinity rules (https://sqlite.org/datatype3.html#determination_of_column_affinity). */
        fun affinityOf(declaredType: String): SQLiteColumnType {
            val type = declaredType.uppercase()
            return when {
                "INT" in type -> SQLiteColumnType.INTEGER
                "CHAR" in type || "CLOB" in type || "TEXT" in type -> SQLiteColumnType.TEXT
                "BLOB" in type || type.isBlank() -> SQLiteColumnType.BLOB
                "REAL" in type || "FLOA" in type || "DOUB" in type -> SQLiteColumnType.FLOAT
                else -> SQLiteColumnType.FLOAT // NUMERIC affinity
            }
        }

        /** Splits a script into statements (`;` outside quotes/comments). Triggers are kept whole. */
        fun splitStatements(query: String): List<String> {
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var quoteEnd: Char? = null
            var i = 0
            while (i < query.length) {
                val c = query[i]
                when {
                    quoteEnd != null -> {
                        current.append(c)
                        if (c == quoteEnd) quoteEnd = null
                    }

                    c == '\'' || c == '"' || c == '`' || c == '[' -> {
                        quoteEnd = if (c == '[') ']' else c
                        current.append(c)
                    }

                    c == '-' && query.getOrNull(i + 1) == '-' -> {
                        i = query.indexOf('\n', i).let { if (it == -1) query.length else it }
                        continue
                    }

                    c == '/' && query.getOrNull(i + 1) == '*' -> {
                        i = query.indexOf("*/", i + 2).let { if (it == -1) query.length else it + 2 }
                        current.append(' ')
                        continue
                    }

                    c == ';' && CREATE_TRIGGER.containsMatchIn(current) && !TRIGGER_END.containsMatchIn(current) ->
                        current.append(c)

                    c == ';' -> {
                        current.toString().trim().takeIf { it.isNotEmpty() }?.let(result::add)
                        current.clear()
                    }

                    else -> current.append(c)
                }
                i++
            }
            current.toString().trim().takeIf { it.isNotEmpty() }?.let(result::add)
            return result
        }
    }
}

private fun SQLiteStatement.cell(index: Int): RoomCell? = when (getColumnType(index)) {
    SQLiteColumnType.INTEGER.code -> RoomCell(getLong(index).toString())
    SQLiteColumnType.FLOAT.code -> RoomCell(getDouble(index).toString())
    SQLiteColumnType.TEXT.code -> RoomCell(getText(index))
    SQLiteColumnType.BLOB.code -> RoomCell("ByteArray(${getBlob(index).size})")
    else -> null
}

/** Binds a displayed cell value; numbers fall back to text if unparsable. */
private fun SQLiteStatement.bindCell(index: Int, cell: RoomCell?, type: SQLiteColumnType) {
    val value = cell?.value
    when {
        value == null -> bindNull(index)
        type == SQLiteColumnType.INTEGER -> value.toLongOrNull()?.let { bindLong(index, it) } ?: bindText(index, value)
        type == SQLiteColumnType.FLOAT && value.toLongOrNull() != null -> bindLong(index, value.toLong())
        type == SQLiteColumnType.FLOAT -> value.toDoubleOrNull()?.let { bindDouble(index, it) } ?: bindText(index, value)
        type == SQLiteColumnType.BLOB -> throw IllegalArgumentException("BLOB values cannot be edited")
        else -> bindText(index, value)
    }
}
