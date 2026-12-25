package io.github.orioneee.internal.mcp

import io.github.orioneee.internal.domain.mock.BodyEdit
import io.github.orioneee.internal.domain.mock.MockAction
import io.github.orioneee.internal.domain.mock.MockDelay
import io.github.orioneee.internal.domain.mock.MockError
import io.github.orioneee.internal.domain.mock.MockException
import io.github.orioneee.internal.domain.mock.MockHeader
import io.github.orioneee.internal.domain.mock.MockRule
import io.github.orioneee.internal.domain.mock.describe
import io.github.orioneee.internal.mock.MockStore
import kotlin.random.Random
import io.github.orioneee.internal.domain.storage.KeyValueStoreInfo
import io.github.orioneee.internal.domain.storage.StorageChange
import io.github.orioneee.internal.domain.storage.StorageEdit
import io.github.orioneee.internal.domain.storage.StorageEntry
import io.github.orioneee.internal.domain.storage.StorageValueType
import io.github.aakira.napier.LogLevel
import io.github.orioneee.internal.LocalAxerDataProvider
import io.github.orioneee.internal.domain.database.QueryResponse
import io.github.orioneee.internal.domain.exceptions.SessionEvent
import io.github.orioneee.internal.domain.other.DataState
import io.github.orioneee.internal.domain.requests.ResponseShort
import io.github.orioneee.internal.domain.requests.data.TransactionShort
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage
import io.github.orioneee.internal.domain.requests.data.WebSocketStatus
import io.github.orioneee.internal.domain.requests.data.closeDescription
import io.github.orioneee.internal.domain.requests.data.lifetimeMs
import io.github.orioneee.internal.domain.requests.data.webSocketStatus
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.github.orioneee.internal.koin.IsolatedContext
import io.github.orioneee.internal.logger.formateAsDate
import io.github.orioneee.internal.logger.formateAsPreciseTime
import io.github.orioneee.internal.processors.RoomReader
import io.github.orioneee.internal.remote.server.getDeviceData
import io.github.orioneee.internal.room.AxerDatabase
import io.github.orioneee.internal.storage.AxerSettings
import io.github.orioneee.internal.utils.AxerLock
import io.github.orioneee.internal.utils.readableBody
import io.github.orioneee.internal.utils.CURL_BODY_FILE
import io.github.orioneee.internal.utils.HarSource
import io.github.orioneee.internal.utils.streamHarJson
import io.github.orioneee.internal.utils.isRequestBodyMissing
import io.github.orioneee.internal.utils.toCurl
import io.github.orioneee.internal.utils.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Clock

/** A tool failed in a way the agent can fix: reported as a tool result with isError = true. */
internal class ToolFailure(message: String) : Exception(message)

/** The tool name itself is unknown: reported as a JSON-RPC error. */
internal class UnknownTool(name: String) : Exception("Unknown tool: $name")

/**
 * The tools Axer offers over MCP. Everything the in-app UI shows is reachable here:
 * HTTP traffic, crashes, logs, databases, the live SQL journal and HAR export.
 * With [readOnly], destructive tools are not offered and SQL runs on a read-only connection.
 */
