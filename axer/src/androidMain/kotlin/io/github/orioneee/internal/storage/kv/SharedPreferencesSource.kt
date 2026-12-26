package io.github.orioneee.internal.storage.kv

import android.content.SharedPreferences
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.parseStorageValue
import io.github.orioneee.internal.domain.storage.storageEntryOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** Marks an EncryptedSharedPreferences file: its keys and values are ciphertext. */
private const val ENCRYPTED_KEYSET = "__androidx_security_crypto_encrypted_prefs_key_keyset__"

/**
 * One SharedPreferences file, through the same instance the app uses (Android caches one per
 * file), so edits reach the app at once and the app's writes are seen through the listener.
 */
internal class SharedPreferencesSource(
    override val id: String,
    override val name: String,
    private val isRegistered: Boolean,
    private val currentPreferences: () -> SharedPreferences,
) : KeyValueSource {
    override val kind = StorageKind.SharedPreferences
    private val preferences = currentPreferences()

    val isCurrent: Boolean get() = preferences === currentPreferences()

    override val isObservable = true

    private val isEncrypted: Boolean
        get() = !isRegistered && preferences.contains(ENCRYPTED_KEYSET)

    override val isEditable: Boolean get() = !isEncrypted

    override val note: String?
        get() = if (isEncrypted) {
            "Encrypted: only ciphertext is visible here. Register the EncryptedSharedPreferences " +
                    "instance with Axer.registerSharedPreferences(\"$name\", prefs) to see its values."
        } else {
            null
        }

    private fun snapshot(): List<StorageEntry> =
        preferences.all.entries.sortedBy { it.key }.map { (key, value) -> storageEntryOf(key, value) }

    override fun entries(): Flow<List<StorageEntry>> = callbackFlow {
        // Kept here: SharedPreferences holds its listeners weakly.
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            trySend(snapshot())
        }
        send(snapshot()) // waits for the file to load, so off the main thread
        preferences.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }.buffer(64, BufferOverflow.DROP_OLDEST).flowOn(Dispatchers.IO) // a burst must not lose the last state

    override suspend fun size(): Int = withContext(Dispatchers.IO) { preferences.all.size }

    override suspend fun set(key: String, type: StorageValueType, value: String) {
        val parsed = parseStorageValue(type, value)
        commit {
            when (parsed) {
                is String -> putString(key, parsed)
                is Int -> putInt(key, parsed)
                is Long -> putLong(key, parsed)
                is Float -> putFloat(key, parsed)
                is Double -> putFloat(key, parsed.toFloat()) // SharedPreferences has no doubles
                is Boolean -> putBoolean(key, parsed)
                is Set<*> -> putStringSet(key, parsed.mapTo(HashSet()) { it.toString() })
                else -> throw StorageException("${type.label} values can't be stored in SharedPreferences")
            }
        }
    }

    override suspend fun remove(key: String) = commit { remove(key) }

    private suspend fun commit(block: SharedPreferences.Editor.() -> Unit) = withContext(Dispatchers.IO) {
        val editor = currentPreferences().edit()
        editor.block()
        if (!editor.commit()) throw StorageException("$name could not be written")
    }
}
