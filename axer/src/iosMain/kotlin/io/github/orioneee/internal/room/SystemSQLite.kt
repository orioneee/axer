@file:OptIn(ExperimentalForeignApi::class)

package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.COpaquePointerVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cstr
import kotlinx.cinterop.invoke
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.posix.RTLD_LAZY
import platform.posix.dlopen
import platform.posix.dlsym

private typealias Handle = COpaquePointer

private const val SQLITE_OK = 0
private const val SQLITE_ROW = 100
private const val SQLITE_DONE = 101
private const val SQLITE_NULL = 5

/** Tells SQLite to copy a bound value before returning. */
private val SQLITE_TRANSIENT: COpaquePointer? = (-1L).toCPointer<ByteVar>()

/**
 * The SQLite that ships with iOS, loaded by path: Axer links its own copy with the same symbol names.
 *
 * A database the host has open must be read through the copy the host uses. SQLite keeps track of the
 * file locks of a process itself, so a second copy would drop the host's locks and could corrupt the file.
 */
internal object SystemSQLite {
    private val library = dlopen("/usr/lib/libsqlite3.dylib", RTLD_LAZY)

    private fun <T : Function<*>> function(name: String): CPointer<CFunction<T>> =
        checkNotNull(dlsym(library, name)) { "$name is missing in the system SQLite" }.reinterpret()

    private val openV2 = function<(CPointer<ByteVar>?, CPointer<COpaquePointerVar>?, Int, CPointer<ByteVar>?) -> Int>("sqlite3_open_v2")
    private val prepareV2 = function<(Handle?, CPointer<ByteVar>?, Int, CPointer<COpaquePointerVar>?, COpaquePointer?) -> Int>("sqlite3_prepare_v2")
    private val errmsg = function<(Handle?) -> CPointer<ByteVar>?>("sqlite3_errmsg")
    val closeV2 = function<(Handle?) -> Int>("sqlite3_close_v2")
    val getAutocommit = function<(Handle?) -> Int>("sqlite3_get_autocommit")

    val step = function<(Handle?) -> Int>("sqlite3_step")
    val reset = function<(Handle?) -> Int>("sqlite3_reset")
    val finalize = function<(Handle?) -> Int>("sqlite3_finalize")
    val clearBindings = function<(Handle?) -> Int>("sqlite3_clear_bindings")
    val bindBlob = function<(Handle?, Int, COpaquePointer?, Int, COpaquePointer?) -> Int>("sqlite3_bind_blob")
    val bindText = function<(Handle?, Int, CPointer<ByteVar>?, Int, COpaquePointer?) -> Int>("sqlite3_bind_text")
    val bindDouble = function<(Handle?, Int, Double) -> Int>("sqlite3_bind_double")
    val bindLong = function<(Handle?, Int, Long) -> Int>("sqlite3_bind_int64")
    val bindNull = function<(Handle?, Int) -> Int>("sqlite3_bind_null")
    val columnCount = function<(Handle?) -> Int>("sqlite3_column_count")
    val columnName = function<(Handle?, Int) -> CPointer<ByteVar>?>("sqlite3_column_name")
    val columnType = function<(Handle?, Int) -> Int>("sqlite3_column_type")
    val columnBytes = function<(Handle?, Int) -> Int>("sqlite3_column_bytes")
    val columnBlob = function<(Handle?, Int) -> COpaquePointer?>("sqlite3_column_blob")
    val columnText = function<(Handle?, Int) -> CPointer<ByteVar>?>("sqlite3_column_text")
    val columnDouble = function<(Handle?, Int) -> Double>("sqlite3_column_double")
    val columnLong = function<(Handle?, Int) -> Long>("sqlite3_column_int64")

    fun open(fileName: String, flags: Int): SQLiteConnection = memScoped {
        val database = alloc<COpaquePointerVar>()
        val code = openV2(fileName.cstr.ptr, database.ptr, flags, null)
        if (code != SQLITE_OK) {
            val error = failure(code, database.value)
            closeV2(database.value)
            throw error
        }
        SystemSQLiteConnection(checkNotNull(database.value))
    }