internal class McpTools(
    private val readOnly: Boolean,
    scope: CoroutineScope,
) {
    private val provider = LocalAxerDataProvider(IsolatedContext.koin.get<AxerDatabase>())
    private val reader = RoomReader()

    private val journal = ArrayDeque<Pair<Long, String>>()
    private val journalLock = AxerLock()

    init {
        scope.launch {
            provider.getAllQueries().collect { state ->
                if (state is DataState.Success) journalLock.withLock {
                    journal.addLast(Clock.System.now().toEpochMilliseconds() to state.data.sql)
                    while (journal.size > MAX_JOURNAL) journal.removeFirst()
                }
            }
        }
    }

    fun release() {
        provider.release()
        reader.release()
    }

    private val tools: List<Tool> = buildList {
        add(Tool("get_app_info", "App info",
            "Device, app, Axer version, which monitors are on, access mode and how many records each section holds. Call this first.",
            emptyList()) { appInfo() })

        // Requests
        add(Tool("list_requests", "List HTTP requests",
            "Captured HTTP requests and WebSocket connections, newest first: id, method, status, duration, time and URL. A WebSocket's status is open, closed with its code, or failed, followed by its sent (↑) and received (↓) message counts. Use get_request(id) for headers and bodies, get_websocket_messages(id) for a WebSocket's messages.",
            listOf(
                Param("query", "string", "Case-insensitive text to find in the method, host, path or status."),
                Param("kind", "string", "Only plain HTTP requests or only WebSockets.", enum = listOf("all", "http", "websocket")),
                Param("method", "string", "Only this HTTP method, e.g. GET."),
                Param("status", "string", "2xx, 3xx, 4xx, 5xx, error (4xx/5xx or network failure), failed (network failure only), pending, or an exact code."),
                Param("host", "string", "Only hosts containing this text."),
                Param("include_maps", "boolean", "Include requests of map SDKs (Mapbox), hidden by default."),
                Param("limit", "integer", "Max rows, default 50, up to 500."),
                Param("offset", "integer", "Rows to skip, for paging."),
            )) { listRequests(it) })
        add(Tool("get_request", "Get a request",
            "One request with headers and bodies. Bodies are cut at max_body_chars (default 4000); continue with body_offset or pass full_body=true for everything. Image bodies are attached as images when full_body=true. Auth and cookie headers are hidden unless show_secrets=true.",
            listOf(
                Param("id", "integer", "Request id from list_requests.", required = true),
                Param("part", "string", "Which side to return.", enum = listOf("all", "request", "response")),
                Param("max_body_chars", "integer", "Body characters per call, default 4000."),
                Param("body_offset", "integer", "Start the bodies at this character, to read the next slice."),
                Param("full_body", "boolean", "Return the whole body, however large."),
                Param("pretty_json", "boolean", "Re-indent JSON bodies before slicing."),
                Param("show_secrets", "boolean", "Show Authorization, Cookie and API key headers."),
            )) { getRequest(it) })
        add(Tool("wait_for_request", "Wait for a request",
            "Blocks until a new request matching the filters finishes (or fails), then returns it. Use after triggering an action in the app.",
            listOf(
                Param("url_contains", "string", "Text the URL must contain."),
                Param("method", "string", "HTTP method to match."),
                Param("include_maps", "boolean", "Include requests of map SDKs (Mapbox), hidden by default."),
                Param("timeout_seconds", "integer", "How long to wait, default 30, up to 300."),
            )) { waitForRequest(it) })
        add(Tool("get_websocket_messages", "Get WebSocket messages",
            "Messages of a WebSocket connection (a list_requests row with a ws or wss URL), oldest to newest, ending with the most recent match: id, time since the connection opened, direction (↑ sent by the app, ↓ received), size and payload. Payloads are cut at max_chars; binary ones are Base64. Each connection keeps its last 2000 messages.",
            listOf(
                Param("id", "integer", "The WebSocket's request id from list_requests.", required = true),
                Param("direction", "string", "Only messages the app sent or only those it received.", enum = listOf("all", "sent", "received")),
                Param("query", "string", "Case-insensitive text the payload must contain."),
                Param("limit", "integer", "Max messages, default 50, up to 500."),
                Param("offset", "integer", "Skip this many of the newest matches, to page back in time."),
                Param("max_chars", "integer", "Payload characters per message, default 1000."),
                Param("pretty_json", "boolean", "Re-indent JSON payloads."),
            )) { getWebSocketMessages(it) })
        add(Tool("wait_for_websocket_message", "Wait for a WebSocket message",
            "Blocks until a new message matching the filters is sent or received on a WebSocket, then returns it. Use after triggering an action in the app.",
            listOf(
                Param("id", "integer", "The WebSocket's request id. Default: the newest open WebSocket whose URL matches url_contains."),
                Param("url_contains", "string", "Text the WebSocket's URL must contain, when id is not given."),
                Param("direction", "string", "Wait only for a sent or only for a received message.", enum = listOf("any", "sent", "received")),
                Param("contains", "string", "Case-insensitive text the payload must contain."),
                Param("timeout_seconds", "integer", "How long to wait, default 30, up to 300."),
                Param("max_chars", "integer", "Payload characters to return, default 4000."),
            )) { waitForWebSocketMessage(it) })
        add(Tool("export_har", "Export HAR",
            "Captured requests as a HAR 1.2 JSON document, sliced like bodies.",
            listOf(
                Param("ids", "array", "Only these request ids. Default: all.", itemsType = "integer"),
                Param("include_maps", "boolean", "Include requests of map SDKs (Mapbox), hidden by default."),
                Param("max_chars", "integer", "Characters per call, default 20000."),
                Param("offset", "integer", "Start at this character."),
                Param("full", "boolean", "Return the whole document."),
            )) { exportHar(it) })
        add(Tool("export_curl", "Export cURL",
            "One HTTP request as a curl command for a POSIX shell, sliced like bodies. Auth and cookie headers are hidden unless show_secrets=true.",
            listOf(
                Param("id", "integer", "Request id from list_requests.", required = true),
                Param("show_secrets", "boolean", "Put the real Authorization, Cookie and API key headers in the command."),
                Param("max_chars", "integer", "Characters per call, default 20000."),
                Param("offset", "integer", "Start at this character."),
                Param("full", "boolean", "Return the whole command."),
            )) { exportCurl(it) })

        // Exceptions
        add(Tool("list_exceptions", "List exceptions",
            "Recorded crashes and caught exceptions, newest first.",
            listOf(
                Param("query", "string", "Text to find in the exception name or message."),
                Param("fatal_only", "boolean", "Only crashes."),
                Param("limit", "integer", "Max rows, default 50."),
            )) { listExceptions(it) })
        add(Tool("get_exception", "Get an exception",
            "Full stack trace plus the requests, logs and exceptions that happened before it.",
            listOf(
                Param("id", "integer", "Exception id from list_exceptions.", required = true),
                Param("events_before", "integer", "How many earlier events to include, default 30."),
            )) { getException(it) })

        // Logs
        add(Tool("get_logs", "Get logs",
            "Log lines, oldest to newest, ending with the most recent match.",
            listOf(
                Param("min_level", "string", "Lowest level to include.", enum = listOf("V", "D", "I", "W", "E", "A")),
                Param("tag", "string", "Only tags containing this text."),
                Param("query", "string", "Text to find in the message or tag."),
                Param("since_ms", "integer", "Only lines at or after this epoch time in ms."),
                Param("limit", "integer", "Max lines, default 200, up to 5000."),
            )) { getLogs(it) })

        // Databases
        add(Tool("list_databases", "List databases",
            "Room/SQLite databases of the app with their tables, row and column counts.",
            emptyList()) { listDatabases() })
        add(Tool("describe_table", "Describe a table",
            "Columns with types, primary key and nullability, the row count and the CREATE statements of the table and its indexes.",
            listOf(
                Param("database", "string", "Database name from list_databases.", required = true),
                Param("table", "string", "Table name.", required = true),
            )) { describeTable(it) })
        add(Tool("read_table", "Read table rows",
            "Rows of a table, optionally sorted.",
            listOf(
                Param("database", "string", "Database name from list_databases.", required = true),
                Param("table", "string", "Table name.", required = true),
                Param("limit", "integer", "Max rows, default 50, up to 1000."),
                Param("offset", "integer", "Rows to skip."),
                Param("order_by", "string", "Column to sort by."),
                Param("descending", "boolean", "Sort descending."),
                Param("max_cell_chars", "integer", "Cut longer values, default 200."),
            )) { readTable(it) })
        add(Tool("query_sql", "Run SQL",
            if (readOnly) "Runs SQLite statements on a read-only connection. Several statements may be separated by ';'; the last result is returned."
            else "Runs SQLite statements, including INSERT, UPDATE and DELETE (use these to edit cells or delete rows). Several statements may be separated by ';'; the last result is returned. The app sees changes immediately.",
            listOf(
                Param("database", "string", "Database name from list_databases.", required = true),
                Param("sql", "string", "SQL to run.", required = true),
                Param("max_rows", "integer", "Max rows to return, default 200."),
                Param("max_cell_chars", "integer", "Cut longer values, default 500."),
            ), readOnly = readOnly, destructive = !readOnly) { querySql(it) })
        add(Tool("recent_sql", "Recent SQL",
            "SQL the app ran against its databases since the MCP server started (the live journal), newest last.",
            listOf(
                Param("query", "string", "Text to find in the statement."),
                Param("limit", "integer", "Max statements, default 50."),
            )) { recentSql(it) })

        // Key-value storage
        add(Tool("list_storages", "List key-value stores",
            "The app's key-value stores: SharedPreferences files, UserDefaults suites, DataStore and other registered stores, and, when the secure storage monitor is on, Keychain items and Android Keystore keys. Gives each store's id for get_storage.",
            emptyList()) { listStorages() })
        add(Tool("get_storage", "Read a key-value store",
            "Keys of a store with their type and value. Values of secure stores (Keychain) are masked unless reveal_secrets is true.",
            listOf(
                Param("store", "string", "Store id or name from list_storages.", required = true),
                Param("query", "string", "Case-insensitive text the key or value must contain."),
                Param("limit", "integer", "Max keys, default 200, up to 1000."),
                Param("offset", "integer", "Skip this many keys."),
                Param("max_chars", "integer", "Value characters per key, default 500."),
                Param("reveal_secrets", "boolean", "Show the values of secure stores in clear."),
            )) { getStorage(it) })
        add(Tool("get_storage_history", "Key-value changes",
            "Changes to key-value stores since the app started, oldest first: time, store, key, and old → new value. Covers stores that report changes (SharedPreferences, UserDefaults, DataStore, registered stores); the last 2000 changes are kept.",
            listOf(
                Param("store", "string", "Only this store (id or name)."),
                Param("key", "string", "Only keys containing this text."),
                Param("limit", "integer", "Max changes, default 100, up to 2000."),
                Param("max_chars", "integer", "Value characters per side, default 300."),
            )) { getStorageHistory(it) })
        add(Tool("wait_for_storage_change", "Wait for a key-value change",
            "Blocks until a store changes (optionally a given store or key), then returns the change. Use after triggering an action in the app.",
            listOf(
                Param("store", "string", "Only this store (id or name)."),
                Param("key", "string", "Only keys containing this text."),
                Param("timeout_seconds", "integer", "How long to wait, default 30, up to 300."),
            )) { waitForStorageChange(it) })

        // Mocking
        add(Tool("list_mocks", "List mock rules",
            "Rules that change the app's HTTP traffic: whether mocking is on, the delay of every request, and each rule with its id, matcher and effect. The first enabled rule that matches a request applies.",
            emptyList()) { listMocks() })

        if (!readOnly) {
            add(Tool("save_mock_rule", "Add or change a mock rule",
                "Makes the app's matching HTTP requests get a fixed response, an edited server response, an error or a delay, or go to another URL. A new rule goes on top; with id, the whole rule is replaced. Saving an enabled rule turns mocking on. Rules survive app restarts: delete_mock_rule when done.",
                listOf(
                    Param("id", "string", "Rule to replace, from list_mocks. Omit to add one."),
                    Param("name", "string", "What the rule is for."),
                    Param("enabled", "boolean", "Default true."),
                    Param("method", "string", "HTTP method. Default: any."),
                    Param("url", "string", "host/path, where * is any text. Start with / for any host; add ?name=value to require query parameters. Default: every request."),
                    Param("body_contains", "string", "Text the request body must contain, e.g. a GraphQL operation name."),
                    Param("action", "string", "respond: answer with status, headers and body without calling the server. edit: call the server and apply status, headers, json_set, json_remove and regex to its response; with none of them the rule only delays. timeout, no_internet: fail the request. redirect: call redirect_to instead.",
                        required = true, enum = listOf("respond", "edit", "timeout", "no_internet", "redirect")),
                    Param("status", "integer", "Response status. Default: 200 for respond, the server's for edit."),
                    Param("headers", "array", "\"Name: value\" strings. For edit, an empty value removes the header.", itemsType = "string"),
                    Param("body", "string", "Response body for respond."),
                    Param("json_set", "array", "\"path=value\" strings, e.g. user.name=Ann, items[0].price=5, items[*].tags=[]. The value is JSON or plain text.", itemsType = "string"),
                    Param("json_remove", "array", "Paths to remove.", itemsType = "string"),
                    Param("regex", "string", "Pattern to replace in the response body, after the JSON changes."),
                    Param("replacement", "string", "What regex matches become; $1 is a group. Default: nothing."),
                    Param("redirect_to", "string", "For redirect. https://host:port keeps the path; host/path or /path replaces it, and each * there is the text of a * in url, counted from the end. The query is kept unless given."),
                    Param("delay_ms", "integer", "Delay before the response."),
                    Param("max_delay_ms", "integer", "With delay_ms, makes the delay random between the two."),
                ), readOnly = false, destructive = true) { saveMockRule(it) })
            add(Tool("delete_mock_rule", "Delete a mock rule", "Deletes a rule from list_mocks.",
                listOf(Param("id", "string", "Rule id.", required = true)),
                readOnly = false, destructive = true) { args ->
                val id = args.requireString("id")
                if (MockStore.config.value.rules.none { it.id == id }) throw ToolFailure("No mock rule with id $id")
                MockStore.delete(id)
                done("Rule $id deleted.")
            })
            add(Tool("set_mocking", "Switch mocking", "Turns all rules and delays on or off, and sets the delay of every request.",
                listOf(
                    Param("enabled", "boolean", "Off keeps the rules and the delay but applies none. Default: on with a delay_ms above 0, else unchanged."),
                    Param("delay_ms", "integer", "Delay of every request; 0 removes it. Default: unchanged."),
                    Param("max_delay_ms", "integer", "With delay_ms, makes the delay random between the two."),
                ), readOnly = false, destructive = true) { setMocking(it) })
            add(Tool("set_storage_value", "Set a key-value entry",
                "Writes a value into a store, as the app would. Adds the key if it does not exist.",
                listOf(
                    Param("store", "string", "Store id or name.", required = true),
                    Param("key", "string", "The key.", required = true),
                    Param("value", "string", "The value as text: numbers and booleans as written, a set as a JSON array of strings.", required = true),
                    Param("type", "string", "Value type. Default: the key's current type, or string for a new key.",
                        enum = StorageValueType.entries.filter { it.isEditable }.map { it.name.lowercase() }),
                ), readOnly = false, destructive = true) { setStorageValue(it) })
            add(Tool("delete_storage_key", "Delete a key-value entry",
                "Removes a key from a store (or deletes a Keychain item or Keystore key).",
                listOf(
                    Param("store", "string", "Store id or name.", required = true),
                    Param("key", "string", "The key, as get_storage shows it.", required = true),
                ), readOnly = false, destructive = true) { deleteStorageKey(it) })
            add(Tool("clear_requests", "Clear requests", "Deletes every captured request.", emptyList(),
                readOnly = false, destructive = true) { provider.deleteAllRequests().getOrThrow(); done("Requests cleared.") })
            add(Tool("clear_exceptions", "Clear exceptions", "Deletes every recorded exception.", emptyList(),
                readOnly = false, destructive = true) { provider.deleteAllExceptions().getOrThrow(); done("Exceptions cleared.") })
            add(Tool("clear_logs", "Clear logs", "Deletes every log line.", emptyList(),
                readOnly = false, destructive = true) { provider.deleteAllLogs().getOrThrow(); done("Logs cleared.") })
            add(Tool("clear_table", "Clear a table", "Deletes every row of an app table.",
                listOf(
                    Param("database", "string", "Database name.", required = true),
                    Param("table", "string", "Table name.", required = true),
                ), readOnly = false, destructive = true) {
                val db = it.requireString("database")
                val table = it.requireString("table")
                reader.clearTable(db, table)
                done("Table $table cleared.")
            })
        }
    }.also { list -> check(list.map { it.name }.toSet().size == list.size) }

    private val byName = tools.associateBy { it.name }

    fun definitions(): JsonArray = buildJsonArray {
        tools.forEach { tool ->
            add(buildJsonObject {
                put("name", tool.name)
                put("title", tool.title)
                put("description", tool.description)
                put("inputSchema", schemaOf(tool.params))
                putJsonObject("annotations") {
                    put("title", tool.title)
                    put("readOnlyHint", tool.readOnly)
                    put("destructiveHint", tool.destructive)
                    put("openWorldHint", false)
                }
            })
        }
    }

    suspend fun call(params: JsonObject): JsonObject {
        val name = (params["name"] as? JsonPrimitive)?.contentOrNull ?: throw UnknownTool("(missing)")
        val tool = byName[name] ?: throw UnknownTool(name)
        val args = McpArgs(params["arguments"] as? JsonObject ?: JsonObject(emptyMap()))
        val (content, isError) = try {
            tool.run(args) to false
        } catch (e: CancellationException) {
            throw e
        } catch (e: ToolFailure) {
            listOf(text(e.message.orEmpty())) to true
        } catch (e: Throwable) {
            listOf(text("${e::class.simpleName}: ${e.message}")) to true
        }
        return buildJsonObject {
            put("content", JsonArray(content))
            put("isError", isError)
        }
    }

    // region App

    private suspend fun appInfo(): List<JsonObject> {
        val device = getDeviceData(readOnly)
        fun on(value: Boolean) = if (value) "on" else "off"
        return done(buildString {
            appendLine("App: ${device.baseAppName ?: "unknown (the app can set Axer.configure { appName = ... })"}")
            appendLine("Device: ${device.readableDeviceName}, ${device.osName} ${device.osVersion}")
            appendLine("Axer: ${device.axerVersion}")
            appendLine(
                "Monitors: requests ${on(AxerSettings.enableRequestMonitor.get())}, " +
                    "exceptions ${on(AxerSettings.enableExceptionMonitor.get())}, " +
                    "logs ${on(AxerSettings.enableLogMonitor.get())}, " +
                    "database ${on(AxerSettings.enableDatabaseMonitor.get())}, " +
                    "storage ${on(AxerSettings.enableStorageMonitor.get())}" +
                    (if (AxerSettings.enableSecureStorageMonitor.get()) " (with Keychain/Keystore)" else "")
            )
            appendLine("Access: ${if (readOnly) "read-only" else "read and write"}")
            append(
                "Stored: ${provider.getAllRequests().awaitData().size} requests, " +
                    "${provider.getAllExceptions().awaitData().size} exceptions, " +
                    "${provider.getAllLogs().awaitData().size} log lines"
            )
        })
    }

    // endregion

    // region Mocking

    private fun listMocks(): List<JsonObject> {
        val config = MockStore.config.value
        return done(buildString {
            appendLine("Mocking is ${if (config.settings.isEnabled) "on" else "off: no rule or delay applies"}. Delay of every request: ${config.settings.delay ?: "none"}.")
            if (config.rules.isEmpty()) append("No rules.")
            config.rules.forEach { rule ->
                appendLine()
                appendLine("${rule.id} · ${rule.title}${if (rule.isEnabled) "" else " · disabled"}")
                appendLine("  matches ${rule.method ?: "any method"} ${rule.url.ifBlank { "*" }}" + if (rule.bodyContains.isEmpty()) "" else ", body contains \"${rule.bodyContains}\"")
                rule.delay?.let { appendLine("  delay $it") }
                appendLine("  " + Json.encodeToString(MockAction.serializer(), rule.action).cut(1000))
            }
        }.trimEnd())
    }

    private fun saveMockRule(args: McpArgs): List<JsonObject> {
        val status = args.long("status")?.toInt()
        val headers = args.stringList("headers").map {
            if (':' !in it) throw ToolFailure("Write headers as \"Name: value\"")
            MockHeader(it.substringBefore(':').trim(), it.substringAfter(':').trim())
        }
        val action = when (val name = args.requireString("action")) {
            "respond" -> MockAction.Respond(status ?: 200, headers, args.text("body").orEmpty())
            "edit" -> MockAction.Edit(
                status = status,
                headers = headers,
                body = args.stringList("json_set").map {
                    if ('=' !in it) throw ToolFailure("Write json_set as \"path=value\"")
                    BodyEdit.JsonSet(it.substringBefore('=').trim(), it.substringAfter('=').trim())
                } + args.stringList("json_remove").map { BodyEdit.JsonRemove(it) } +
                    listOfNotNull(args.string("regex")?.let { BodyEdit.Regex(it, args.text("replacement").orEmpty()) }),
            )
            "timeout" -> MockAction.Fail(MockError.TIMEOUT)
            "no_internet" -> MockAction.Fail(MockError.NO_INTERNET)
            "redirect" -> MockAction.Redirect(args.requireString("redirect_to"))
            else -> throw ToolFailure("action must be respond, edit, timeout, no_internet or redirect, not $name")
        }
        val id = args.string("id")
        if (id != null && MockStore.config.value.rules.none { it.id == id }) throw ToolFailure("No mock rule with id $id. Omit id to add a rule.")
        val rule = MockRule(
            id = id ?: Random.nextLong().toULong().toString(16),
            name = args.string("name").orEmpty(),
            isEnabled = args.bool("enabled", true),
            method = args.string("method")?.uppercase(),
            url = args.string("url").orEmpty(),
            bodyContains = args.string("body_contains").orEmpty(),
            delay = args.delay(),
            action = action,
        )
        saveMocks { MockStore.save(rule) }
        return done("Rule ${rule.id} saved.")
    }

    private fun setMocking(args: McpArgs): List<JsonObject> {
        val current = MockStore.config.value.settings
        val settings = if (args.long("delay_ms") == null) current else current.withDelay(args.delay()?.takeIf { it.maxMs > 0 })
        saveMocks { MockStore.save(settings.copy(isEnabled = args.bool("enabled", settings.isEnabled))) }
        return listMocks()
    }

    private fun McpArgs.delay(): MockDelay? = long("delay_ms")?.let { MockDelay(it, long("max_delay_ms") ?: it) }

    private fun saveMocks(save: () -> Unit) = try {
        save()
    } catch (e: MockException) {
        throw ToolFailure(e.message.orEmpty())
    }

    // endregion

    // region Storage

    private suspend fun storages(): List<KeyValueStoreInfo> = withTimeoutOrNull(10_000) {
        provider.getStorages().awaitData()
    } ?: throw ToolFailure("The key-value stores did not load in time.")

    private suspend fun findStore(nameOrId: String): KeyValueStoreInfo {
        val all = storages()
        all.firstOrNull { it.id == nameOrId }?.let { return it }
        val byName = all.filter { it.name.equals(nameOrId, ignoreCase = true) }
        return when (byName.size) {
            1 -> byName.single()
            0 -> throw ToolFailure("No store \"$nameOrId\". Stores: ${all.joinToString { "${it.id} (${it.name})" }.ifEmpty { "none" }}")
            else -> throw ToolFailure("Several stores are called \"$nameOrId\": ${byName.joinToString { it.id }}. Pass an id.")
        }
    }

    private suspend fun storeEntries(store: KeyValueStoreInfo): List<StorageEntry> = withTimeoutOrNull(10_000) {
        provider.getStorageEntries(store.id).awaitData()
    } ?: throw ToolFailure("${store.name} did not load in time.")

    private suspend fun listStorages(): List<JsonObject> {
        if (!AxerSettings.enableStorageMonitor.get()) {
            return done("The storage monitor is off. The app turns it on with Axer.configure { enableStorageMonitor = true }.")
        }
        val all = storages()
        if (all.isEmpty()) return done("No key-value stores found yet.")
        return done(buildString {
            all.groupBy { it.group }.forEach { (group, stores) ->
                appendLine("== $group ==")
                stores.forEach { s ->
                    append("${s.id} · ${s.name}")
                    s.entryCount?.let { append(" · $it keys") }
                    when {
                        !s.isEditable && s.isDeletable -> append(" · delete only")
                        !s.isEditable -> append(" · read-only")
                    }
                    if (s.isSecure) append(" · secure")
                    appendLine()
                    s.note?.let { appendLine("    $it") }
                }
            }
            if (!AxerSettings.enableSecureStorageMonitor.get()) {
                append("Keychain and Android Keystore are hidden (enableSecureStorageMonitor is off).")
            }
        }.trimEnd())
    }

    private suspend fun getStorage(args: McpArgs): List<JsonObject> {
        val store = findStore(args.requireString("store"))
        val query = args.string("query")?.lowercase()
        val limit = args.int("limit", 200, 1, 1000)
        val offset = args.int("offset", 0, 0)
        val maxChars = args.int("max_chars", 500, 1)
        val reveal = args.bool("reveal_secrets", false)
        val matching = storeEntries(store).filter { e ->
            query == null || (e.title ?: e.key).lowercase().contains(query) || e.value?.lowercase()?.contains(query) == true
        }
        val page = matching.drop(offset).take(limit)
        return done(buildString {
            appendLine("${store.name} (${store.group}, ${store.id}): ${matching.size} keys" + if (query != null) " matching" else "")
            page.forEach { e ->
                append("${e.title ?: e.key} [${e.type.label}]")
                if (e.title != null) append(" key=${e.key}")
                append(" = ")
                appendLine(
                    when {
                        e.isLocked -> "🔒 locked (needs Face ID / passcode on the device)"
                        e.value == null -> "null"
                        store.isSecure && !reveal && e.type != StorageValueType.KEY -> "•••• (${e.value.length} chars, pass reveal_secrets=true)"
                        else -> e.value.cut(maxChars)
                    }
                )
                e.details.forEach { appendLine("    ${it.name}: ${it.value}") }
            }
            if (offset + page.size < matching.size) append("[${matching.size - offset - page.size} more. Call again with offset=${offset + page.size}.]")
        }.trimEnd())
    }

    private suspend fun getStorageHistory(args: McpArgs): List<JsonObject> {
        val store = args.string("store")?.let { findStore(it) }
        val key = args.string("key")?.lowercase()
        val limit = args.int("limit", 100, 1, 2000)
        val maxChars = args.int("max_chars", 300, 1)
        val changes = provider.getStorageHistory(store?.id).awaitData()
            .filter { key == null || it.key.lowercase().contains(key) }
        if (changes.isEmpty()) return done("No changes recorded" + (store?.let { " for ${it.name}" } ?: "") + ".")
        val secure = storages().filter { it.isSecure }.map { it.id }.toSet()
        val shown = changes.takeLast(limit)
        return done(buildString {
            if (shown.size < changes.size) appendLine("[${changes.size - shown.size} older changes not shown.]")
            shown.forEach { appendLine(it.describe(maxChars, masked = it.storeId in secure)) }
        }.trimEnd())
    }

    private suspend fun waitForStorageChange(args: McpArgs): List<JsonObject> {
        val store = args.string("store")?.let { findStore(it) }
        val key = args.string("key")?.lowercase()
        val timeout = args.int("timeout_seconds", 30, 1, 300)
        val seen = provider.getStorageHistory(null).awaitData().maxOfOrNull { it.id } ?: 0
        val found = withTimeoutOrNull(timeout * 1000L) {
            provider.getStorageHistory(store?.id)
                .mapNotNull { (it as? DataState.Success)?.data }
                .mapNotNull { list -> list.firstOrNull { it.id > seen && (key == null || it.key.lowercase().contains(key)) } }
                .first()
        } ?: throw ToolFailure("No matching change within $timeout s.")
        return done(found.describe(2000, masked = store?.isSecure == true))
    }

    private suspend fun setStorageValue(args: McpArgs): List<JsonObject> {
        val store = findStore(args.requireString("store"))
        val key = args.requireString("key")
        val value = args.text("value").orEmpty()
        val type = args.string("type")?.let { name ->
            StorageValueType.entries.firstOrNull { it.name.equals(name, ignoreCase = true) && it.isEditable }
                ?: throw ToolFailure("type must be one of ${StorageValueType.entries.filter { it.isEditable }.joinToString { it.name.lowercase() }}")
        } ?: storeEntries(store).firstOrNull { it.key == key }?.type?.takeIf { it.isEditable } ?: StorageValueType.STRING
        provider.setStorageValue(StorageEdit(store.id, key, type, value)).getOrElse { throw ToolFailure(it.message ?: "Write failed") }
        return done("${store.name}: $key = $value (${type.label}).")
    }

    private suspend fun deleteStorageKey(args: McpArgs): List<JsonObject> {
        val store = findStore(args.requireString("store"))
        val key = args.requireString("key")
        provider.deleteStorageKey(store.id, key).getOrElse { throw ToolFailure(it.message ?: "Delete failed") }
        return done("${store.name}: $key deleted.")
    }

    private fun StorageChange.describe(maxChars: Int, masked: Boolean): String {
        fun side(type: StorageValueType?, value: String?) = when {
            type == null -> "∅"
            masked && value != null -> "••••"
            else -> "${value?.cut(maxChars) ?: "null"} [${type.label}]"
        }
        val action = when {
            isAdded -> "added"
            isRemoved -> "removed"
            else -> "changed"
        }
        return "#$id ${formatClock(time)} $storeName · $key $action: ${side(oldType, oldValue)} → ${side(newType, newValue)}"
    }

    private fun String.cut(max: Int) = if (length <= max) this else take(max) + "… [${length - max} more chars]"

    private fun formatClock(time: Long): String =
        time.formateAsPreciseTime()

    // endregion

    // region Requests

    private suspend fun requests() = provider.getAllRequests().awaitData().sortedByDescending { it.id }

    private suspend fun listRequests(args: McpArgs): List<JsonObject> {
        val query = args.string("query")?.lowercase()
        val kind = args.string("kind") ?: "all"
        if (kind !in setOf("all", "http", "websocket")) throw ToolFailure("kind must be all, http or websocket")
        val method = args.string("method")
        val status = args.string("status")
        val host = args.string("host")?.lowercase()
        val limit = args.int("limit", 50, 1, 500)
        val offset = args.int("offset", 0, 0)
        if (status != null && status.lowercase() !in STATUS_GROUPS && status.toIntOrNull() == null) {
            throw ToolFailure("status must be 2xx, 3xx, 4xx, 5xx, error, failed, pending or a status code")
        }
        val stored = requests()
        val all = if (args.bool("include_maps", false)) stored else stored.filter { it.source == null }
        val matched = all.filter { t ->
            (kind == "all" || (kind == "websocket") == t.isWebSocket) &&
                (method == null || t.method.equals(method, ignoreCase = true)) &&
                (host == null || t.host.lowercase().contains(host)) &&
                (status == null || t.matchesStatus(status)) &&
                (query == null || "${t.method} ${t.host}${t.path} ${t.statusLabel()}".lowercase().contains(query))
        }
        val page = matched.drop(offset).take(limit)
        return done(buildString {
            append("${matched.size} of ${all.size} requests match")
            if (page.isNotEmpty()) append(", showing ${offset + 1}–${offset + page.size}")
            appendLine(". Columns: id, method, status, duration, time, URL.")
            page.forEach { appendLine(it.line()) }
            if (all.size < stored.size) appendLine("[${stored.size - all.size} map requests hidden. Pass include_maps=true.]")
        }.trimEnd())
    }

    private fun TransactionShort.statusLabel(): String {
        val e = error
        if (isWebSocket) {
            val ws = webSocket
            return when (webSocketStatus(this, ws)) {
                WebSocketStatus.Connecting -> "WS connecting"
                WebSocketStatus.Open -> "WS open"
                WebSocketStatus.Closed -> "WS closed ${ws?.closeCode ?: ""}".trimEnd()
                WebSocketStatus.Failed -> when {
                    e != null -> "WS ERR ${e.name}"
                    ws == null -> "WS refused ${responseStatus ?: ""}".trimEnd()
                    else -> "WS failed"
                }
            }
        }
        return when {
            e != null -> "ERR ${e.name}"
            responseStatus != null -> responseStatus.toString()
            else -> "pending"
        }
    }

    private fun TransactionShort.matchesStatus(filter: String): Boolean {
        val code = responseStatus
        return when (filter.lowercase()) {
            "2xx" -> code in 200..299
            "3xx" -> code in 300..399
            "4xx" -> code in 400..499
            "5xx" -> code in 500..599
            "error" -> error != null || (code != null && code >= 400)
            "failed" -> error != null
            "pending" -> isInProgress()
            else -> code == filter.toIntOrNull()
        }
    }

    private fun TransactionShort.line(): String {
        val ws = webSocket
        val duration = if (ws != null) {
            ws.lifetimeMs(Clock.System.now().toEpochMilliseconds())?.let { formatDuration(it) } ?: "-"
        } else {
            responseTime?.let { "${it - sendTime} ms" } ?: "-"
        }
        val counts = if (ws != null) "  ↑${ws.sentCount} ↓${ws.receivedCount}" else ""
        val mocked = if (mock == null) "" else "  [mock]"
        return "#$id  ${method.padEnd(6)} ${statusLabel().padEnd(6)} ${duration.padStart(8)}  " +
            "${sendTime.formateAsPreciseTime()}  ${scheme?.takeIf { isWebSocket }?.let { "$it://" } ?: ""}$host$path$counts$mocked"
    }

    private fun formatDuration(ms: Long): String = when {
        ms < 1_000 -> "$ms ms"
        ms < 60_000 -> "${ms / 1000}.${(ms % 1000) / 100} s"
        ms < 3_600_000 -> "${ms / 60_000} min ${(ms / 1000) % 60} s"
        else -> "${ms / 3_600_000} h ${(ms / 60_000) % 60} min"
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun getRequest(args: McpArgs): List<JsonObject> {
        val id = args.requireLong("id")
        val part = args.string("part") ?: "all"
        if (part !in setOf("all", "request", "response")) throw ToolFailure("part must be all, request or response")
        val slice = Slice(
            offset = args.int("body_offset", 0, 0),
            max = args.int("max_body_chars", 4000, 1),
            full = args.bool("full_body", false),
            nextHint = "get_request with body_offset=%d, or full_body=true for the rest",
        )
        val pretty = args.bool("pretty_json", false)
        val showSecrets = args.bool("show_secrets", false)
        val t = provider.getRequestById(id).awaitData() ?: throw ToolFailure("No request with id $id")
        val images = mutableListOf<JsonObject>()

        fun StringBuilder.headers(title: String, headers: Map<String, String>) {
            appendLine()
            appendLine("== $title (${headers.size}) ==")
            headers.forEach { (key, value) ->
                val shown = if (!showSecrets && key.lowercase() in SECRET_HEADERS) "<hidden, ${value.length} chars; pass show_secrets=true>" else value
                appendLine("$key: $shown")
            }
        }

        fun StringBuilder.body(title: String, bytes: ByteArray?, headers: Map<String, String>, type: BodyType?) {
            appendLine()
            val contentType = headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value
            if (bytes == null || bytes.isEmpty()) {
                appendLine("== $title: empty ==")
                return
            }
            if (type == BodyType.IMAGE || contentType?.startsWith("image/") == true) {
                val mime = contentType?.substringBefore(';')?.trim() ?: "image/png"
                if (slice.full) {
                    images += buildJsonObject {
                        put("type", "image")
                        put("data", Base64.encode(bytes))
                        put("mimeType", mime)
                    }
                    appendLine("== $title: $mime, ${bytes.size} bytes, attached as an image ==")
                } else {
                    appendLine("== $title: $mime, ${bytes.size} bytes. Pass full_body=true to receive the image. ==")
                }
                return
            }
            val readable = readableBody(bytes, contentType.orEmpty())
            var text = readable?.text ?: bytes.decodeToString()
            val isJson = type == BodyType.JSON || contentType?.contains("json") == true || readable?.isJson == true
            if (pretty && isJson && readable == null) {
                text = runCatching { PRETTY.encodeToString(JsonElement.serializer(), PRETTY.parseToJsonElement(text)) }
                    .getOrDefault(text)
            }
            val label = contentType ?: if (isJson) "JSON" else "text"
            append(slice.render(title, label, text))
        }

        return buildString {
            appendLine("${t.method} ${t.fullUrl}")
            val e = t.error
            append("Status: ${t.responseStatus ?: if (e != null) "failed" else "pending"}")
            t.responseTime?.let { append("   Duration: ${it - t.sendTime} ms") }
            append("   Sent: ${t.sendTime.formateAsDate()}")
            if (t.size > 0) append("   Size: ${t.size} bytes")
            appendLine()
            t.origin?.let { appendLine("Client: $it") }
            t.mock?.let { appendLine("Mock: ${it.describe()}") }
            if (e != null) {
                appendLine("Error: ${e.name}: ${e.message}")
                appendLine(e.stackTrace.lineSequence().take(15).joinToString("\n"))
            }
            if (t.isWebSocket) {
                val ws = provider.getWebSocketConnection(id).awaitData()
                appendLine()
                appendLine("== WebSocket ==")
                if (ws == null) {
                    appendLine("Never opened.")
                } else {
                    appendLine("State: ${webSocketStatus(t, ws).name.lowercase()}")
                    ws.openedTime?.let { appendLine("Opened: ${it.formateAsDate()}") }
                    ws.closedTime?.let { closed ->
                        val by = when (ws.closedByClient) {
                            true -> " by the app"
                            false -> " by the server"
                            null -> ""
                        }
                        appendLine("Closed$by: ${closed.formateAsDate()}, ${ws.closeDescription() ?: "no close code"}")
                    }
                    ws.lifetimeMs(Clock.System.now().toEpochMilliseconds())?.let { appendLine("Open for: ${formatDuration(it)}") }
                    appendLine("Messages: ${ws.sentCount} sent, ${ws.receivedCount} received. Read them with get_websocket_messages(id=$id).")
                }
            }
            val important = t.importantInRequest + t.importantInResponse
            if (important.isNotEmpty()) appendLine("Flagged by the app: ${important.joinToString("; ")}")
            if (part != "response") {
                headers("Request headers", t.requestHeaders)
                body("Request body", t.requestBody, t.requestHeaders, null)
            }
            if (part != "request") {
                headers("Response headers", t.responseHeaders)
                body("Response body", t.responseBody, t.responseHeaders, t.responseDefaultType)
            }
        }.trimEnd().let { listOf(text(it)) + images }
    }

    private suspend fun waitForRequest(args: McpArgs): List<JsonObject> {
        val urlPart = args.string("url_contains")?.lowercase()
        val method = args.string("method")
        val timeout = args.int("timeout_seconds", 30, 1, 300)
        val includeMaps = args.bool("include_maps", false)
        fun TransactionShort.matches() =
            (includeMaps || source == null) &&
            (method == null || this.method.equals(method, ignoreCase = true)) &&
                (urlPart == null || "$host$path".lowercase().contains(urlPart))
        val doneBefore = requests().filter { !it.isInProgress() }.map { it.id }.toSet()
        val found = withTimeoutOrNull(timeout * 1000L) {
            provider.getAllRequests()
                .mapNotNull { (it as? DataState.Success)?.data }
                .mapNotNull { list -> list.filter { it.id !in doneBefore && !it.isInProgress() && it.matches() }.minByOrNull { it.id } }
                .first()
        } ?: throw ToolFailure("No matching request finished within $timeout s.")
        return done("${found.line()}\nUse get_request(id=${found.id}) for headers and bodies.")
    }

    private suspend fun getWebSocketMessages(args: McpArgs): List<JsonObject> {
        val id = args.requireLong("id")
        val direction = args.string("direction") ?: "all"
        if (direction !in setOf("all", "sent", "received")) throw ToolFailure("direction must be all, sent or received")
        val query = args.string("query")?.lowercase()
        val limit = args.int("limit", 50, 1, 500)
        val offset = args.int("offset", 0, 0)
        val maxChars = args.int("max_chars", 1000, 1)
        val pretty = args.bool("pretty_json", false)
        val connection = provider.getWebSocketConnection(id).awaitData()
            ?: throw ToolFailure("Request $id is not an open or closed WebSocket. Check list_requests(kind=\"websocket\").")
        val all = provider.getWebSocketMessages(id).awaitData()
        val matched = all.filter { m ->
            (direction == "all" || (direction == "sent") == m.isOutgoing) &&
                (query == null || m.payload.lowercase().contains(query))
        }
        val end = (matched.size - offset).coerceAtLeast(0)
        val page = matched.subList((end - limit).coerceAtLeast(0), end)
        val opened = connection.openedTime ?: page.firstOrNull()?.time ?: 0
        return done(buildString {
            append("${matched.size} of ${all.size} kept messages match")
            if (page.isNotEmpty()) append(", showing ${matched.size - end + 1}–${matched.size - end + page.size} counted from the newest")
            appendLine(".")
            val total = connection.sentCount + connection.receivedCount
            if (total > all.size) appendLine("(${total - all.size} older messages were dropped: each connection keeps its last ${all.size}.)")
            if (end > page.size) appendLine("Older matches: offset=${offset + page.size}.")
            page.forEach { appendLine(); append(it.describe(opened, maxChars, pretty)) }
            connection.closeDescription()?.let { appendLine(); appendLine(); append("Connection closed: $it") }
        }.trimEnd())
    }

    private suspend fun waitForWebSocketMessage(args: McpArgs): List<JsonObject> {
        val direction = args.string("direction") ?: "any"
        if (direction !in setOf("any", "sent", "received")) throw ToolFailure("direction must be any, sent or received")
        val contains = args.string("contains")?.lowercase()
        val timeout = args.int("timeout_seconds", 30, 1, 300)
        val maxChars = args.int("max_chars", 4000, 1)
        val id = args.long("id") ?: run {
            val urlPart = args.string("url_contains")?.lowercase()
            val sockets = requests().filter { t ->
                t.isWebSocket && (urlPart == null || "${t.host}${t.path}".lowercase().contains(urlPart))
            }
            (sockets.firstOrNull { it.webSocket?.let { ws -> ws.closedTime == null } == true } ?: sockets.firstOrNull())?.id
                ?: throw ToolFailure("No WebSocket${urlPart?.let { " matching \"$it\"" } ?: ""} was recorded. Pass id, or open one in the app first.")
        }
        val seen = provider.getWebSocketMessages(id).awaitData().maxOfOrNull { it.id } ?: 0
        val found = withTimeoutOrNull(timeout * 1000L) {
            provider.getWebSocketMessages(id)
                .mapNotNull { (it as? DataState.Success)?.data }
                .mapNotNull { list ->
                    list.firstOrNull { m ->
                        m.id > seen &&
                            (direction == "any" || (direction == "sent") == m.isOutgoing) &&
                            (contains == null || m.payload.lowercase().contains(contains))
                    }
                }
                .first()
        } ?: throw ToolFailure("No matching message on WebSocket #$id within $timeout s.")
        val opened = provider.getWebSocketConnection(id).awaitData()?.openedTime ?: found.time
        return done("WebSocket #$id\n" + found.describe(opened, maxChars, pretty = true))
    }

    private fun WebSocketMessage.describe(openedTime: Long, maxChars: Int, pretty: Boolean): String = buildString {
        val since = time - openedTime
        append("[${id}] +${since / 1000}.${(since % 1000).toString().padStart(3, '0')}s ")
        append(if (isOutgoing) "↑ sent" else "↓ received")
        append(", ${if (isBinary) "binary" else "text"}, $size bytes")
        if (isTruncated) append(" (stored cut to the size limit)")
        appendLine()
        var body = if (isBinary) "base64:$payload" else payload
        if (pretty && !isBinary) {
            body = runCatching { PRETTY.encodeToString(JsonElement.serializer(), PRETTY.parseToJsonElement(body)) }
                .getOrDefault(body)
        }
        if (body.length > maxChars) {
            append(body.take(maxChars))
            append("\n[${body.length - maxChars} more chars; raise max_chars to see them]")
        } else {
            append(body)
        }
    }

    private suspend fun exportHar(args: McpArgs): List<JsonObject> {
        val ids = args.longList("ids")?.toSet()
        val slice = Slice(
            offset = args.int("offset", 0, 0),
            max = args.int("max_chars", 20_000, 1),
            full = args.bool("full", false),
            nextHint = "export_har with offset=%d, or full=true for the rest",
        )
        val sources = if (ids == null) {
            val includeMaps = args.bool("include_maps", false)
            provider.getDataForExportAsHar().filter { includeMaps || it.request.source == null }
        } else {
            flow<HarSource> {
                for (id in ids.distinct()) {
                    val request = provider.getRequestById(id).awaitData() ?: continue
                    emit(HarSource(request, if (request.isWebSocket) provider.getWebSocketMessages(id).awaitData() else null))
                }
            }
        }
        val document = slice.Window()
        var count = 0
        streamHarJson(sources.onEach { count++ }) { document.append(it) }
        return done(document.render("HAR", "$count entries").trimEnd())
    }

    private suspend fun exportCurl(args: McpArgs): List<JsonObject> {
        val id = args.requireLong("id")
        val slice = Slice(
            offset = args.int("offset", 0, 0),
            max = args.int("max_chars", 20_000, 1),
            full = args.bool("full", false),
            nextHint = "export_curl with offset=%d, or full=true for the rest",
        )
        val t = provider.getRequestById(id).awaitData() ?: throw ToolFailure("No request with id $id")
        if (t.isWebSocket) throw ToolFailure("#$id is a WebSocket, curl is only for HTTP requests")
        val hidden = if (args.bool("show_secrets", false)) emptySet()
        else t.requestHeaders.keys.filter { it.lowercase() in SECRET_HEADERS }.toSet()
        val command = t.copy(requestHeaders = t.requestHeaders.mapValues { (key, value) -> if (key in hidden) "<hidden>" else value }).toCurl()
        return done(buildString {
            append(slice.render("cURL", "#$id", command))
            if (hidden.isNotEmpty()) appendLine("[Hidden: ${hidden.joinToString()}. Pass show_secrets=true for a command that works.]")
            if (t.isRequestBodyMissing) appendLine("[The request body was not captured: put it in a file named $CURL_BODY_FILE.]")
        }.trimEnd())
    }

    // endregion

    // region Exceptions

    private suspend fun listExceptions(args: McpArgs): List<JsonObject> {
        val query = args.string("query")?.lowercase()
        val fatalOnly = args.bool("fatal_only", false)
        val limit = args.int("limit", 50, 1, 500)
        val all = provider.getAllExceptions().awaitData().sortedByDescending { it.time }
        val matched = all.filter {
            (!fatalOnly || it.isFatal) &&
                (query == null || "${it.error.name} ${it.error.message}".lowercase().contains(query))
        }
        return done(buildString {
            appendLine("${matched.size} of ${all.size} exceptions match. Columns: id, time, kind, exception.")
            matched.take(limit).forEach {
                appendLine("#${it.id}  ${it.time.formateAsDate()}  ${if (it.isFatal) "crash " else "caught"}  ${it.error.name}: ${it.error.message.firstLine()}")
            }
        }.trimEnd())
    }

    private suspend fun getException(args: McpArgs): List<JsonObject> {
        val id = args.requireLong("id")
        val count = args.int("events_before", 30, 0, 500)
        val session = provider.getSessionEventsByException(id).getOrElse { throw ToolFailure(it.message ?: "No exception with id $id") }
        val ex = session.exception
        return done(buildString {
            appendLine("${ex.error.name}${if (ex.isFatal) " (crash)" else ""}")
            appendLine("Message: ${ex.error.message}")
            appendLine("Time: ${ex.time.formateAsDate()}")
            appendLine()
            appendLine("== Stack trace ==")
            appendLine(ex.error.stackTrace.trimEnd())
            val events = session.events
                .filter { it.eventTime <= ex.time && !(it is SessionEvent.Exception && it.exception.id == ex.id) }
                .sortedBy { it.eventTime }
                .takeLast(count)
            if (count > 0) {
                appendLine()
                appendLine("== ${events.size} events before it, oldest first ==")
                events.forEach { appendLine("${it.eventTime.formateAsPreciseTime()}  ${it.describe()}") }
            }
        }.trimEnd())
    }

    private fun SessionEvent.describe(): String = when (this) {
        is SessionEvent.Request -> "request    ${request.method} ${request.path}"
        is SessionEvent.Response -> when (val r = response) {
            is ResponseShort.Success -> "response   ${r.status} ${r.method} ${r.path}"
            is ResponseShort.Error -> "failed     ${r.name} ${r.method} ${r.path}"
        }
        is SessionEvent.Exception -> "exception  ${exception.error.name}: ${exception.error.message.firstLine()}"
        is SessionEvent.Log -> "log        ${logLine.level.name.first()}/${logLine.tag ?: "-"}: ${logLine.message.firstLine()}"
    }

    // endregion

    // region Logs

    private suspend fun getLogs(args: McpArgs): List<JsonObject> {
        val minLevel = args.string("min_level")?.let { value ->
            LogLevel.entries.firstOrNull { it.name.startsWith(value.uppercase()) }
                ?: throw ToolFailure("min_level must be one of V, D, I, W, E, A")
        }
        val tag = args.string("tag")?.lowercase()
        val query = args.string("query")?.lowercase()
        val since = args.long("since_ms")
        val limit = args.int("limit", 200, 1, 5000)
        val all = provider.getAllLogs().awaitData()
        val matched = all.filter {
            (minLevel == null || it.level.ordinal >= minLevel.ordinal) &&
                (tag == null || it.tag.orEmpty().lowercase().contains(tag)) &&
                (since == null || it.time >= since) &&
                (query == null || "${it.tag} ${it.message}".lowercase().contains(query))
        }.sortedWith(compareBy({ it.time }, { it.id }))
        val shown = matched.takeLast(limit)
        return done(buildString {
            append("${matched.size} of ${all.size} lines match")
            if (shown.size < matched.size) append(", showing the last ${shown.size}")
            appendLine(".")
            shown.forEach { line ->
                val prefix = "${line.time.formateAsPreciseTime()} ${line.level.name.first()} ${line.tag ?: "-"}: "
                appendLine(prefix + line.message.replace("\n", "\n" + " ".repeat(prefix.length)))
            }
        }.trimEnd())
    }

    // endregion

    // region Databases

    private suspend fun listDatabases(): List<JsonObject> {
        val databases = reader.getTablesFromAllDatabase()
        if (databases.isEmpty()) return done("No databases. Room databases appear once the app opens them with Axer's SQLite driver.")
        return done(buildString {
            databases.forEach { db ->
                appendLine("${db.name}: ${db.tables.size} tables")
                db.tables.forEach { appendLine("  ${it.name}  ${it.rowCount} rows, ${it.columnCount} columns") }
            }
        }.trimEnd())
    }

    private suspend fun describeTable(args: McpArgs): List<JsonObject> {
        val db = args.requireString("database")
        val table = args.requireString("table")
        val schema = reader.getTableSchema(db, table)
        if (schema.isEmpty()) throw ToolFailure("Table $table not found in $db")
        val rows = reader.getTableSize(db, table)
        val ddl = reader.executeRawQuery(
            db,
            "SELECT sql FROM sqlite_master WHERE tbl_name = '${table.replace("'", "''")}' AND sql IS NOT NULL",
            readOnly = true,
        ).response.rows.mapNotNull { it.cells.firstOrNull()?.value }
        return done(buildString {
            appendLine("$table: $rows rows")
            schema.forEach {
                val flags = listOfNotNull("primary key".takeIf { _ -> it.isPrimary }, "not null".takeIf { _ -> !it.isNullable })
                appendLine("  ${it.name}  ${it.displayType}${if (flags.isEmpty()) "" else "  " + flags.joinToString(", ")}")
            }
            if (ddl.isNotEmpty()) {
                appendLine()
                ddl.forEach { appendLine("$it;") }
            }
        }.trimEnd())
    }

    private suspend fun readTable(args: McpArgs): List<JsonObject> {
        val db = args.requireString("database")
        val table = args.requireString("table")
        val limit = args.int("limit", 50, 1, 1000)
        val offset = args.int("offset", 0, 0)
        val orderBy = args.string("order_by")
        val maxCell = args.int("max_cell_chars", 200, 8)
        val schema = reader.getTableSchema(db, table)
        if (schema.isEmpty()) throw ToolFailure("Table $table not found in $db")
        if (orderBy != null && schema.none { it.name == orderBy }) {
            throw ToolFailure("No column $orderBy in $table. Columns: ${schema.joinToString { it.name }}")
        }
        val order = orderBy?.let { " ORDER BY ${quote(it)} ${if (args.bool("descending", false)) "DESC" else "ASC"}" }.orEmpty()
        val total = reader.getTableSize(db, table)
        val result = reader.executeRawQuery(db, "SELECT * FROM ${quote(table)}$order LIMIT $limit OFFSET $offset", readOnly = true)
        val count = result.response.rows.size
        val header = if (count == 0) "$table: $total rows, none at offset $offset."
        else "$table: rows ${offset + 1}–${offset + count} of $total."
        return done(header + "\n" + render(result.response, maxCell, Int.MAX_VALUE))
    }

    private suspend fun querySql(args: McpArgs): List<JsonObject> {
        val db = args.requireString("database")
        val sql = args.requireString("sql")
        val maxRows = args.int("max_rows", 200, 1, 5000)
        val maxCell = args.int("max_cell_chars", 500, 8)
        val result = try {
            reader.executeRawQuery(db, sql, readOnly = readOnly)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val hint = if (readOnly && e.message.orEmpty().contains("readonly", ignoreCase = true)) {
                " This MCP server is read-only: start it with readOnly = false to change data."
            } else ""
            throw ToolFailure("SQL failed: ${e.message}$hint")
        }
        val response = result.response
        if (response.schema.isEmpty()) {
            return done(if (result.isReadOnly) "Done. No rows returned." else "Done. The database was changed.")
        }
        val rows = response.rows.size
        val header = if (rows > maxRows) "$rows rows, showing the first $maxRows." else "$rows rows."
        return done(header + "\n" + render(response, maxCell, maxRows))
    }

    private fun recentSql(args: McpArgs): List<JsonObject> {
        val query = args.string("query")?.lowercase()
        val limit = args.int("limit", 50, 1, MAX_JOURNAL)
        val entries = journalLock.withLock { journal.toList() }
        val matched = entries.filter { query == null || it.second.lowercase().contains(query) }.takeLast(limit)
        if (matched.isEmpty()) return done("No SQL recorded yet. The journal starts when the MCP server starts.")
        return done(matched.joinToString("\n") { (time, sql) -> "${time.formateAsPreciseTime()}  ${sql.trim()}" })
    }

    private fun render(response: QueryResponse, maxCell: Int, maxRows: Int): String = buildString {
        appendLine(response.schema.joinToString(" | ") { it.name })
        response.rows.take(maxRows).forEach { row ->
            appendLine(row.cells.joinToString(" | ") { cell ->
                val value = cell?.value ?: return@joinToString "NULL"
                val flat = value.replace("\n", "\\n")
                if (flat.length > maxCell) flat.take(maxCell) + "…(+${flat.length - maxCell})" else flat
            })
        }
    }.trimEnd()

    // endregion

    companion object {
        private const val MAX_JOURNAL = 1000
        private val STATUS_GROUPS = setOf("2xx", "3xx", "4xx", "5xx", "error", "failed", "pending")
        private val PRETTY = Json { prettyPrint = true }
        private val SECRET_HEADERS = setOf(
            "authorization", "proxy-authorization", "cookie", "set-cookie",
            "x-api-key", "api-key", "x-auth-token", "x-access-token",
        )
    }
}

