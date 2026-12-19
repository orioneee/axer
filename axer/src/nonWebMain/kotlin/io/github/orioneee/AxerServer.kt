package io.github.orioneee

import io.github.orioneee.internal.remote.server.storageModule
import androidx.compose.material3.SnackbarDuration
import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.axer_already_running
import io.github.orioneee.axer.generated.resources.axer_port_in_use
import io.github.orioneee.axer.generated.resources.server_failed
import io.github.orioneee.axer.generated.resources.server_started_web_ui
import io.github.orioneee.internal.remote.axerWebUiUrl
import io.github.orioneee.internal.remote.server.LOGIN_PATH
import io.github.orioneee.internal.remote.server.accessTokenModule
import io.github.orioneee.internal.remote.server.allowLocalDevOrigins
import io.github.orioneee.internal.remote.server.requireAccessToken
import io.github.orioneee.internal.remote.server.requiredAccessToken
import io.github.orioneee.internal.remote.server.webUiModule
import io.github.orioneee.axer.generated.resources.server_stopped
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.domain.other.DeviceData
import io.github.orioneee.internal.domain.other.EnabledFeathers
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.processors.RoomReader
import io.github.orioneee.internal.remote.server.databaseModule
import io.github.orioneee.internal.remote.server.exceptionsModule
import io.github.orioneee.internal.remote.server.configureSockets
import io.github.orioneee.internal.remote.server.getDeviceData
import io.github.orioneee.internal.remote.server.getLocalIpAddress
import io.github.orioneee.internal.remote.server.isPortInUse
import io.github.orioneee.internal.remote.server.logsModule
import io.github.orioneee.internal.remote.server.mocksModule
import io.github.orioneee.internal.remote.server.requestsModule
import io.github.orioneee.internal.remote.server.whileAppCanServe
import io.github.orioneee.internal.room.dao.AxerExceptionDao
import io.github.orioneee.internal.room.dao.LogsDAO
import io.github.orioneee.internal.room.dao.RequestDao
import io.github.orioneee.internal.room.dao.WebSocketDao
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.internal.utils.AxerLock
import io.github.orioneee.internal.utils.withLock
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.KotlinxWebsocketSerializationConverter
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.application.serverConfig
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.defaultheaders.DefaultHeaders
import io.ktor.server.plugins.origin
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.sendSerialized
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

internal var serverJob: Job? = null

internal expect fun serverNotify(
    message: String,
    duration: SnackbarDuration = SnackbarDuration.Long
)

internal suspend fun checkIfAnotherAxerInstanceIsRunning(port: Int): Pair<Boolean, String?> {
    return try {
        HttpClient().use { client ->
            withTimeoutOrNull(3_000) {
                val body = client.get("http://127.0.0.1:$port/isAxerServer").body<String>()
                val data = Json.decodeFromString<DeviceData>(body)
                println("Axer server is running: ${data.baseAppName} on port $port")
                true to data.baseAppName
            } ?: (false to null)
        }
    } catch (e: Exception) {
        false to null
    }
}

internal expect suspend fun sendNotificationAboutRunningServer(
    ip: String,
    port: Int,
    isRunning: Boolean
)

private val _isServerRunning = MutableStateFlow<AxerServerStatus>(AxerServerStatus.Stopped)
internal val isAxerServerRunning = _isServerRunning.asStateFlow()

private fun getEntity(
    requests: Boolean,
    exceptions: Boolean,
    logs: Boolean,
    database: Boolean,
    isReadOnly: Boolean,
    storage: Boolean,
): EnabledFeathers {
    return EnabledFeathers(
        isEnabledRequests = requests,
        isEnabledExceptions = exceptions,
        isEnabledLogs = logs,
        isEnabledDatabase = database,
        isReadOnly = isReadOnly,
        isEnabledStorage = storage,
        isMockingSupported = true,
    )
}


private val serverLock = AxerLock()

/**
 * Starts the server as a child of [scope]: it stops when that scope is cancelled
 * (e.g. `lifecycleScope`). Use an application-wide scope to keep it running.
 * Anyone on the network can connect unless [AxerConfig.accessToken] is set.
 * Start/stop are synchronized; failures never propagate into [scope].
 */
