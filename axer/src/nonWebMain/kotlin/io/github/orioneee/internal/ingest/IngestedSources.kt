package io.github.orioneee.internal.ingest

import io.github.orioneee.AxerKeyValueStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

/** Values are null, Long, Double, String or ByteArray. */
class IngestedRows(val columns: List<String>, val rows: List<List<Any?>>)

fun interface IngestedDatabase {
    /**
     * Runs one statement on the host's connection and returns all its rows. Called off the main thread and
     * may block; throws when the statement fails.
     */
    fun execute(sql: String, arguments: List<Any?>): IngestedRows
}

/** Called off the main thread; may block, and throws when the value can't be written. */
interface IngestedStoreWriter {
    fun set(key: String, value: Any)
    fun remove(key: String)
}

/** A key-value store that tells Axer its content with [update]. */
class IngestedStore internal constructor(
    override val name: String,
    override val group: String,
    override val isEditable: Boolean,
    private val writer: IngestedStoreWriter,
) : AxerKeyValueStore {
    private val content = MutableStateFlow<Map<String, Any?>?>(null)
    override val entries: Flow<Map<String, Any?>> = content.filterNotNull()

    /** The whole content, again after every change. */
    fun update(entries: Map<String, Any?>) {
        content.value = entries
    }

    override suspend fun set(key: String, value: Any) = writer.set(key, value)
    override suspend fun remove(key: String) = writer.remove(key)
}
