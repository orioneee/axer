package io.github.orioneee.internal.mcp

import io.github.orioneee.axer.generated.configs.BuildKonfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * JSON-RPC side of the Model Context Protocol, for the Streamable HTTP transport.
 * Only tools are offered, and every request gets a single JSON response.
 */
internal class McpProtocol(private val tools: McpTools) {

    /** Returns the response body, or null when the message needs none (notifications, client responses). */
    suspend fun handle(body: String): String? {
        val message = try {
            Json.parseToJsonElement(body)
        } catch (e: Exception) {
            return error(JsonNull, PARSE_ERROR, "Parse error").toString()
        }
        return when (message) {
            is JsonArray -> message.mapNotNull { handleMessage(it) }.takeIf { it.isNotEmpty() }?.let { JsonArray(it).toString() }
            else -> handleMessage(message)?.toString()
        }
    }

    private suspend fun handleMessage(element: JsonElement): JsonObject? {
        val message = element as? JsonObject ?: return error(JsonNull, INVALID_REQUEST, "Invalid request")
        val method = (message["method"] as? JsonPrimitive)?.contentOrNull ?: return null
        val id = message["id"] ?: return null
        val params = message["params"] as? JsonObject ?: JsonObject(emptyMap())
        return try {
            when (method) {
                "initialize" -> result(id, initialize(params))
                "ping" -> result(id, JsonObject(emptyMap()))
                "tools/list" -> result(id, buildJsonObject { put("tools", tools.definitions()) })
                "tools/call" -> result(id, tools.call(params))
                else -> error(id, METHOD_NOT_FOUND, "Method not found: $method")
            }
        } catch (e: UnknownTool) {
            error(id, INVALID_PARAMS, e.message.orEmpty())
        }
    }

    private fun initialize(params: JsonObject): JsonObject {
        val requested = (params["protocolVersion"] as? JsonPrimitive)?.contentOrNull
        return buildJsonObject {
            put("protocolVersion", requested?.takeIf { it in SUPPORTED_VERSIONS } ?: SUPPORTED_VERSIONS.first())
            putJsonObject("capabilities") {
                putJsonObject("tools") { put("listChanged", false) }
            }
            putJsonObject("serverInfo") {
                put("name", "axer")
                put("title", "Axer")
                put("version", BuildKonfig.VERSION_NAME)
            }
            put("instructions", INSTRUCTIONS)
        }
    }

    private fun result(id: JsonElement, result: JsonObject) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", result)
    }

    private fun error(id: JsonElement, code: Int, message: String) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        putJsonObject("error") {
            put("code", code)
            put("message", message)
        }
    }

    private companion object {
        val SUPPORTED_VERSIONS = listOf("2025-06-18", "2025-03-26", "2024-11-05")
        const val PARSE_ERROR = -32700
        const val INVALID_REQUEST = -32600
        const val METHOD_NOT_FOUND = -32601
        const val INVALID_PARAMS = -32602
        const val INSTRUCTIONS =
            "Axer is the in-app debugger of the running app. It sees the app's HTTP traffic and " +
                "WebSockets, crashes, logs, Room/SQLite databases and key-value stores (SharedPreferences, " +
                "UserDefaults, DataStore, Keychain). Start with get_app_info. list_* tools " +
                "return ids for the get_* tools; a WebSocket is a request whose messages " +
                "get_websocket_messages returns. Large bodies come in slices: follow the hint at the end of " +
                "a slice, or ask for the full body. After triggering something in the app, wait_for_request " +
                "catches the call, wait_for_websocket_message the socket message and wait_for_storage_change " +
                "a saved setting. save_mock_rule changes, replaces, delays or fails responses the app gets, to " +
                "see how it copes; such requests are marked [mock]."
    }
}
