package io.github.orioneee

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.orioneee.internal.capture.AxerDataStoreCapture
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Shows a Preferences DataStore in Axer's Storage tab under [name], with its change history from
 * now on. Proto DataStore can't be shown: its schema is only known to the app.
 *
 * Pass the same instance the app uses: DataStore allows one instance per file.
 */
fun Axer.registerDataStore(name: String, dataStore: DataStore<Preferences>) {
    AxerDataStoreCapture.onManual(dataStore)
    registerKeyValueStore(preferencesStore(name, dataStore))
}

internal fun preferencesStore(name: String, dataStore: DataStore<Preferences>): AxerKeyValueStore =
    PreferencesDataStoreStore(name, dataStore)

private class PreferencesDataStoreStore(
    override val name: String,
    private val dataStore: DataStore<Preferences>,
) : AxerKeyValueStore {
    override val group: String = "DataStore"

    override val entries: Flow<Map<String, Any?>> =
        dataStore.data.map { preferences -> preferences.asMap().mapKeys { it.key.name } }

    override suspend fun set(key: String, value: Any) {
        dataStore.edit { preferences ->
            // A key is typed: drop the old one so the value can change type.
            preferences.removeNamed(key)
            when (value) {
                is String -> preferences[stringPreferencesKey(key)] = value
                is Int -> preferences[intPreferencesKey(key)] = value
                is Long -> preferences[longPreferencesKey(key)] = value
                is Float -> preferences[floatPreferencesKey(key)] = value
                is Double -> preferences[doublePreferencesKey(key)] = value
                is Boolean -> preferences[booleanPreferencesKey(key)] = value
                is ByteArray -> preferences[byteArrayPreferencesKey(key)] = value
                is Set<*> -> preferences[stringSetPreferencesKey(key)] = value.mapTo(HashSet()) { it.toString() }
                else -> throw IllegalArgumentException("DataStore can't hold ${value::class.simpleName}")
            }
        }
    }

    override suspend fun remove(key: String) {
        dataStore.edit { it.removeNamed(key) }
    }

    private fun MutablePreferences.removeNamed(key: String) {
        asMap().keys.filter { it.name == key }.forEach { remove(it) }
    }
}
