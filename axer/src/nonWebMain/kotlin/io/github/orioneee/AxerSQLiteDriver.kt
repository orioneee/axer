package io.github.orioneee

import androidx.sqlite.SQLiteDriver
import io.github.orioneee.internal.room.AxerWrappedSQLiteDriver

fun SQLiteDriver.withAxer(): SQLiteDriver =
    if (this is AxerWrappedSQLiteDriver || this is AxerBundledSQLiteDriver) this else AxerWrappedSQLiteDriver(this)
