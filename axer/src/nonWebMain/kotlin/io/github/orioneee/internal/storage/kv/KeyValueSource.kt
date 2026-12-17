package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/** A store the Storage tab can show: one SharedPreferences file, a UserDefaults suite, the Keychain… */
internal interface KeyValueSource {
    val id: String
    val name: String
    val kind: StorageKind
    val group: String get() = kind.title
    val isEditable: Boolean
    val isDeletable: Boolean get() = isEditable
    val isSecure: Boolean get() = false
    val note: String? get() = null

    /**
     * True when the store reports its own changes, so it can be watched from app start for the
     * change history. Others are polled, and only while someone looks at them.
     */
    val isObservable: Boolean

    /** The content now and after every change. */
    fun entries(): Flow<List<StorageEntry>>

    /** Entry count without reading the values, for stores that are not watched. */
    suspend fun size(): Int? = null

    suspend fun set(key: String, type: StorageValueType, value: String)
    suspend fun remove(key: String)

    /** A locked value, read with whatever the user has to confirm. */
    suspend fun reveal(key: String): StorageEntry? = null

    fun info(entryCount: Int?) = KeyValueStoreInfo(
        id = id,
        name = name,
        kind = kind,
        group = group,
        entryCount = entryCount,
        isEditable = isEditable,
        isDeletable = isDeletable,
        isSecure = isSecure,
        note = note,
        hasHistory = isObservable,
    )
}

/** For stores with no change notifications: read again every [periodMs] while collected. */
internal fun polling(periodMs: Long = 2_000, read: suspend () -> List<StorageEntry>): Flow<List<StorageEntry>> =
    flow {
        while (true) {
            emit(read())
            delay(periodMs)
        }
    }.distinctUntilChanged()

internal class StorageException(message: String) : Exception(message)
