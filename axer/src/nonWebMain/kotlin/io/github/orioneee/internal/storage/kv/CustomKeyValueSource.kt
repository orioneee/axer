package io.github.orioneee.internal.storage.kv

import io.github.orioneee.AxerKeyValueStore
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.parseStorageValue
import io.github.orioneee.internal.domain.storage.storageEntryOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class CustomKeyValueSource(private val store: AxerKeyValueStore) : KeyValueSource {
    override val id: String = "custom:${store.name}"
    override val name: String get() = store.name
    override val kind: StorageKind =
        if (store.group == StorageKind.DataStore.title) StorageKind.DataStore else StorageKind.Custom
    override val group: String get() = store.group
    override val isEditable: Boolean get() = store.isEditable
    override val isObservable: Boolean = true

    override fun entries(): Flow<List<StorageEntry>> = store.entries.map { map ->
        map.entries.sortedBy { it.key }.map { (key, value) -> storageEntryOf(key, value) }
    }

    override suspend fun set(key: String, type: StorageValueType, value: String) =
        store.set(key, parseStorageValue(type, value))

    override suspend fun remove(key: String) = store.remove(key)
}
