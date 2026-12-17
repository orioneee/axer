package io.github.orioneee.internal.remote.server

import io.github.orioneee.internal.domain.other.BaseResponse
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.presentation.screens.requests.list.onClearAllRequests
import io.github.orioneee.internal.room.dao.RequestDao
import io.github.orioneee.internal.room.dao.WebSocketDao
import kotlinx.coroutines.flow.flowOf
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.websocket.sendSerialized
import io.ktor.server.websocket.webSocket
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds


@OptIn(FlowPreview::class)
internal fun Route.requestsModule(
    isEnabledRequests: Flow<Boolean>,
    requestsDao: RequestDao,
    webSocketDao: WebSocketDao,
    readOnly: Boolean,
    onAddClient: suspend (ApplicationCall) -> Unit,
    onRemoveClient: suspend (ApplicationCall) -> Unit,
) {
    reactiveUpdatesSocket(
        path = "/ws/requests",
        isEnabledFlow = { isEnabledRequests },
        initialData = { requestsDao.getAllShortSync() },
        dataFlow = { requestsDao.getAllShort() },
        getId = { it.id },
        onAddClient = onAddClient,
        onRemoveClient = onRemoveClient
    )

    // A WebSocket's messages, as diffs: new ones are appended, trimmed ones deleted.
    reactiveUpdatesSocket(
        path = "/ws/requests/{id}/messages",
        isEnabledFlow = { isEnabledRequests },
        initialData = {
            call.parameters["id"]?.toLongOrNull()?.let { webSocketDao.getMessagesSync(it) }.orEmpty()
        },
        dataFlow = {
            call.parameters["id"]?.toLongOrNull()?.let { webSocketDao.getMessages(it) } ?: flowOf(emptyList())
        },
        getId = { it.id },
        onAddClient = onAddClient,
        onRemoveClient = onRemoveClient
    )

    webSocket("/ws/requests/{id}/connection") {
        val id = call.parameters["id"]?.toLongOrNull()
        if (id == null) {
            call.respond(HttpStatusCode.BadRequest, "Invalid ID")
            return@webSocket
        }
        onAddClient(call)
        try {
            launch {
                combine(webSocketDao.getConnection(id).distinctUntilChanged(), isEnabledRequests) { connection, isEnabled ->
                    isEnabled to connection
                }.debounce(200.milliseconds).collect { (isEnabled, connection) ->
                    sendSerialized(if (isEnabled) connection else null)
                }
            }
            for (frame in incoming) {
            }
        } finally {
            onRemoveClient(call)
        }
    }

    webSocket("/ws/requests/{id}") {
        val id = call.parameters["id"]?.toLongOrNull()
        if (id != null) {
            onAddClient(call)
            if (isEnabledRequests.first()) {
                sendSerialized(requestsDao.getByIdSync(id))
            } else {
                sendSerialized(null)
            }
            launch {
                combine(
                    requestsDao.getById(id)
                        .distinctUntilChanged()
                        .debounce(500.milliseconds),
                    isEnabledRequests
                ) { request, isEnabled ->
                    isEnabled.to(request)
                }.debounce(500.milliseconds)
                    .collect {
                        if (it.first) {
                            sendSerialized(it.second)
                        }
                    }

            }

            try {
                for (frame in incoming) {
                }
            } catch (e: Exception) {
                e.printStackTrace()
            } finally {
                onRemoveClient(call)
            }

        } else {
            call.respond(HttpStatusCode.BadRequest, "Invalid ID")

        }
    }

    get("requests/full") {
        if (isEnabledRequests.first()) {
            val requests = requestsDao.getAllSync()
            val response = BaseResponse(
                status = HttpStatusCode.OK.description,
                data = requests
            )
            call.respond(HttpStatusCode.OK, response)
        } else {
            call.respond(
                HttpStatusCode.BadRequest,
                BaseResponse<List<TransactionFull>>(
                    status = HttpStatusCode.BadRequest.description,
                    error = "Request monitoring is disabled"
                )
            )
        }
    }


    delete("requests") {
        if (readOnly) {
            call.respond(
                HttpStatusCode.MethodNotAllowed,
                BaseResponse<String>(
                    status = HttpStatusCode.MethodNotAllowed.description,
                    error = "Requests deletion is not allowed in read-only mode"
                )
            )
            return@delete
        }
        if (isEnabledRequests.first()) {
            requestsDao.deleteAll()
            onClearAllRequests()
            call.respond(HttpStatusCode.OK,
                BaseResponse(
                    status = HttpStatusCode.OK.description,
                    data = "Requests cleared successfully"
                )
            )
        } else {
            call.respond(
                HttpStatusCode.BadRequest,
                BaseResponse<String>(
                    status = HttpStatusCode.BadRequest.description,
                    error = "Request monitoring is disabled"
                )
            )
        }
    }
    post("/requests/view/{id}") {
        if (isEnabledRequests.first()) {
            val id = call.parameters["id"]?.toIntOrNull()
            if (id != null) {
                requestsDao.markAsViewed(id.toLong())
                call.respond(HttpStatusCode.OK,
                    BaseResponse(
                        status = HttpStatusCode.OK.description,
                        data = "Request with ID $id marked as viewed"
                    )
                )
            } else {
                call.respond(HttpStatusCode.BadRequest,
                    BaseResponse<String>(
                        status = HttpStatusCode.BadRequest.description,
                        error = "Invalid request ID"
                    )
                )
            }
        } else {
            call.respond(
                HttpStatusCode.BadRequest,
                BaseResponse<String>(
                    status = HttpStatusCode.BadRequest.description,
                    error = "Request monitoring is disabled"
                )
            )
        }
    }
}