package io.github.orioneee

import kotlinx.coroutines.flow.Flow

/** No-op mirror of Axer's key-value store API: stores are not shown anywhere. */
interface AxerKeyValueStore {
    val name: String
    val group: String get() = "Custom"
    val isEditable: Boolean get() = true
    val entries: Flow<Map<String, Any?>>
    suspend fun set(key: String, value: Any)
    suspend fun remove(key: String)
}

@Suppress("UNUSED_PARAMETER")
fun Axer.registerKeyValueStore(store: AxerKeyValueStore) = Unit
