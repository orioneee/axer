import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageKind
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.orioneee.internal.remote.client.RemoteAxerDataProvider
import io.github.orioneee.internal.remote.server.storageModule
import io.github.orioneee.internal.storage.kv.KeyValueSource
import io.github.orioneee.internal.storage.kv.StorageException
import io.github.orioneee.internal.storage.kv.StorageMonitor
import io.ktor.serialization.kotlinx.KotlinxWebsocketSerializationConverter
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The remote debugger says why a store can't be read (a Keychain without entitlements), then recovers. */
class RemoteStorageTest {
    private class FlakyStore : KeyValueSource {
        @Volatile
        var failure: String? = "Keychain read failed: нет прав (status -34018). " + "Подробности ".repeat(20)
        override val id = "flaky"
        override val name = "Flaky"
        override val kind = StorageKind.Custom
        override val isEditable = false
        override val isObservable = false
        override fun entries(): Flow<List<StorageEntry>> = flow {
            failure?.let { throw StorageException(it) }
            emit(listOf(StorageEntry("key", StorageValueType.STRING, "value")))
        }

        override suspend fun set(key: String, type: StorageValueType, value: String) = Unit
        override suspend fun remove(key: String) = Unit
    }

    @Test
    fun readErrorsReachTheRemoteDebugger() = runBlocking {
        val store = FlakyStore()
        StorageMonitor.register(store)
        val server = embeddedServer(CIO, port = 0) {
            install(WebSockets) { contentConverter = KotlinxWebsocketSerializationConverter(Json) }
            routing { storageModule(flowOf(true), readOnly = false, onAddClient = {}, onRemoveClient = {}) }
        }.start()
        try {
            val port = server.engine.resolvedConnectors().first().port
            val entries = RemoteAxerDataProvider("http://127.0.0.1:$port").getStorageEntries(store.id)
            withTimeout(20_000) {
                val error = entries.first { it is DataState.Error } as DataState.Error
                assertTrue(error.message.startsWith("Keychain read failed: нет прав (status -34018)"), error.message)

                val recovered = entries.first { state ->
                    if (state is DataState.Error) store.failure = null
                    state is DataState.Success
                } as DataState.Success
                assertEquals("value", recovered.data.single().value)
            }
        } finally {
            server.stop(0, 0)
        }
    }
}
