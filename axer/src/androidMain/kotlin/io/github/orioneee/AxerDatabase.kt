package io.github.orioneee

import io.github.orioneee.internal.room.RegisteredDatabases
import io.github.orioneee.internal.room.openWithSystemSQLite

/**
 * Shows an SQLite file in the Database tab: one opened with `SQLiteOpenHelper`, `SQLiteDatabase` or
 * Room's default driver. Databases opened with [AxerBundledSQLiteDriver] are found without this.
 *
 * The file is opened with the SQLite that ships with Android, the one those APIs use. Don't register
 * a database your app opens with its own copy of SQLite (SQLCipher, `BundledSQLiteDriver`): two copies
 * in one process break each other's file locks.
 */
fun Axer.registerDatabase(path: String) = RegisteredDatabases.register(path, ::openWithSystemSQLite)
