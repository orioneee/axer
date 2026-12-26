package io.github.orioneee.internal.storage.kv

import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.parseStorageValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.prefs.PreferenceChangeListener
import java.util.prefs.Preferences

/**
 * A java.util.prefs node. It keeps every value as a string, so types are guessed from the text
 * for display; edits store the text as typed.
 */
internal class JavaPreferencesSource(
    override val name: String,
    private val node: Preferences,
) : KeyValueSource {
    override val id = "prefs:${node.absolutePath()}:$name"
    override val kind = StorageKind.JavaPreferences
    override val isEditable = true
    override val isObservable = true
    override val note: String = "Node ${node.absolutePath()} (${if (node.isUserNode) "user" else "system"})"

    private fun snapshot(): List<StorageEntry> = node.keys().sorted().map { key ->
        val value = node.get(key, null)
        StorageEntry(key, guessType(value), value)
    }

    override fun entries(): Flow<List<StorageEntry>> = callbackFlow {
        // Java calls listeners on its own event thread.
        val listener = PreferenceChangeListener { trySend(snapshot()) }
        node.addPreferenceChangeListener(listener)
        send(snapshot())
        awaitClose { runCatching { node.removePreferenceChangeListener(listener) } }
    }.buffer(64, BufferOverflow.DROP_OLDEST).distinctUntilChanged().flowOn(Dispatchers.IO)

    override suspend fun size(): Int = withContext(Dispatchers.IO) { node.keys().size }

    override suspend fun set(key: String, type: StorageValueType, value: String) = withContext(Dispatchers.IO) {
        val parsed = parseStorageValue(type, value)
        node.put(
            key,
            when (parsed) {
                is String -> value
                is Boolean -> parsed.toString()
                else -> value.trim()
            }
        )
        node.flush()
    }

    override suspend fun remove(key: String) = withContext(Dispatchers.IO) {
        node.remove(key)
        node.flush()
    }

    private fun guessType(value: String?): StorageValueType = when {
        value == null -> StorageValueType.NULL
        value == "true" || value == "false" -> StorageValueType.BOOLEAN
        value.toIntOrNull()?.toString() == value -> StorageValueType.INT
        value.toLongOrNull()?.toString() == value -> StorageValueType.LONG
        '.' in value && value.toDoubleOrNull()?.toString() == value -> StorageValueType.DOUBLE
        else -> StorageValueType.STRING
    }
}
