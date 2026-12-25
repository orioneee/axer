package io.github.orioneee

import io.github.orioneee.axer.generated.resources.Res
import io.github.orioneee.axer.generated.resources.axer_port_in_use
import io.github.orioneee.axer.generated.resources.mcp_server_failed
import io.github.orioneee.axer.generated.resources.mcp_server_started
import io.github.orioneee.axer.generated.resources.mcp_server_stopped
import io.github.orioneee.internal.domain.other.AxerServerStatus
import io.github.orioneee.internal.mcp.McpProtocol
import io.github.orioneee.internal.mcp.McpTools
import io.github.orioneee.internal.remote.server.configureSockets
import io.github.orioneee.internal.remote.server.getLocalIpAddress
import io.github.orioneee.internal.remote.server.isPortInUse
import io.github.orioneee.internal.remote.server.requireAccessToken
import io.github.orioneee.internal.remote.server.whileAppCanServe
import io.github.orioneee.internal.utils.AxerLock
import io.github.orioneee.internal.utils.withLock
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.cio.CIO
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.header
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.RoutingCall
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/**
 * Default port of the MCP server. It differs from [AXER_SERVER_PORT] so both can run at once.
 */
const val AXER_MCP_PORT = 53215

private val _mcpStatus = MutableStateFlow<AxerServerStatus>(AxerServerStatus.Stopped)
internal val axerMcpStatus = _mcpStatus.asStateFlow()

private var mcpJob: Job? = null
private var isMcpAuto = false
private val mcpLock = AxerLock()
private var lastMcpJob: Job? = null

/**
 * Starts an MCP server (Model Context Protocol, Streamable HTTP) so AI agents can read this app's
 * requests, exceptions, logs and databases at `http://<device ip>:[port]/mcp`.
 * [AxerConfig.accessToken] limits access.
 * On an emulator run `adb forward tcp:[port] tcp:[port]` and use localhost.
 *
 * Claude Code: `claude mcp add --transport http axer http://<device ip>:53215/mcp`, with
 * `--header "Authorization: Bearer <token>"` if a token is set.
 *
 * Runs as a child of [scope], like [runServerIfNotRunning]. With [readOnly], agents can't clear data
 * and SQL runs on a read-only connection.
 */
fun Axer.runMcpServerIfNotRunning(
    scope: CoroutineScope,
    port: Int = AXER_MCP_PORT,
    readOnly: Boolean = false,
    sendInfoMessages: Boolean = true,
) = startMcpServer(scope, port, readOnly, sendInfoMessages, isAuto = false)

internal fun startMcpServer(
    scope: CoroutineScope, port: Int, readOnly: Boolean, sendInfoMessages: Boolean, isAuto: Boolean,
) {
    val replaced = mcpLock.withLock {
        val running = mcpJob?.takeIf { it.isActive }
        if (running != null && (isAuto || !isMcpAuto)) return
        isMcpAuto = isAuto
        val previous = lastMcpJob
        val job = scope.launch(Dispatchers.IO) {
            previous?.join()
            val owner = currentCoroutineContext()[Job]
            var tools: McpTools? = null
            try {
                if (isPortInUse(port)) {
                    // Failures are always reported: otherwise a busy port looks like a dead button.
                    serverNotify(getString(Res.string.axer_port_in_use, port))
                    return@launch
                }
                coroutineScope {
                    val mcpTools = McpTools(readOnly, this).also { tools = it }
                    val protocol = McpProtocol(mcpTools)
                    var isAnnounced = false
                    whileAppCanServe {
                        val engine = embeddedServer(CIO, configure = {
                            connector {
                                this.port = port
                                host = "0.0.0.0"
                            }
                            configureSockets()
                        }) { mcpModule(protocol) }
                        try {
                            engine.start(wait = false)
                            mcpLock.withLock {
                                if (mcpJob === owner) _mcpStatus.value = AxerServerStatus.Started(port)
                            }
                            if (sendInfoMessages && !isAnnounced) {
                                isAnnounced = true
                                runCatching {
                                    serverNotify(getString(Res.string.mcp_server_started, "${getLocalIpAddress() ?: "localhost"}:$port"))
                                }
                            }
                            awaitCancellation()
                        } finally {
                            // Frees the port before the next start; the engine is not a child of this scope.
                            runCatching { engine.stop(500, 1000) }
                        }
                    }
                }
            } catch (e: CancellationException) {
                val isReplaced = mcpLock.withLock { mcpJob != null && mcpJob !== owner }
                if (sendInfoMessages && !isReplaced) {
                    withContext(NonCancellable) { runCatching { serverNotify(getString(Res.string.mcp_server_stopped)) } }
                }
                throw e
            } catch (e: Throwable) {
                e.printStackTrace()
                runCatching { serverNotify(getString(Res.string.mcp_server_failed, e.message ?: "unknown error")) }
            } finally {
                runCatching { tools?.release() }
            }
        }
        mcpJob = job
        lastMcpJob = job
        job.invokeOnCompletion {
            mcpLock.withLock {
                if (lastMcpJob === job) lastMcpJob = null
                if (mcpJob === job) {
                    mcpJob = null
                    _mcpStatus.value = AxerServerStatus.Stopped
                }
            }
        }
        running
    }
    replaced?.cancel()
}

/** Stops the server started by [runMcpServerIfNotRunning]. */
fun Axer.stopMcpServerIfRunning() {
    val job = mcpLock.withLock { mcpJob.also { mcpJob = null } }
    job?.cancel()
    _mcpStatus.value = AxerServerStatus.Stopped
}

private fun Application.mcpModule(protocol: McpProtocol) {
    requireAccessToken(openPaths = setOf("/"), acceptCookie = false)
    routing {
        post("/mcp") {
            if (!call.isLocalOrigin()) {
                call.respond(HttpStatusCode.Forbidden)
                return@post
            }
            val response = protocol.handle(call.receiveText())
            if (response == null) {
                call.respond(HttpStatusCode.Accepted)
            } else {
                call.respondText(response, ContentType.Application.Json)
            }
        }
        // No server-initiated stream and no sessions: both are optional in Streamable HTTP.
        get("/mcp") { call.respond(HttpStatusCode.MethodNotAllowed) }
        delete("/mcp") { call.respond(HttpStatusCode.MethodNotAllowed) }
        get("/") { call.respondText("Axer MCP server. Endpoint: POST /mcp", ContentType.Text.Plain) }
    }
}

/** Browsers send Origin: refuse pages from other sites (DNS rebinding), as the MCP spec asks. */
private fun RoutingCall.isLocalOrigin(): Boolean {
    val origin = request.header("Origin") ?: return true
    val host = origin.substringAfter("://").substringBefore('/').substringBeforeLast(':').removeSurrounding("[", "]")
    return host == "localhost" || host == "127.0.0.1" || host == "::1"
}
