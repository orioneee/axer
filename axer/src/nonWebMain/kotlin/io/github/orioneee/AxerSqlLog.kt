package io.github.orioneee

import io.github.orioneee.internal.room.ManualSqlLog

fun Axer.logSqlQuery(sql: String, arguments: List<Any?> = emptyList(), database: String = "") =
    ManualSqlLog.log(database, sql, arguments)
