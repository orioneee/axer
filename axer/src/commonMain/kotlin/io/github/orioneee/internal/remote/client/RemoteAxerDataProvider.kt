package io.github.orioneee.internal.remote.client

import io.github.orioneee.internal.domain.database.SqlQuery
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.StorageEdit
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.requests.data.WebSocketConnection
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage

import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.domain.database.DatabaseData
import io.github.orioneee.internal.domain.database.DatabaseWrapped
import io.github.orioneee.internal.domain.database.EditableRowItem
import io.github.orioneee.internal.domain.database.QueryResponse
import io.github.orioneee.internal.domain.database.RowItem
import io.github.orioneee.internal.domain.exceptions.AxerException
import io.github.orioneee.internal.domain.exceptions.SessionException
import io.github.orioneee.internal.domain.logs.LogLine
import io.github.orioneee.internal.domain.mock.MockConfig
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.MockSettings
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.domain.other.BaseResponse
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.other.EnabledFeathers
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.data.TransactionShort
import io.github.orioneee.internal.remote.BASE64_BODIES
import io.github.orioneee.internal.remote.BODIES_PARAMETER
import io.github.orioneee.internal.remote.PARTS_PARAMETER
import io.github.orioneee.internal.remote.base64Bodies
import io.github.orioneee.internal.remote.readRequest
import io.github.orioneee.internal.remote.withBodies
import io.github.orioneee.internal.remote.server.UpdatesData
import io.github.orioneee.internal.utils.HarSource
import io.github.orioneee.internal.remote.server.requestReplaceAll
import io.github.orioneee.internal.remote.server.toSha256Hash
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.serialization.kotlinx.KotlinxWebsocketSerializationConverter
import io.ktor.serialization.kotlinx.json.json
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import io.ktor.http.Url
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Clock

private const val MAX_SILENT_CLOSES = 3

private val HANDSHAKE_404 = Regex("but was '?404\\b")