private class Param(
    val name: String,
    val type: String,
    val description: String,
    val required: Boolean = false,
    val enum: List<String>? = null,
    val itemsType: String? = null,
)

private class Tool(
    val name: String,
    val title: String,
    val description: String,
    val params: List<Param>,
    val readOnly: Boolean = true,
    val destructive: Boolean = false,
    val run: suspend (McpArgs) -> List<JsonObject>,
)

/** Cuts long text into slices and tells the agent how to fetch the next one. */
private class Slice(val offset: Int, val max: Int, val full: Boolean, val nextHint: String) {
    fun render(title: String, label: String, text: String): String =
        Window().apply { append(text) }.render(title, label)

    inner class Window {
        private val shown = StringBuilder()
        private var total = 0L

        fun append(text: String) {
            val start = (offset - total).coerceIn(0, text.length.toLong()).toInt()
            val end = if (full) text.length else (offset - total + max).coerceIn(0, text.length.toLong()).toInt()
            if (end > start) shown.append(text, start, end)
            total += text.length
        }

        fun render(title: String, label: String): String = buildString {
            val from = minOf(offset.toLong(), total)
            val to = from + shown.length
            append("== $title ($label, $total chars")
            if (from > 0 || to < total) append(", showing $from–$to")
            appendLine(") ==")
            appendLine(shown)
            if (to < total) {
                appendLine("[${total - to} more chars. Call ${nextHint.replace("%d", to.toString())}.]")
            }
        }
    }
}

