package io.github.orioneee.internal.remote.server

import io.github.orioneee.internal.domain.other.BaseResponse
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.StorageEdit
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.storage.kv.StorageMonitor
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.delete
import io.ktor.server.routing.post
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.sendSerialized
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.close
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal fun Route.storageModule(
    isEnabledStorage: Flow<Boolean>,
    readOnly: Boolean,
    onAddClient: (ApplicationCall) -> Unit,
    onRemoveClient: (ApplicationCall) -> Unit,
) {
    webSocket("/ws/storage") {
        stream<List<KeyValueStoreInfo>>(onAddClient, onRemoveClient) {
            if (isEnabledStorage.first()) StorageMonitor.stores() else flowOf(emptyList())
        }
    }

    webSocket("/ws/storage/entries") {
        val id = call.request.queryParameters["id"]
        stream<List<StorageEntry>>(onAddClient, onRemoveClient) {
            if (id != null && isEnabledStorage.first()) StorageMonitor.entries(id) else emptyFlow()
        }
    }

    webSocket("/ws/storage/history") {
        val id = call.request.queryParameters["id"]
        stream<List<StorageChange>>(onAddClient, onRemoveClient) {
            StorageMonitor.history.map { all -> if (id == null) all else all.filter { it.storeId == id } }
        }
    }

    suspend fun RoutingContext.write(block: suspend () -> Any) {
        if (readOnly) {
            call.respond(
                HttpStatusCode.MethodNotAllowed,
                BaseResponse<String>(
                    status = HttpStatusCode.MethodNotAllowed.description,
                    error = "Storage changes are not allowed in read-only mode",
                )
            )
            return
        }
        respondResult { block(); "OK" }
    }

    post("/storage/value") {
        write {
            val edit: StorageEdit = call.receive()
            StorageMonitor.set(edit.storeId, edit.key, edit.type, edit.value)
        }
    }

    post("/storage/delete") {
        write {
            val edit: StorageEdit = call.receive()
            StorageMonitor.remove(edit.storeId, edit.key)
        }
    }

    // Reading a locked value asks the person holding the device (Face ID), so it is allowed read-only too.
    post("/storage/reveal") {
        val edit: StorageEdit = call.receive()
        respondResult { StorageMonitor.reveal(edit.storeId, edit.key) }
    }

    delete("/storage/history") {
        write { StorageMonitor.clearHistory(call.request.queryParameters["id"]) }
    }
}

internal suspend inline fun <reified T : Any> RoutingContext.respondResult(block: () -> T) {
    try {
        val data = block()
        call.respond(HttpStatusCode.OK, BaseResponse(status = HttpStatusCode.OK.description, data = data))
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        call.respond(
            HttpStatusCode.BadRequest,
            BaseResponse<T>(status = HttpStatusCode.BadRequest.description, error = e.message ?: e.toString()),
        )
    }
}

internal suspend fun DefaultWebSocketServerSession.reject(reason: String) {
    // Shown by the client. A close reason holds up to 123 bytes.
    val message = reason.encodeToByteArray()
    close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, message.decodeToString(0, minOf(message.size, 120))))
}

/** Sends every value of [source] to the client until it disconnects; a failure closes the socket. */
internal suspend inline fun <reified T> DefaultWebSocketServerSession.stream(
    onAddClient: (ApplicationCall) -> Unit,
    onRemoveClient: (ApplicationCall) -> Unit,
    crossinline source: suspend () -> Flow<T>,
) {
    onAddClient(call)
    val job = launch {
        try {
            source().collect { sendSerialized<T>(it) }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            reject(e.message ?: e.toString())
        }
    }
    try {
        for (frame in incoming) {
        }
    } finally {
        job.cancel()
        onRemoveClient(call)
    }
}
