import io.github.orioneee.Axer
import io.github.orioneee.AxerKeyValueStore
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.domain.storage.diffStorage
import io.github.orioneee.internal.domain.storage.parseStorageValue
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.internal.storage.kv.KeyValueSource
import io.github.orioneee.internal.storage.kv.StorageMonitor
import io.github.orioneee.registerKeyValueStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class StorageMonitorTest {
    private class FakeStore(override val name: String) : AxerKeyValueStore {
        val state = MutableStateFlow<Map<String, Any?>>(mapOf("user" to "alice", "count" to 1))
        override val entries: StateFlow<Map<String, Any?>> = state
        override suspend fun set(key: String, value: Any) = state.update { it + (key to value) }
        override suspend fun remove(key: String) = state.update { it - key }
    }

    @Test
    fun registeredStoreIsListedEditedAndItsChangesRecorded() = runBlocking {
        AxerSettings.enableStorageMonitor.set(true)
        val store = FakeStore("Test store ${System.nanoTime()}")
        val id = "custom:${store.name}"
        Axer.registerKeyValueStore(store)

        withTimeout(10_000) {
            val info = StorageMonitor.stores().first { list -> list.any { it.id == id && it.entryCount == 2 } }
                .first { it.id == id }
            assertEquals("Custom", info.group)
            assertTrue(info.hasHistory)
        }

        // Edits go through the store, typed as asked.
        StorageMonitor.set(id, "count", StorageValueType.INT, "5")
        StorageMonitor.set(id, "tags", StorageValueType.STRING_SET, "b\na")
        assertEquals(5, store.state.value["count"])
        assertEquals(setOf("a", "b"), store.state.value["tags"])

        // The app's own write is seen too.
        store.state.update { it - "user" }

        val changes = withTimeout(10_000) {
            StorageMonitor.history.first { all -> all.count { it.storeId == id } >= 3 }.filter { it.storeId == id }
        }
        val count = changes.single { it.key == "count" }
        assertEquals("1", count.oldValue)
        assertEquals("5", count.newValue)
        assertTrue(changes.single { it.key == "tags" }.isAdded)
        assertEquals("[\"a\",\"b\"]", changes.single { it.key == "tags" }.newValue)
        assertTrue(changes.single { it.key == "user" }.isRemoved)

        val entries = withTimeout(10_000) { StorageMonitor.entries(id).first { it.size == 2 } }
        assertEquals(listOf("count", "tags"), entries.map { it.key })
    }

    /** Stores like the Keychain report no changes, so the list has to count them again. */
    @Test
    fun countOfAnUnobservableStoreStaysFresh() = runBlocking {
        AxerSettings.enableStorageMonitor.set(true)
        var size = 1
        val source = object : KeyValueSource {
            override val id = "unobservable"
            override val name = "Unobservable"
            override val kind = StorageKind.Custom
            override val isEditable = false
            override val isObservable = false
            override fun entries(): Flow<List<StorageEntry>> = emptyFlow()
            override suspend fun size() = size
            override suspend fun set(key: String, type: StorageValueType, value: String) = Unit
            override suspend fun remove(key: String) = Unit
        }
        StorageMonitor.register(source)

        fun count(list: List<KeyValueStoreInfo>) = list.firstOrNull { it.id == source.id }?.entryCount
        withTimeout(20_000) {
            StorageMonitor.stores().first { list ->
                if (count(list) == 1) size = 2
                count(list) == 2
            }
        }
        Unit
    }

    @Test
    fun diffReportsOneChangePerKey() {
        var next = 0L
        val old = listOf(StorageEntry("a", StorageValueType.INT, "1"), StorageEntry("b", StorageValueType.STRING, "x"))
        val new = listOf(StorageEntry("a", StorageValueType.LONG, "1"), StorageEntry("c", StorageValueType.BOOLEAN, "true"))
        val changes = diffStorage("s", "Store", old, new, time = 0, nextId = { ++next })
        assertEquals(listOf("a", "b", "c"), changes.map { it.key })
        assertEquals(StorageValueType.LONG, changes[0].newType) // same text, new type: still a change
        assertTrue(changes[1].isRemoved)
        assertTrue(changes[2].isAdded)
        assertEquals(listOf(1L, 2L, 3L), changes.map { it.id })
    }

    @Test
    fun valuesAreParsedOrRejected() {
        assertEquals(42L, parseStorageValue(StorageValueType.LONG, " 42 "))
        assertEquals(true, parseStorageValue(StorageValueType.BOOLEAN, "TRUE"))
        assertEquals(setOf("x", "y"), parseStorageValue(StorageValueType.STRING_SET, "[\"x\",\"y\"]"))
        assertFailsWith<IllegalArgumentException> { parseStorageValue(StorageValueType.INT, "1.5") }
        assertFailsWith<IllegalArgumentException> { parseStorageValue(StorageValueType.BYTES, "AA==") }
    }
}
