package io.github.orioneee.internal.remote.server

import androidx.compose.ui.util.fastCoerceAtLeast
import io.ktor.server.application.ApplicationCall
import io.ktor.server.routing.Route
import io.ktor.server.websocket.sendSerialized
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest


/**
 * Sends the difference between [clientState] (what the client has, keyed by id) and
 * [newList] in chunks and applies it to [clientState].
 *
 * Only the last chunk carries the hash of the full list: the client can verify its
 * state once everything has arrived (an empty hash means "more chunks follow").
 */
private suspend inline fun <reified T> sendChunked(
    path: String,
    newList: List<T>,
    clientState: MutableMap<Long, T>,
    crossinline getId: (T) -> Long,
    chunkSize: Int,
    crossinline sendSerialized: suspend (UpdatesData<T>) -> Unit,
) {
    val newIds = HashSet<Long>(newList.size * 2)
    val changed = newList.filter { item ->
        val id = getId(item)
        newIds += id
        clientState[id] != item
    }.chunked(chunkSize)
    val deleted = clientState.keys.filter { it !in newIds }.chunked(chunkSize)
    if (changed.isEmpty() && deleted.isEmpty()) return

    try {
        val totalChunks = maxOf(changed.size, deleted.size)
        repeat(totalChunks) { index ->
            val changedChunk = changed.getOrNull(index) ?: emptyList()
            val deletedChunk = deleted.getOrNull(index) ?: emptyList()
            val isLast = index == totalChunks - 1
            sendSerialized(
                UpdatesData(
                    updatedOrCreated = changedChunk,
                    deleted = deletedChunk,
                    replaceWith = emptyList(),
                    replaceAll = false,
                    hash = if (isLast) newList.toSha256Hash { getId(it) } else ""
                )
            )
            deletedChunk.forEach { clientState.remove(it) }
            changedChunk.forEach { clientState[getId(it)] = it }
        }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        println("[$path] Send failed: ${e.message}")
    }
}


@OptIn(ExperimentalSerializationApi::class)
inline fun <reified T> List<T>.toSha256Hash(
    crossinline getID: (T) -> Long = { it.hashCode().toLong() }
): String {
    val json = Json { encodeDefaults = true }

    val byteStream = ByteArrayOutputStream()
    json.encodeToStream(this.sortedBy { getID(it) }, byteStream)
    val bytes = byteStream.toByteArray()

    val digest = MessageDigest.getInstance("SHA-256")
    val hash = digest.digest(bytes)

    return hash.joinToString("") { "%02x".format(it) }
}

@OptIn(FlowPreview::class)
internal inline fun <reified T : Any> Route.reactiveUpdatesSocket(
    path: String,
    crossinline isEnabledFlow: () -> Flow<Boolean>,
    crossinline initialData: suspend () -> List<T>,
    crossinline dataFlow: () -> Flow<List<T>>,
    crossinline getId: (T) -> Long,
    chunkSize: Int = 200,
    crossinline onAddClient: suspend (ApplicationCall) -> Unit,
    crossinline onRemoveClient: suspend (ApplicationCall) -> Unit
) {
    val mutex = Mutex()
    webSocket(path) {
        val clientState = LinkedHashMap<Long, T>()
        onAddClient(call)

        mutex.withLock {
            if (isEnabledFlow().first()) {
                try {
                    val all = initialData()
                    sendSerialized(
                        UpdatesData(
                            updatedOrCreated = emptyList(),
                            deleted = emptyList(),
                            replaceWith = all,
                            replaceAll = true,
                            hash = all.toSha256Hash(getId)
                        )
                    )
                    all.forEach { clientState[getId(it)] = it }
                } catch (e: Exception) {
                    println("[$path] Initial send failed: ${e.message}")
                    throw e
                }
            } else {
                sendSerialized(null)
            }
        }

        launch {
            combine(
                dataFlow(), isEnabledFlow()
            ) { data, isEnabled ->
                isEnabled to data
            }
                .distinctUntilChanged()
                .collect { (isEnabled, newList) ->
                    mutex.withLock {
                        ensureActive()
                        if (!isEnabled) return@collect
                        sendChunked(
                            path = path,
                            newList = newList,
                            clientState = clientState,
                            getId = getId,
                            chunkSize = chunkSize,
                            sendSerialized = ::sendSerialized,
                        )
                    }
                }
        }

        try {
            for (frame in incoming) {
                if (frame is Frame.Text){
                    if (frame.readText() == Frame.requestReplaceAll) {
                        println("[$path] Received request to replace all data")
                        mutex.withLock {
                            ensureActive()
                            val list = dataFlow().first()
                            clientState.clear()
                            list.forEach { clientState[getId(it)] = it }
                            sendSerialized(
                                UpdatesData(
                                    updatedOrCreated = emptyList(),
                                    deleted = emptyList(),
                                    replaceWith = list,
                                    replaceAll = true,
                                    hash = list.toSha256Hash{
                                        getId(it)
                                    }
                                )
                            )
                        }
                    }
                }
            }
        } finally {
            onRemoveClient(call)
            mutex.withLock {
                clientState.clear()
            }
        }
    }
}

val Frame.Companion.requestReplaceAll: String
    get() = "replaceAll"
