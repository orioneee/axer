package io.github.orioneee.internal.remote.server

import io.github.orioneee.internal.remote.BASE64_BODIES
import io.github.orioneee.internal.remote.BODIES_PARAMETER
import io.github.orioneee.internal.remote.PARTS_PARAMETER
import io.github.orioneee.internal.remote.base64Bodies
import io.github.orioneee.internal.remote.sendBodies
import io.github.orioneee.internal.remote.withoutBodies
import io.github.orioneee.internal.remote.writeEnd
import io.github.orioneee.internal.remote.writeFailure
import io.github.orioneee.internal.remote.writeRequest
import io.ktor.http.ContentType
import io.ktor.server.response.respondBytesWriter
import io.ktor.utils.io.writeStringUtf8
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.WebSocketSession
import io.ktor.websocket.close
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.serialization.json.Json
import io.github.orioneee.internal.domain.other.BaseResponse
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.presentation.screens.requests.list.onClearAllRequests
import io.github.orioneee.internal.room.dao.RequestDao
import io.github.orioneee.internal.room.dao.WebSocketDao
import kotlinx.coroutines.flow.flowOf
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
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
            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Invalid ID"))
            return@webSocket
        }
        trackClient(onAddClient, onRemoveClient) {
            launch {
                combine(webSocketDao.getConnection(id).distinctUntilChanged(), isEnabledRequests) { connection, isEnabled ->
                    isEnabled to connection
                }.debounce(200.milliseconds).collect { (isEnabled, connection) ->
                    sendSerialized(if (isEnabled) connection else null)
                }
            }
            for (frame in incoming) {
            }
        }
    }

    webSocket("/ws/requests/{id}") {
        val id = call.parameters["id"]?.toLongOrNull()
        if (id == null) {
            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "Invalid ID"))
            return@webSocket
        }
        val json = if (call.hasCompactBodies) compactBodiesJson else plainBodiesJson
        val isInParts = call.isInParts
        trackClient(onAddClient, onRemoveClient) {
            if (!isEnabledRequests.first()) sendSerialized<TransactionFull?>(null)
            launch {
                try {
                    combine(requestsDao.getChangesById(id), isEnabledRequests) { _, isEnabled -> isEnabled }
                        .conflate()
                        .collect { isEnabled ->
                            if (isEnabled) {
                                sendRequest(requestsDao.getByIdSync(id), json, isInParts)
                                delay(300.milliseconds)
                            }
                        }
                } catch (e: Throwable) {
                    if (e is CancellationException) throw e
                    reject(e.toString())
                }
            }
            for (frame in incoming) {
            }
        }
    }

    get("requests/full") {
        if (isEnabledRequests.first()) {
            val json = if (call.hasCompactBodies) compactBodiesJson else plainBodiesJson
            val ids = requestsDao.getAllIds()
            if (call.isInParts) {
                call.response.header(HttpHeaders.ContentType, ContentType.Application.OctetStream.toString())
                call.respondBytesWriter {
                    try {
                        for (id in ids) writeRequest(requestsDao.getByIdSync(id) ?: continue, json)
                        writeEnd()
                    } catch (e: Throwable) {
                        if (e is CancellationException) throw e
                        writeFailure(e.toString())
                    }
                }
                return@get
            }
            call.respondBytesWriter(ContentType.Application.Json) {
                writeStringUtf8("{\"status\":\"${HttpStatusCode.OK.description}\",\"data\":[")
                var isFirst = true
                for (id in ids) {
                    val request = requestsDao.getByIdSync(id) ?: continue
                    if (!isFirst) writeStringUtf8(",")
                    isFirst = false
                    writeStringUtf8(json.encodeToString(request))
                }
                writeStringUtf8("]}")
            }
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
            val id = call.parameters["id"]?.toLongOrNull()
            if (id != null) {
                requestsDao.updateViewed(id, true)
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

private suspend fun WebSocketSession.sendRequest(request: TransactionFull?, json: Json, isInParts: Boolean) {
    if (isInParts) request?.sendBodies { send(Frame.Binary(true, it)) }
    val text = if (isInParts) request?.withoutBodies() else request
    send(Frame.Text(json.encodeToString<TransactionFull?>(text)))
}

private val plainBodiesJson = Json
private val compactBodiesJson = Json { serializersModule = base64Bodies }

private val ApplicationCall.hasCompactBodies: Boolean
    get() = request.queryParameters[BODIES_PARAMETER] == BASE64_BODIES

private val ApplicationCall.isInParts: Boolean
    get() = request.queryParameters[PARTS_PARAMETER] != null
