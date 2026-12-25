package io.github.orioneee.internal.capture

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import io.github.orioneee.recordQueries
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executor
import kotlin.coroutines.CoroutineContext

object AxerRoomBuilderCapture {
    private val callbacks =
        Collections.synchronizedMap(WeakHashMap<RoomDatabase.Builder<*>, (String, List<Any?>) -> Unit>())

    @JvmStatic
    fun setQueryCallback(
        builder: RoomDatabase.Builder<*>, callback: RoomDatabase.QueryCallback, executor: Executor,
    ): RoomDatabase.Builder<*> {
        callbacks[builder] = { sql, arguments -> executor.execute { callback.onQuery(sql, arguments) } }
        return builder.setQueryCallback(callback, executor)
    }

    @JvmStatic
    fun setQueryCallback(
        builder: RoomDatabase.Builder<*>, context: CoroutineContext, callback: RoomDatabase.QueryCallback,
    ): RoomDatabase.Builder<*> {
        val scope = CoroutineScope(context)
        callbacks[builder] = { sql, arguments -> scope.launch { callback.onQuery(sql, arguments) } }
        return builder.setQueryCallback(context, callback)
    }

    @JvmStatic
    fun openHelperFactory(
        builder: RoomDatabase.Builder<*>, factory: SupportSQLiteOpenHelper.Factory?,
    ): RoomDatabase.Builder<*> {
        if (factory != null) AxerRoomCapture.markConfigured(builder)
        return builder.openHelperFactory(factory)
    }

    @JvmStatic
    fun build(builder: RoomDatabase.Builder<*>): RoomDatabase {
        try {
            if (AxerRoomCapture.markConfigured(builder)) builder.recordQueries(callbacks[builder])
        } catch (e: Throwable) {
            println("Axer: failed to attach to Room: $e")
        }
        return builder.build()
    }
}
