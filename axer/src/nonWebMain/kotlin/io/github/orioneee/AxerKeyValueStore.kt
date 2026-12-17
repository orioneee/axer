package io.github.orioneee

import io.github.orioneee.internal.storage.kv.CustomKeyValueSource
import io.github.orioneee.internal.storage.kv.StorageMonitor
import kotlinx.coroutines.flow.Flow

/**
 * A key-value store for Axer's Storage tab. Axer finds SharedPreferences and UserDefaults by
 * itself; implement this for anything else (MMKV, an in-memory cache, your own wrapper) and pass
 * it to [registerKeyValueStore]. For DataStore use the `axer-datastore` artifact.
 *
 * Values may be String, Int, Long, Float, Double, Boolean, Set<String>, ByteArray or null;
 * anything else is shown with toString() and can't be edited.
 */
interface AxerKeyValueStore {
    /** Shown in the list; also identifies the store, so registering the same name again replaces it. */
    val name: String

    /** Section of the list it appears in. */
    val group: String get() = "Custom"

    /** False shows the store read-only. */
    val isEditable: Boolean get() = true

    /** The whole content, emitted again after every change: Axer diffs these for the change history. */
    val entries: Flow<Map<String, Any?>>

    /** Stores [value] under [key]. The type is the key's current one, or the one picked when adding. */
    suspend fun set(key: String, value: Any)

    suspend fun remove(key: String)
}

/** Shows [store] in the Storage tab and records its changes from now on. */
fun Axer.registerKeyValueStore(store: AxerKeyValueStore) {
    StorageMonitor.register(CustomKeyValueSource(store))
}