    fun prepare(database: Handle, sql: String): Handle? = memScoped {
        val statement = alloc<COpaquePointerVar>()
        check(prepareV2(database, sql.cstr.ptr, -1, statement.ptr, null), database)
        statement.value
    }

    fun check(code: Int, database: Handle?) {
        if (code != SQLITE_OK) throw failure(code, database)
    }

    fun failure(code: Int, database: Handle?) =
        SQLiteException("Error code: $code, message: ${database?.let { errmsg(it)?.toKString() } ?: "unknown"}")
}

private class SystemSQLiteConnection(private val database: Handle) : SQLiteConnection {
    private var isClosed = false

    override fun prepare(sql: String): SQLiteStatement {
        check(!isClosed) { "The connection is closed" }
        return SystemSQLiteStatement(database, SystemSQLite.prepare(database, sql))
    }

    override fun inTransaction(): Boolean = SystemSQLite.getAutocommit(database) == 0

    override fun close() {
        if (!isClosed) SystemSQLite.closeV2(database)
        isClosed = true
    }
}

/** Bind indexes start at 1, column indexes at 0, as in SQLite. */
private class SystemSQLiteStatement(
    private val database: Handle,
    private val statement: Handle?,
) : SQLiteStatement {
    private var isClosed = false

    private fun check(code: Int) = SystemSQLite.check(code, database)

    override fun bindBlob(index: Int, value: ByteArray) {
        if (value.isEmpty()) {
            // A null pointer would bind NULL instead of an empty blob.
            memScoped { check(SystemSQLite.bindBlob(statement, index, alloc<COpaquePointerVar>().ptr, 0, SQLITE_TRANSIENT)) }
        } else {
            value.usePinned { check(SystemSQLite.bindBlob(statement, index, it.addressOf(0), value.size, SQLITE_TRANSIENT)) }
        }
    }

    override fun bindDouble(index: Int, value: Double) = check(SystemSQLite.bindDouble(statement, index, value))
    override fun bindLong(index: Int, value: Long) = check(SystemSQLite.bindLong(statement, index, value))
    override fun bindNull(index: Int) = check(SystemSQLite.bindNull(statement, index))

    override fun bindText(index: Int, value: String) = memScoped {
        check(SystemSQLite.bindText(statement, index, value.cstr.ptr, -1, SQLITE_TRANSIENT))
    }

    override fun getBlob(index: Int): ByteArray {
        val bytes = SystemSQLite.columnBlob(statement, index) ?: return ByteArray(0)
        return bytes.readBytes(SystemSQLite.columnBytes(statement, index))
    }

    override fun getDouble(index: Int): Double = SystemSQLite.columnDouble(statement, index)
    override fun getLong(index: Int): Long = SystemSQLite.columnLong(statement, index)
    override fun getText(index: Int): String = SystemSQLite.columnText(statement, index)?.toKString().orEmpty()
    override fun isNull(index: Int): Boolean = getColumnType(index) == SQLITE_NULL
    override fun getColumnCount(): Int = SystemSQLite.columnCount(statement)
    override fun getColumnName(index: Int): String = SystemSQLite.columnName(statement, index)?.toKString().orEmpty()
    override fun getColumnType(index: Int): Int = SystemSQLite.columnType(statement, index)

    override fun step(): Boolean = when (val code = SystemSQLite.step(statement)) {
        SQLITE_ROW -> true
        SQLITE_DONE -> false
        else -> throw SystemSQLite.failure(code, database)
    }

    override fun reset() {
        SystemSQLite.reset(statement)
    }

    override fun clearBindings() {
        SystemSQLite.clearBindings(statement)
    }

    override fun close() {
        if (!isClosed) SystemSQLite.finalize(statement)
        isClosed = true
    }
}
