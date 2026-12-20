package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import androidx.sqlite.execSQL
import io.github.orioneee.AxerBundledSQLiteDriver

internal class AxerWrappedSQLiteDriver(private val delegate: SQLiteDriver) : SQLiteDriver {
    override val hasConnectionPool: Boolean
        get() = delegate.hasConnectionPool

    override fun open(fileName: String): SQLiteConnection =
        AxerBundledSQLiteDriver.instance.connect(fileName, delegate.open(fileName), ::openForInspection)

    private fun openForInspection(fileName: String, flags: Int): SQLiteConnection = when (delegate) {
        is BundledSQLiteDriver -> delegate.open(fileName, flags)
        else -> delegate.open(fileName).also {
            if (flags and SQLITE_OPEN_READONLY != 0) it.execSQL("PRAGMA query_only = 1")
        }
    }
}