internal class McpArgs(private val obj: JsonObject) {
    private fun primitive(name: String): JsonPrimitive? =
        (obj[name] as? JsonPrimitive)?.takeUnless { it is JsonNull }

    fun text(name: String): String? = primitive(name)?.contentOrNull

    fun string(name: String): String? = text(name)?.takeIf { it.isNotBlank() }

    fun requireString(name: String): String = string(name) ?: throw ToolFailure("Missing argument: $name")

    fun long(name: String): Long? = primitive(name)?.let {
        it.longOrNull ?: it.content.toDoubleOrNull()?.toLong() ?: throw ToolFailure("$name must be a number")
    }

    fun requireLong(name: String): Long = long(name) ?: throw ToolFailure("Missing argument: $name")

    fun int(name: String, default: Int, min: Int = Int.MIN_VALUE, max: Int = Int.MAX_VALUE): Int =
        (long(name)?.coerceIn(min.toLong(), max.toLong())?.toInt() ?: default).coerceIn(min, max)

    fun bool(name: String, default: Boolean): Boolean =
        primitive(name)?.let { it.booleanOrNull ?: it.content.toBooleanStrictOrNull() } ?: default

    fun stringList(name: String): List<String> = when (val value = obj[name]) {
        is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        else -> listOfNotNull(string(name))
    }

