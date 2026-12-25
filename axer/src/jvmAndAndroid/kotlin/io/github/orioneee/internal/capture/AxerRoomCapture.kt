package io.github.orioneee.internal.capture

import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteDriver
import io.github.orioneee.withAxer
import java.util.Collections
import java.util.WeakHashMap

object AxerRoomCapture {
    private val configured = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<RoomDatabase.Builder<*>, Boolean>()))

    @JvmStatic
    fun setDriver(builder: RoomDatabase.Builder<*>, driver: SQLiteDriver): RoomDatabase.Builder<*> {
        markConfigured(builder)
        return builder.setDriver(driver.withAxer())
    }

    internal fun markConfigured(builder: RoomDatabase.Builder<*>) = configured.add(builder)
}