/** [AxerDataProvider] over a device's Axer server (the desktop debugger and the web UI). */
class RemoteAxerDataProvider(
    private val serverUrl: String,
    /** Not needed in a browser: there the login cookie goes with every request. */
    accessToken: String? = null,
) : AxerDataProvider {
    val myJson = Json {
        isLenient = true
        ignoreUnknownKeys = true
        serializersModule = base64Bodies
    }
    private val client = HttpClient {
        install(WebSockets.Plugin) {
            contentConverter = KotlinxWebsocketSerializationConverter(
                myJson
            )
        }
        install(ContentNegotiation) {
            json(myJson)
        }
        if (accessToken != null) defaultRequest { bearerAuth(accessToken) }
    }

    @OptIn(DelicateCoroutinesApi::class)
    private inline fun <reified T> webSocketFlowWithSendChannel(
        path: String,
        crossinline addParts: (T, List<ByteArray>) -> T = { data, _ -> data },
        isRetriedOnFailure: Boolean = true,
        noinline request: HttpRequestBuilder.() -> Unit = {},
    ): Pair<Flow<DataState<T>>, SendChannel<String>> {
        val sendChannel = Channel<String>(Channel.UNLIMITED)
        val flow = callbackFlow {
            val uri = Url(serverUrl)
            trySend(DataState.Loading())

            val job = launch {
                var silentCloses = 0
                while (isActive && !isClosedForSend) {
                    var isOpened = false
                    var isAnswered = false
                    var isRejected = false
                    try {
                        client.webSocket(
                            method = HttpMethod.Get,
                            host = uri.host,
                            port = uri.port,
                            path = path,
                            request = request,
                        ) {
                            isOpened = true
                            val parts = ArrayList<ByteArray>()
                            val incomingFrames: ReceiveChannel<Frame> = incoming
                            val outgoingJob = launch {
                                for (msg in sendChannel) {
                                    println("Sending message: $msg to path: $path")
                                    send(Frame.Text(msg))
                                }
                            }

                            try {
                                for (frame in incomingFrames) {
                                    if (frame is Frame.Binary) {
                                        parts += frame.data
                                    } else if (frame is Frame.Text) {
                                        val data = frame.readText()
                                        val obj = myJson.decodeFromString<T>(data)
                                        val mapped = addParts(obj, parts)
                                        parts.clear()
                                        isAnswered = true
                                        trySend(DataState.Success(mapped)).isSuccess
                                    }
                                }
                                // The app could not read the data and says why.
                                withTimeoutOrNull(1_000) { closeReason.await() }
                                    ?.takeIf { it.knownReason == CloseReason.Codes.CANNOT_ACCEPT }
                                    ?.let {
                                        isRejected = true
                                        trySend(DataState.Error(it.message))
                                    }
                            } catch (e: Exception) {
                                throw e
                            } finally {
                                outgoingJob.cancel()
                            }
                        }
                    } catch (e: SerializationException) {
                        // The app speaks a different protocol version: retrying cannot help.
                        trySend(DataState.Error("Incompatible Axer version on the device: ${e.message}"))
                        break
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        println("WebSocket error: ${e.message}")
                    }
                    if (!isRetriedOnFailure) {
                        if (isRejected) break
                        silentCloses = if (isOpened && !isAnswered) silentCloses + 1 else 0
                        if (silentCloses == MAX_SILENT_CLOSES) {
                            trySend(DataState.Error("The app closes the connection without an answer"))
                            break
                        }
                    }

                    delay(1_000)
                }
            }

            awaitClose {
                job.cancel()
                sendChannel.close()
            }
        }.buffer(Channel.UNLIMITED)

        return Pair(flow, sendChannel)
    }


    @OptIn(DelicateCoroutinesApi::class)
    private inline fun <reified T> webSocketFlow(
        path: String,
        crossinline addParts: (T, List<ByteArray>) -> T = { data, _ -> data },
        isRetriedOnFailure: Boolean = true,
        noinline request: HttpRequestBuilder.() -> Unit = {},
    ): Flow<DataState<T>> = webSocketFlowWithSendChannel(
        path = path,
        addParts = addParts,
        isRetriedOnFailure = isRetriedOnFailure,
        request = request,
    ).first.distinctUntilChanged().flowOn(Dispatchers.Default)

    private inline fun <reified T : Any> webSocketUpdatesFlow(
        path: String,
        crossinline getId: (T) -> Long,
        crossinline sorter: (List<T>) -> List<T>
    ): Flow<DataState<List<T>>> {
        val currentState = LinkedHashMap<Long, T>()

        val data = webSocketFlowWithSendChannel<UpdatesData<T>>(path)
        val mapped = data.first.distinctUntilChanged().map { state ->
            when (state) {
                is DataState.Loading -> DataState.Loading()
                is DataState.Error -> DataState.Error(state.message)
                is DataState.Success<*> -> {
                    val update = state.data as UpdatesData<T>
                    if (update.replaceWith.isEmpty() && !update.replaceAll) {
                        update.deleted.forEach { currentState.remove(it) }
                        update.updatedOrCreated.forEach { currentState[getId(it)] = it }
                        // An empty hash marks an intermediate chunk: verify only once the
                        // whole update has arrived.
                        val hashFromServer = update.hash
                        if (hashFromServer.isNotEmpty() &&
                            hashFromServer != currentState.values.toList().toSha256Hash { getId(it) }
                        ) {
                            println("[$path] State mismatch, requesting full list")
                            data.second.trySend(Frame.requestReplaceAll)
                        }
                    } else {
                        currentState.clear()
                        update.replaceWith.forEach { currentState[getId(it)] = it }
                    }
                    DataState.Success(sorter(currentState.values.toList()))
                }
            }
        }.distinctUntilChanged().flowOn(Dispatchers.Default)

        return mapped
    }


    override fun getAllRequests(): Flow<DataState<List<TransactionShort>>> =
        webSocketUpdatesFlow(
            path = "/ws/requests",
            getId = { it.id },
            sorter = { it.sortedWith(compareByDescending<TransactionShort> { it.sendTime }.thenByDescending { it.id }) }
        )

    private suspend inline fun <reified T> safeRequest(
        crossinline requestBlock: suspend () -> HttpResponse
    ): Result<T> {
        return try {
            val response = requestBlock()
            val textBody = response.bodyAsText()
            val resp = withContext(Dispatchers.Default) { myJson.decodeFromString<BaseResponse<T>>(textBody) }
            resp.toResult()
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }


    override fun getDataForExportAsHar(): Flow<HarSource> = channelFlow {
        client.prepareGet("$serverUrl/requests/full") {
            parameter(BODIES_PARAMETER, BASE64_BODIES)
            parameter(PARTS_PARAMETER, 1)
        }.execute { response ->
            if (response.contentType()?.match(ContentType.Application.OctetStream) == true) {
                val channel = response.bodyAsChannel()
                while (true) send(harSource(channel.readRequest(myJson) ?: break))
            } else {
                safeRequest<List<TransactionFull>> { response }.getOrThrow().forEach { send(harSource(it)) }
            }
        }
    }.buffer(Channel.RENDEZVOUS)

    private suspend fun harSource(request: TransactionFull): HarSource {
        val messages = if (request.isWebSocket) {
            withTimeoutOrNull(10_000) {
                getWebSocketMessages(request.id).filterIsInstance<DataState.Success<List<WebSocketMessage>>>().first().data
            }
        } else {
            null
        }
        return HarSource(request, messages)
    }

    override fun getRequestById(id: Long): Flow<DataState<TransactionFull?>> {
        return webSocketFlow<TransactionFull?>(
            path = "/ws/requests/$id",
            addParts = { transaction, parts -> transaction?.withBodies(parts) },
            isRetriedOnFailure = false,
            request = {
                parameter(BODIES_PARAMETER, BASE64_BODIES)
                parameter(PARTS_PARAMETER, 1)
            },
        )
    }

    override fun getWebSocketConnection(id: Long): Flow<DataState<WebSocketConnection?>> =
        webSocketFlow("/ws/requests/$id/connection")

    override fun getWebSocketMessages(id: Long): Flow<DataState<List<WebSocketMessage>>> =
        webSocketUpdatesFlow(
            path = "/ws/requests/$id/messages",
            getId = { it.id },
            sorter = { messages -> messages.sortedBy { it.id } }
        )

    override suspend fun markAsViewed(id: Long): Result<Unit> {
        return safeRequest<String> {
            client.post("$serverUrl/requests/view/$id")
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun deleteAllRequests(): Result<String> {
        return safeRequest {
            client.delete("$serverUrl/requests")
        }
    }

    override fun getAllExceptions(): Flow<DataState<List<AxerException>>> =
        webSocketUpdatesFlow(
            path = "/ws/exceptions",
            getId = { it.id },
            sorter = { it.sortedByDescending { it.time } }
        )

    override suspend fun getSessionEventsByException(id: Long): Result<SessionException> {
        return safeRequest {
            client.get("$serverUrl/exceptions/$id")
        }
    }


    override suspend fun deleteAllExceptions(): Result<Unit> {
        return safeRequest<String> {
            client.delete("$serverUrl/exceptions")
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { Result.failure(it) }
        )
    }

    override fun getAllLogs(): Flow<DataState<List<LogLine>>> =
        webSocketUpdatesFlow(
            path = "/ws/logs",
            getId = { it.id },
            sorter = { it.sortedByDescending { it.id } }
        )


    override fun getStorages(): Flow<DataState<List<KeyValueStoreInfo>>> =
        webSocketFlow("/ws/storage")

    override fun getStorageEntries(storeId: String): Flow<DataState<List<StorageEntry>>> =
        webSocketFlow("/ws/storage/entries?id=${storeId.encodeURLParameter()}")

    override fun getStorageHistory(storeId: String?): Flow<DataState<List<StorageChange>>> =
        webSocketFlow("/ws/storage/history" + (storeId?.let { "?id=${it.encodeURLParameter()}" } ?: ""))

    override suspend fun setStorageValue(edit: StorageEdit): Result<Unit> =
        postJson("/storage/value", edit)

    override suspend fun deleteStorageKey(storeId: String, key: String): Result<Unit> =
        postJson("/storage/delete", StorageEdit(storeId, key))

    override suspend fun revealStorageValue(storeId: String, key: String): Result<StorageEntry> =
        safeRequest {
            client.post("$serverUrl/storage/reveal") {
                contentType(ContentType.Application.Json)
                setBody(StorageEdit(storeId, key))
            }
        }

    override suspend fun clearStorageHistory(storeId: String?): Result<Unit> =
        safeRequest<String> {
            client.delete("$serverUrl/storage/history" + (storeId?.let { "?id=${it.encodeURLParameter()}" } ?: ""))
        }.map { }

    override fun getMocks(): Flow<DataState<MockConfig>> = webSocketFlow("/ws/mocks")

    override suspend fun saveMockRule(rule: MockRule): Result<Unit> = postJson("/mocks/rule", rule)

    override suspend fun deleteMockRule(id: String): Result<Unit> =
        safeRequest<String> { client.delete("$serverUrl/mocks/rule?id=${id.encodeURLParameter()}") }.map { }

    override suspend fun saveMockSettings(settings: MockSettings): Result<Unit> = postJson("/mocks/settings", settings)

    private suspend inline fun <reified T : Any> postJson(path: String, body: T): Result<Unit> =
        safeRequest<String> {
            client.post("$serverUrl$path") {
                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }.map { }

    override suspend fun deleteAllLogs(): Result<Unit> {
        return safeRequest<String> {
            client.delete("$serverUrl/logs")
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { Result.failure(it) }
        )
    }

    override fun getDatabases(): Flow<DataState<List<DatabaseWrapped>>> =
        webSocketFlow("/ws/database")

    override fun getDatabaseContent(
        file: String,
        tableName: String,
        page: Int,
        pageSize: Int,
        sortColumn: String?,
        isDescending: Boolean,
    ): Flow<DataState<DatabaseData>> {
        val sort = sortColumn?.let { "?sort=${it.encodeURLParameter()}&desc=$isDescending" } ?: ""
        return webSocketFlow("/ws/database/${file.encodeURLPathPart()}/${tableName.encodeURLPathPart()}/$page$sort")
    }

    override suspend fun clearTable(file: String, tableName: String): Result<String> {
        return safeRequest<String> {
            client.delete("$serverUrl/database/${file.encodeURLPathPart()}/${tableName.encodeURLPathPart()}")
        }
    }

    override fun getAllQueries(): Flow<DataState<SqlQuery>> {
        // Not webSocketFlow: it skips repeats, and the same query run twice is two queries.
        return webSocketFlowWithSendChannel<JsonElement>("/ws/db_queries") { parameter("format", "log") }
            .first
            .map { state ->
                when (state) {
                    is DataState.Success -> DataState.Success(
                        (state.data as? JsonPrimitive)?.let { SqlQuery(it.content) }
                            ?: myJson.decodeFromJsonElement<SqlQuery>(state.data)
                    )

                    is DataState.Error -> DataState.Error(state.message)
                    is DataState.Loading -> DataState.Loading()
                }
            }
    }

    override suspend fun updateCell(
        file: String,
        tableName: String,
        editableItem: EditableRowItem
    ): Result<Unit> {
        return safeRequest<String> {
            client.post("$serverUrl/database/cell/${file.encodeURLPathPart()}/${tableName.encodeURLPathPart()}") {
                contentType(ContentType.Application.Json)
                setBody(editableItem)
            }
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun deleteRow(
        file: String,
        tableName: String,
        row: RowItem
    ): Result<Unit> {
        return safeRequest<String> {
            client.delete("$serverUrl/database/row/${file.encodeURLPathPart()}/${tableName.encodeURLPathPart()}") {
                contentType(ContentType.Application.Json)
                setBody(row)
            }
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun executeRawQuery(file: String, query: String): Result<Unit> {
        return safeRequest<String> {
            client.post("$serverUrl/ws/db_queries/execute/${file.encodeURLPathPart()}") {
                contentType(ContentType.Text.Plain)
                setBody(query)
            }
        }.fold(
            onSuccess = { Result.success(Unit) },
            onFailure = { Result.failure(readableSqlError(it)) }
        )
    }


    override fun executeRawQueryAndGetUpdates(
        file: String,
        query: String
    ): Flow<Result<QueryResponse>> = channelFlow {
        val uri = Url(serverUrl)
        var isAnswered = false
        try {
            client.webSocket(
                method = HttpMethod.Get,
                host = uri.host,
                port = uri.port,
                path = "/ws/db_queries/execute_and_get_updates/${file.encodeURLPathPart()}"
            ) {
                send(Frame.Text(query))
                for (frame in incoming) {
                    if (frame !is Frame.Text) continue
                    val result = myJson.decodeFromString<BaseResponse<QueryResponse>>(frame.readText()).toResult()
                    isAnswered = true
                    this@channelFlow.send(result.fold({ Result.success(it) }, { Result.failure(readableSqlError(it)) }))
                }
            }
            if (!isAnswered) send(Result.failure(Exception("The query was not run")))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            send(Result.failure(e))
        }
    }

    private fun readableSqlError(error: Throwable): Exception {
        val message = error.message ?: "Unknown error"
        val readable = message.replace("Error code: 1, message: ", "").replaceFirstChar { it.uppercase() }
        return Exception(readable.ifBlank { message })
    }

    data class ConnectionState(
        val isConnected: Boolean,
        val rtt: Long,
        val isTokenRejected: Boolean = false,
    )

    /** The server is there but doesn't let this client in: its token was set or changed. */
    private suspend fun checkTokenRejected(): Boolean = try {
        client.get("$serverUrl/auth/check").status == HttpStatusCode.Unauthorized
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    @OptIn(DelicateCoroutinesApi::class)
    fun connectionFlow(): StateFlow<ConnectionState> = callbackFlow {
        val uri = Url(serverUrl)

        val job = launch {
            var isTokenRejected = false
            while (isActive) {
                try {
                    client.webSocket(
                        method = HttpMethod.Get,
                        host = uri.host,
                        port = uri.port,
                        path = "/ws/echo"
                    ) {
                        val sender = launch {
                            while (isActive) {
                                val sentTime = Clock.System.now().toEpochMilliseconds()
                                send(Frame.Text(sentTime.toString()))
                                delay(100.milliseconds)
                            }
                        }

                        for (frame in incoming) {
                            if (frame is Frame.Text) {
                                val text = frame.readText()
                                val sentTime = text.toLongOrNull() ?: 0

                                val rtt = Clock.System.now().toEpochMilliseconds() - sentTime
                                trySend(ConnectionState(true, rtt)).isSuccess
                            }
                        }

                        sender.cancel()
                    }

                    delay(1_000)

                } catch (e: Exception) {
                    if (e.message?.contains(HANDSHAKE_404) == true) {
                        println("connectionFlow: server returned 404, stopping reconnects")
                        break
                    } else {
                        println("connectionFlow error: ${e.message}, retrying in 2s")
                        // At once: the check below may wait for a device that is gone.
                        trySend(ConnectionState(false, 0L, isTokenRejected)).isSuccess
                        isTokenRejected = checkTokenRejected()
                        trySend(ConnectionState(false, 0L, isTokenRejected)).isSuccess
                        delay(2_000)
                    }
                }
            }
        }

        awaitClose { job.cancel() }
    }.stateIn(
        scope = GlobalScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ConnectionState(true, 0L)
    )


    private val connection = connectionFlow()

    @OptIn(FlowPreview::class)
    val connectedFlow: Flow<Boolean> = connection.map { it.isConnected }
    val tokenRejectedFlow: Flow<Boolean> = connection.map { it.isTokenRejected }
    val pingFlow: Flow<Int> = connection
        .map { it.rtt.toDouble() }
        .filter { it != 0.0 }
        .runningFold(emptyList<Double>()) { acc, value ->
            (acc + value).takeLast(50)
        }
        .sample(500.milliseconds)
        .map { list ->
            if (list.isEmpty()) 0
            else {
                val sorted = list.sorted()
                val index = ((sorted.size - 1) * 0.7).toInt() // 70-й процентиль
                sorted[index].toInt()
            }
        }


    @OptIn(FlowPreview::class, DelicateCoroutinesApi::class)
    override fun isConnected(): Flow<Boolean> = connectedFlow

    val enabledFeathersFlow = webSocketFlow<EnabledFeathers>("/ws/feathers")
        .stateIn(
            scope = GlobalScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DataState.Loading()
        )


    @OptIn(DelicateCoroutinesApi::class)
    override fun getEnabledFeatures(): Flow<DataState<EnabledFeathers>> = enabledFeathersFlow


    override fun isServerRunning(): Flow<AxerServerStatus> = flowOf(AxerServerStatus.NotSupported)


    suspend fun close() {
        client.close()
    }
}