    fun longList(name: String): List<Long>? = (obj[name] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.longOrNull }
}

private fun schemaOf(params: List<Param>): JsonObject = buildJsonObject {
    put("type", "object")
    putJsonObject("properties") {
        params.forEach { p ->
            putJsonObject(p.name) {
                put("type", p.type)
                put("description", p.description)
                p.enum?.let { values -> putJsonArray("enum") { values.forEach { add(JsonPrimitive(it)) } } }
                p.itemsType?.let { putJsonObject("items") { put("type", it) } }
            }
        }
    }
    val required = params.filter { it.required }
    if (required.isNotEmpty()) putJsonArray("required") { required.forEach { add(JsonPrimitive(it.name)) } }
}

internal fun text(value: String): JsonObject = buildJsonObject {
    put("type", "text")
    put("text", value)
}

private fun done(value: String): List<JsonObject> = listOf(text(value))

private fun String.firstLine(): String = lineSequence().firstOrNull().orEmpty()

private fun quote(identifier: String) = "\"" + identifier.replace("\"", "\"\"") + "\""

private suspend fun <T> Flow<DataState<T>>.awaitData(): T =
    when (val state = first { it !is DataState.Loading<*> }) {
        is DataState.Success -> state.data
        is DataState.Error -> throw ToolFailure(state.message)
        is DataState.Loading -> error("unreachable")
    }