fun Axer.runServerIfNotRunning(
    scope: CoroutineScope,
    port: Int = AXER_SERVER_PORT,
    readOnly: Boolean = false,
    sendInfoMessages: Boolean = true
) {
    serverLock.withLock {
        if (serverJob?.isActive == true) return
        val job = scope.launch(Dispatchers.IO) {
            try {
                if (!runChecksBeforeStartingServer(port)) return@launch
                val ip = getLocalIpAddress() ?: "localhost"
                _isServerRunning.value = AxerServerStatus.Started(port)
                val webUiUrl = axerWebUiUrl(ip, port)
                println("Axer server started, web UI: $webUiUrl")
                if (sendInfoMessages) {
                    runCatching { serverNotify(getString(Res.string.server_started_web_ui, webUiUrl)) }
                }
                whileAppCanServe {
                    // A new token restarts the server: connections made with the old one must not stay open.
                    AxerSettings.accessToken.asFlow().distinctUntilChanged().collectLatest {
                        coroutineScope {
                            val server = getKtorServer(port, readOnly, sendInfoMessages)
                            try {
                                // Not wait = true: it blocks, and then a new token is never seen.
                                server.start(wait = false)
                                awaitCancellation()
                            } finally {
                                runCatching { server.stop(500, 1000) }
                                connectedClients.value = emptyMap()
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                if (sendInfoMessages) {
                    withContext(NonCancellable) {
                        runCatching { serverNotify(getString(Res.string.server_stopped)) }
                    }
                }
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                if (sendInfoMessages) {
                    runCatching {
                        serverNotify(getString(Res.string.server_failed, e.message ?: "unknown error"))
                    }
                }
            } finally {
                _isServerRunning.value = AxerServerStatus.Stopped
                connectedClients.value = emptyMap()
            }
        }
        serverJob = job
        job.invokeOnCompletion {
            serverLock.withLock {
                if (serverJob === job) serverJob = null
            }
            _isServerRunning.value = AxerServerStatus.Stopped
        }
    }
}

fun Axer.stopServerIfRunning(
    sendInfoMessages: Boolean = true
) {
    val job = serverLock.withLock {
        serverJob.also { serverJob = null }
    }
    if (job?.isActive == true) {
        job.cancel()
        if (sendInfoMessages) {
            serverNotify("Axer server stopped")
        }
    } else {
        if (sendInfoMessages) {
            serverNotify("Axer server is not running")
        }
    }
    _isServerRunning.value = AxerServerStatus.Stopped
    connectedClients.value = emptyMap()
}

private val connectedClients: MutableStateFlow<Map<String, List<String>>> = MutableStateFlow(emptyMap())



internal suspend fun runChecksBeforeStartingServer(port: Int): Boolean {
    val (isRunning, appName) = checkIfAnotherAxerInstanceIsRunning(port)
    if (isRunning) {
        val msg = if (appName != null) {
            getString(Res.string.axer_already_running, port, appName)
        } else {
            getString(Res.string.axer_already_running, port, "Unknown app")
        }
        Axer.e("AxerServer", "Axer already running on port $port: $appName")
        Axer.recordException(IllegalStateException(msg))
        serverNotify(msg)
        return false
    }

    if (isPortInUse(port)) {
        val msg = getString(Res.string.axer_port_in_use, port)
        serverNotify(msg)
        Axer.e("AxerServer", "Port $port is already in use")
        Axer.recordException(IllegalStateException(msg))
        return false
    }

    return true
}


/**
 * @suppress
 */
const val AXER_SERVER_PORT = 53214
private val addClientMutex = Mutex()

@OptIn(FlowPreview::class)
internal fun CoroutineScope.getKtorServer(
    port: Int,
    readOnly: Boolean,
    sendInfoMessages: Boolean
): EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration> {
    val reader = RoomReader()
    // Close inspector connections when the server's scope ends (server stopped).
    coroutineContext[Job]?.invokeOnCompletion { reader.release() }
    val requestDao: RequestDao by IsolatedContext.koin.inject()
    val webSocketDao: WebSocketDao by IsolatedContext.koin.inject()
    val exceptionsDao: AxerExceptionDao by IsolatedContext.koin.inject()
    val logDao: LogsDAO by IsolatedContext.koin.inject()

    val isEnabledRequests = AxerSettings.enableRequestMonitor.asFlow()
    val isEnabledExceptions = AxerSettings.enableExceptionMonitor.asFlow()
    val isEnabledLogs = AxerSettings.enableLogMonitor.asFlow()
    val isEnabledDatabase = AxerSettings.enableDatabaseMonitor.asFlow()
    val isEnabledStorage = AxerSettings.enableStorageMonitor.asFlow()
    val myJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }


    fun onAddClient(call: ApplicationCall) {
        val ip = call.request.origin.remoteHost
        val path = call.request.path()
        launch {
            addClientMutex.withLock {
                val inList = connectedClients.value[ip] ?: emptyList()
                if (inList.isEmpty()) {
                    connectedClients.update {
                        val current = it.toMutableMap()
                        current[ip] = listOf(path)
                        current
                    }
                } else if (!inList.contains(path)) {
                    connectedClients.update {
                        val current = it.toMutableMap()
                        current[ip] = inList + path
                        current
                    }
                }
                println("Added client with IP: $ip and path: $path")
            }
        }
    }

    fun onRemoveClient(
        call: ApplicationCall
    ) {
        val ip = call.request.origin.remoteHost
        val path = call.request.path()
        launch {
            addClientMutex.withLock {
                connectedClients.update { currentClients ->
                    val updatedClients = currentClients.toMutableMap()
                    val inList = updatedClients[ip] ?: emptyList()
                    if (inList.isNotEmpty()) {
                        updatedClients[ip] = inList - path
                        if (updatedClients[ip]?.isEmpty() == true) {
                            updatedClients.remove(ip)
                        }
                    }
                    updatedClients
                }
                println("Removed client with IP: $ip and path: $path")
            }
        }
    }

    val module: Application.() -> Unit = {
        install(WebSockets) {
            pingPeriod = 15.seconds
            timeout = 15.seconds
            maxFrameSize = Long.MAX_VALUE
            masking = false
            contentConverter = KotlinxWebsocketSerializationConverter(myJson)
        }
        install(ContentNegotiation) {
            json(myJson)
        }
        install(DefaultHeaders) {
            header("Content-Type", "application/json")
        }
        allowLocalDevOrigins()
        // Debuggers find devices by /isAxerServer, so it stays open and says that a token is needed.
        requireAccessToken(openPaths = setOf("/", LOGIN_PATH, "/isAxerServer"), acceptCookie = true)
        var previousClients: Set<String> = emptySet()

        launch {
            connectedClients
                .map { it.keys }
                .distinctUntilChanged()
                .collect { currentClients ->
                    val added = currentClients - previousClients
                    val removed = previousClients - currentClients

                    previousClients = currentClients

                    val message = buildString {
                        if (added.isNotEmpty()) {
                            append("Connected: ${added.joinToString("\n")}")
                        }
                        if (removed.isNotEmpty()) {
                            append("Disconnected: ${removed.joinToString("\n")}")
                        }
                    }.let {
                        if(it.endsWith("\n")) it.dropLast(1) else it
                    }
                    if (message.isNotEmpty() && sendInfoMessages) {
                        serverNotify(message, SnackbarDuration.Short)
                    }
                }
        }

        routing {
            webUiModule()
            accessTokenModule()
            requestsModule(
                isEnabledRequests = isEnabledRequests,
                requestsDao = requestDao,
                webSocketDao = webSocketDao,
                readOnly = readOnly,
                onAddClient = ::onAddClient,
                onRemoveClient = ::onRemoveClient,
            )
            exceptionsModule(
                isEnabledExceptions = isEnabledExceptions,
                exceptionsDao = exceptionsDao,
                readOnly = readOnly,
                onAddClient = ::onAddClient,
                onRemoveClient = ::onRemoveClient,
            )
            logsModule(
                isEnabledLogs = isEnabledLogs,
                logsDao = logDao,
                readOnly = readOnly,
                onAddClient = ::onAddClient,
                onRemoveClient = ::onRemoveClient,
            )
            databaseModule(
                isEnabledDatabase = isEnabledDatabase,
                reader = reader,
                readOnly = readOnly,
                onAddClient = ::onAddClient,
                onRemoveClient = ::onRemoveClient,
            )
            storageModule(
                isEnabledStorage = isEnabledStorage,
                readOnly = readOnly,
                onAddClient = ::onAddClient,
                onRemoveClient = ::onRemoveClient,
            )
            mocksModule(
                readOnly = readOnly,
                onAddClient = ::onAddClient,
                onRemoveClient = ::onRemoveClient,
            )

            get("/isAxerServer") {
                try {
                    val deviceData = getDeviceData(readOnly)
                        .copy(isTokenRequired = true.takeIf { requiredAccessToken() != null })
                    call.respond(HttpStatusCode.OK, deviceData)
                } catch (e: Exception) {
                    e.printStackTrace()
                    call.respond(HttpStatusCode.InternalServerError, "Error: ${e.message}")
                }
            }

            webSocket("/ws/isAlive") {
                onAddClient(call)
                launch {
                    try {
                        while (true) {
                            ensureActive()
                            delay(1000L)
                            val time = Clock.System.now().toEpochMilliseconds()
                            sendSerialized("ping - $time")
                        }
                    } catch (e: Exception) {
                    }
                }

                try {
                    for (frame in incoming) {
                    }
                } finally {
                    onRemoveClient(call)
                }
            }
            webSocket("/ws/echo") {
                onAddClient(call)
                try {
                    for (frame in incoming) {
                        if (frame is Frame.Text) {
                            val text = frame.readText()
                            send(Frame.Text(text))
                        }
                    }
                } finally {
                    onRemoveClient(call)
                }
            }
            webSocket("/ws/feathers") {
                sendSerialized(
                    getEntity(
                        requests = isEnabledRequests.first(),
                        exceptions = isEnabledExceptions.first(),
                        logs = isEnabledLogs.first(),
                        database = isEnabledDatabase.first(),
                        isReadOnly = readOnly,
                        storage = isEnabledStorage.first(),
                    )
                )
                onAddClient(call)

                launch {
                    combine(
                        isEnabledRequests,
                        isEnabledExceptions,
                        isEnabledLogs,
                        isEnabledDatabase,
                        isEnabledStorage,
                    ) { requests, exceptions, logs, database, storage ->
                        getEntity(requests, exceptions, logs, database, readOnly, storage)
                    }.collect { feathers ->
                        sendSerialized(feathers)
                    }
                }

                try {
                    for (frame in incoming) {
                    }
                } finally {
                    onRemoveClient(call)
                }
            }
        }
    }

    // A child of this scope: cancelling it stops the server.
    val config = serverConfig {
        parentCoroutineContext = this@getKtorServer.coroutineContext
        module(module)
    }
    return embeddedServer(CIO, config) {
        connector { this.port = port }
        configureSockets()
    }
}
