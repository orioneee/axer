package io.github.orioneee

import io.github.orioneee.internal.room.RegisteredDatabases
import io.github.orioneee.internal.room.SystemSQLite

/**
 * Shows an SQLite file in the Database tab: Core Data, SwiftData, GRDB, FMDB or plain SQLite.
 * Databases opened with [AxerBundledSQLiteDriver] are found without this.
 *
 * The file is opened with the SQLite that ships with iOS, the one those libraries use. Don't register
 * a database your app opens with its own copy of SQLite (SQLCipher, a custom GRDB build): two copies
 * in one process break each other's file locks.
 */
fun Axer.registerDatabase(path: String) = RegisteredDatabases.register(path, SystemSQLite::open)
