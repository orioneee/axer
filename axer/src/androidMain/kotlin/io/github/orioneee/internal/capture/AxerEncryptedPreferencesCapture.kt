package io.github.orioneee.internal.capture

import android.content.SharedPreferences
import io.github.orioneee.internal.storage.kv.SharedPreferencesSource
import io.github.orioneee.internal.storage.kv.StorageMonitor
import java.util.Collections
import java.util.WeakHashMap

object AxerEncryptedPreferencesCapture {
    private val shown = Collections.synchronizedMap(WeakHashMap<SharedPreferences, String>())

    @JvmStatic
    fun register(preferences: SharedPreferences, name: String): SharedPreferences {
        try {
            val source = SharedPreferencesSource("sp:$name", name, preferences, isRegistered = true)
            shown[preferences] = source.id
            StorageMonitor.register(source)
        } catch (e: Throwable) {
            println("Axer: failed to attach to EncryptedSharedPreferences: $e")
        }
        return preferences
    }

    internal fun onManual(preferences: SharedPreferences) {
        shown.remove(preferences)?.let(StorageMonitor::unregister)
    }
}
