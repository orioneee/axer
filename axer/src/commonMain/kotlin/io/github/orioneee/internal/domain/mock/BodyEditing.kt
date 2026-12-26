package io.github.orioneee.internal.domain.mock

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** A rule could not be applied; the message is for the person who wrote it. */
class MockException(message: String) : Exception(message)

/** Runs every edit on [body]. Throws [MockException] if one of them can't be applied. */
fun List<BodyEdit>.applyTo(body: String): String = fold(body) { text, edit -> edit.applyTo(text) }

private fun BodyEdit.applyTo(body: String): String = when (this) {
    is BodyEdit.JsonSet -> editJson(body, path) { JsonPath(path).set(it, parseMockValue(value)) }
    is BodyEdit.JsonRemove -> editJson(body, path) { JsonPath(path).remove(it) }
    is BodyEdit.Regex -> {
        val regex = compile()
        try {
            regex.replaceIn(body, replacement) ?: throw MockException("Regex \"$pattern\": no match")
        } catch (e: MockException) {
            throw e
        } catch (e: Exception) {
            throw MockException("Replacement \"$replacement\": ${e.message ?: "invalid"}")
        } catch (_: Throwable) {
            throw MockException("Regex \"$pattern\": too complex for this body")
        }
    }
}

internal expect fun Regex.replaceIn(body: String, replacement: String): String?

private fun BodyEdit.Regex.compile(): Regex = try {
    Regex(pattern)
} catch (e: Exception) {
    throw MockException("Regex \"$pattern\": ${e.message?.lineSequence()?.firstOrNull() ?: "invalid"}")
}

private inline fun editJson(body: String, path: String, edit: (JsonElement) -> JsonElement?): String {
    val root = try {
        Json.parseToJsonElement(body)
    } catch (_: Exception) {
        throw MockException("Response is not JSON")
    }
    return (edit(root) ?: throw MockException("Path \"$path\" not found")).toString()
}

/** JSON as written; anything that doesn't look like JSON is a string, so `abc` needs no quotes. */
fun parseMockValue(text: String): JsonElement {
    val value = text.trim()
    return when {
        value == "null" -> JsonNull
        value == "true" || value == "false" -> JsonPrimitive(value == "true")
        value.startsWith("{") || value.startsWith("[") || value.startsWith("\"") || NUMBER.matches(value) -> try {
            Json.parseToJsonElement(value)
        } catch (_: Exception) {
            throw MockException("Invalid JSON: $value")
        }
        else -> JsonPrimitive(text)
    }
}

private val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")

/** The first thing wrong with the rule itself, or null. */
fun MockRule.problem(): String? {
    fun check(delay: MockDelay?) = delay == null || delay.minMs in 0..delay.maxMs
    if (!check(delay)) return INVALID_DELAY
    val (status, headers) = when (val action = action) {
        is MockAction.Respond -> action.status to action.headers
        is MockAction.Edit -> action.status to action.headers
        is MockAction.Fail -> null to emptyList()
        is MockAction.Redirect -> return UrlPattern(url).redirectProblem(action.url)
    }
    // 1xx is not a final answer: clients keep waiting for one.
    if (status != null && status !in 200..599) return INVALID_STATUS
    headers.firstOrNull { !it.isValid }?.let { return "Invalid header \"${it.name}\"" }
    return try {
        (action as? MockAction.Edit)?.body?.forEach { edit ->
            when (edit) {
                is BodyEdit.JsonSet -> {
                    JsonPath(edit.path)
                    parseMockValue(edit.value)
                }
                is BodyEdit.JsonRemove -> {
                    if (edit.path.isBlank()) throw MockException("Path is empty")
                    JsonPath(edit.path)
                }
                is BodyEdit.Regex -> {
                    if (edit.pattern.isEmpty()) throw MockException("Regex is empty")
                    edit.compile()
                }
            }
        }
        null
    } catch (e: MockException) {
        e.message
    }
}

// What every HTTP client accepts; OkHttp throws for anything else.
private val MockHeader.isValid: Boolean
    get() = name.isNotEmpty() && name.all { it in '!'..'~' && it !in "()<>@,;:\\\"/[]?={}" } &&
        value.all { it == '\t' || it in ' '..'~' }

/** [body] with every edit applied. Throws [MockException], also for a body that is not text. */
fun MockAction.Edit.editBody(body: ByteArray, contentType: String?): ByteArray {
    if (!isEditableContentType(contentType)) throw notEditable(contentType)
    if (body.size > MAX_EDITED_BODY) throw MockException(BODY_TOO_LARGE)
    val text = try {
        body.decodeToString(throwOnInvalidSequence = true)
    } catch (_: Exception) {
        throw MockException("Body is not UTF-8")
    }
    return this.body.applyTo(text).encodeToByteArray()
}

/** An edited body is held in memory as a whole; larger ones go to the app as they are. */
const val MAX_EDITED_BODY = 10 * 1024 * 1024
const val BODY_TOO_LARGE = "Body > 10 MB"

const val INVALID_DELAY = "Invalid delay"

const val INVALID_STATUS = "Status: 200–599"

fun notEditable(contentType: String?) = MockException("Can't edit ${contentType ?: "unknown type"}")

/** These describe the body as the server sent it. The client works out its own for a body from Axer. */
private val BODY_HEADERS = listOf("Content-Length", "Content-Encoding", "Transfer-Encoding")

/**
 * Headers to replace in the server's response; an empty value removes the header.
 * [isBodyEdited] also drops the headers that no longer fit the body.
 */
fun MockAction.Edit.headerChanges(isBodyEdited: Boolean): List<MockHeader> =
    if (isBodyEdited) headers.withoutBodyHeaders() + BODY_HEADERS.map { MockHeader(it, "") } else headers

fun List<MockHeader>.withoutBodyHeaders(): List<MockHeader> =
    filter { header -> BODY_HEADERS.none { it.equals(header.name, ignoreCase = true) } }

/** Bodies Axer can edit. An event stream may never end, so it is not one. */
fun isEditableContentType(contentType: String?): Boolean {
    val type = contentType?.substringBefore(';')?.trim()?.lowercase() ?: return true
    if (type == "text/event-stream") return false
    return type.startsWith("text/") || listOf("json", "xml", "javascript", "graphql", "x-www-form-urlencoded").any { it in type }
}
