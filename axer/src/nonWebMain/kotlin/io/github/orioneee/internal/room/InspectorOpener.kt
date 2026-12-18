package io.github.orioneee.internal.room

import androidx.sqlite.SQLiteConnection

/** Opens a database file with SQLite open flags (`SQLITE_OPEN_*`). */
internal fun interface InspectorOpener {
    fun open(fileName: String, flags: Int): SQLiteConnection
}
