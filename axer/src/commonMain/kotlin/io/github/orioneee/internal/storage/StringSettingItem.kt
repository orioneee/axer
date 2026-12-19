package io.github.orioneee.internal.storage

import com.russhwolf.settings.ObservableSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

internal class StringSettingItem(
    settingsProvider: Lazy<ObservableSettings>,
    override val key: String,
    private val default: String = ""
) : SettingItem<String> {
    private val settings by settingsProvider

    override fun get(): String = settings.getString(key, default)

    override fun set(value: String) {
        settings.putString(key, value)
    }

    override fun remove() {
        settings.remove(key)
    }

    override fun clear() {
        settings.clear()
    }

    override fun asFlow(): Flow<String> = callbackFlow {
        val listener = settings.addStringListener(key, default) { newValue ->
            trySend(newValue)
        }

        trySend(get())

        awaitClose { listener.deactivate() }
    }
}
