package io.github.orioneee.internal.storage

import com.russhwolf.settings.ObservableSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

internal class EnumSettingsItem<T : Any>(
    settingsProvider: Lazy<ObservableSettings>,
    override val key: String,
    private val default: T,
    private val serializer: KSerializer<T>
) : SettingItem<T> {
    private val settings by settingsProvider
    private val json = Json { ignoreUnknownKeys = true }

    /** A stored value that no longer decodes (renamed enum, downgrade…) falls back to the default. */
    private fun decode(stored: String?): T =
        stored?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } ?: default

    override fun get(): T = decode(settings.getStringOrNull(key))

    override fun set(value: T) {
        settings.putString(key, json.encodeToString(serializer, value))
    }

    override fun remove() {
        settings.remove(key)
    }

    override fun clear() {
        settings.clear()
    }

    override fun asFlow(): Flow<T> = callbackFlow {
        val listener = settings.addStringOrNullListener(key) { newValue ->
            trySend(decode(newValue))
        }
        trySend(get())
        awaitClose { listener.deactivate() }
    }
}
