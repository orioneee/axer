package io.github.orioneee.internal.room

import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteConnection
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY

private val keepFileOnError = DatabaseErrorHandler { }

/** The SQLite that ships with Android. Like the other openers, it never creates a missing file. */
internal fun openWithSystemSQLite(fileName: String, flags: Int): SQLiteConnection {
    val isReadOnly = flags and SQLITE_OPEN_READONLY != 0
    return AndroidSQLiteConnection(
        SQLiteDatabase.openDatabase(
            fileName,
            null,
            (if (isReadOnly) SQLiteDatabase.OPEN_READONLY else SQLiteDatabase.OPEN_READWRITE) or
                    SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            keepFileOnError,
        )
    )
}
