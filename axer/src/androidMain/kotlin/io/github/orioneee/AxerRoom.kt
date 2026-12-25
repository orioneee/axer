package io.github.orioneee

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.orioneee.internal.capture.AxerRoomCapture
import io.github.orioneee.internal.room.ManualSqlLog
import java.util.concurrent.Executor
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

fun <T : RoomDatabase> RoomDatabase.Builder<T>.withAxer(): RoomDatabase.Builder<T> {
    AxerRoomCapture.markConfigured(this)
    return recordQueries()
}

@OptIn(ExperimentalUuidApi::class)
internal fun <T : RoomDatabase> RoomDatabase.Builder<T>.recordQueries(
    next: ((String, List<Any?>) -> Unit)? = null,
): RoomDatabase.Builder<T> {
    val key = Uuid.random().toString()
    return setQueryCallback(
        { sql, arguments ->
            ManualSqlLog.log(key, sql, arguments, commitNeedsSuccess = true)
            next?.invoke(sql, arguments)
        },
        Executor { it.run() },
    ).addCallback(object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            val path = db.path
            if (path != null && !path.contains(":memory:")) Axer.registerDatabase(path)
        }
    })
}
