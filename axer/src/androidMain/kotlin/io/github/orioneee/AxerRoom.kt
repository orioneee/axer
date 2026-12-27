package io.github.orioneee

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.orioneee.internal.room.ManualSqlLog
import io.github.orioneee.internal.room.RegisteredDatabases
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.Executor
import kotlin.coroutines.CoroutineContext
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
fun <T : RoomDatabase> RoomDatabase.Builder<T>.withAxer(): RoomDatabase.Builder<T> {
    val key = Uuid.random().toString()
    val appCallback = builderField("queryCallback") as? RoomDatabase.QueryCallback
    val appExecutor = builderField("queryCallbackExecutor") as? Executor
        ?: (builderField("queryCallbackCoroutineContext") as? CoroutineContext)?.let { context ->
            Executor { CoroutineScope(context).launch { it.run() } }
        }
    return setQueryCallback(
        { sql, arguments ->
            ManualSqlLog.log(key, sql, arguments, commitNeedsSuccess = true)
            if (appCallback != null) appExecutor?.execute { appCallback.onQuery(sql, arguments) }
        },
        Executor { it.run() },
    ).addCallback(object : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            val path = db.path
            if (path == null || path.contains(":memory:")) return
            if (db.isSqlCipher()) {
                RegisteredDatabases.register(path) { _, _ -> error("Encrypted with SQLCipher, Axer can't read it") }
            } else {
                Axer.registerDatabase(path)
            }
        }
    })
}

private fun SupportSQLiteDatabase.isSqlCipher(): Boolean =
    query("PRAGMA cipher_version").use { it.moveToFirst() }

private fun RoomDatabase.Builder<*>.builderField(name: String): Any? = runCatching {
    RoomDatabase.Builder::class.java.getDeclaredField(name).apply { isAccessible = true }.get(this)
}.getOrNull()
