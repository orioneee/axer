package io.github.orioneee.internal.utils

import io.github.orioneee.axer.generated.configs.BuildKonfig
import io.github.orioneee.internal.domain.mock.describe
import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.data.WebSocketMessage
import io.github.orioneee.internal.domain.requests.formatters.BodyType
import io.ktor.http.parseQueryString
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.random.Random
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@Serializable
internal data class HarFile(
    val log: HarLog
)

@Serializable
internal data class HarLog(
    val version: String = "1.2",
    val creator: HarCreator = HarCreator(),
    val entries: List<HarEntry>
)

@Serializable
internal data class HarCreator(
    val name: String = "Axer",
    val version: String = BuildKonfig.VERSION_NAME
)

@Serializable
internal data class HarEntry(
    val startedDateTime: String,
    val time: Long,
    val request: HarRequest,
    val response: HarResponse,
    val cache: JsonObject = JsonObject(emptyMap()),
    val timings: HarTimings,
    /** Chrome DevTools' extension for WebSocket frames. */
    @SerialName("_webSocketMessages")
    val webSocketMessages: List<HarWebSocketMessage>? = null,
    val comment: String? = null,
)

@Serializable
internal data class HarWebSocketMessage(
    /** "send" or "receive". */
    val type: String,
    /** Seconds since the epoch. */
    val time: Double,
    /** 1 for text, 2 for binary (Base64 in [data]). */
    val opcode: Int,
    val data: String,
)

@Serializable
internal data class HarRequest(
    val method: String,
    val url: String,
    val httpVersion: String = "HTTP/1.1",
    val cookies: List<HarCookie> = emptyList(),
    val headers: List<HarHeader>,
    val queryString: List<HarQueryParam> = emptyList(),
    val postData: HarPostData? = null,
    val headersSize: Int = -1,
    val bodySize: Long
)

@Serializable
internal data class HarResponse(
    val status: Int,
    val statusText: String = "",
    val httpVersion: String = "HTTP/1.1",
    val cookies: List<HarCookie> = emptyList(),
    val headers: List<HarHeader>,
    val content: HarContent,
    val redirectURL: String = "",
    val headersSize: Int = -1,
    val bodySize: Long
)

@Serializable
internal data class HarHeader(val name: String, val value: String)

@Serializable
internal data class HarCookie(val name: String, val value: String)

@Serializable
internal data class HarQueryParam(val name: String, val value: String)

@Serializable
internal data class HarPostData(
    val mimeType: String = "application/octet-stream",
    val text: String
)

@Serializable
internal data class HarContent(
    val size: Long,
    val mimeType: String,
    val text: String? = null,
    val encoding: String? = null
)

@Serializable
internal data class HarTimings(
    val send: Long = 0,
    val wait: Long = 0,
    val receive: Long = 0
)

private fun Map<String, String>.headerValue(name: String): String? =
    entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

/** UTF-8 text, or null if the bytes are not valid UTF-8 (binary). */
private fun ByteArray.asUtf8OrNull(): String? = try {
    decodeToString(throwOnInvalidSequence = true)
} catch (_: CharacterCodingException) {
    null
}

private fun String.toHarCookies(): List<HarCookie> = split(';').mapNotNull { part ->
    val name = part.substringBefore('=').trim()
    if (name.isEmpty()) null else HarCookie(name, part.substringAfter('=', "").trim())
}

@OptIn(ExperimentalTime::class, ExperimentalEncodingApi::class)
internal fun WebSocketMessage.toHar() = HarWebSocketMessage(
    type = if (isOutgoing) "send" else "receive",
    time = time / 1000.0,
    opcode = if (isBinary) 2 else 1,
    data = payload,
)

private class HarText(val text: String, val isBase64: Boolean)

private val TransactionFull.isImageResponse: Boolean
    get() = responseDefaultType == BodyType.IMAGE

private fun ByteArray.toHarText(isImage: Boolean = false): HarText {
    val text = if (isImage) null else asUtf8OrNull()
    return HarText(text ?: Base64.Default.encode(this), isBase64 = text == null)
}

private fun TransactionFull.toHarEntry(
    messages: List<WebSocketMessage>?,
    requestText: HarText? = requestBody?.toHarText(),
    responseText: HarText? = responseBody?.toHarText(isImageResponse),
): HarEntry {
    val started = Instant.fromEpochMilliseconds(sendTime).toString()
    val query = path.substringAfter('?', "")
    val queryParams = if (query.isEmpty()) emptyList() else {
        parseQueryString(query).entries().flatMap { (name, values) ->
            values.map { HarQueryParam(name, it) }
        }
    }

    val request = HarRequest(
        method = method,
        url = fullUrl,
        cookies = requestHeaders.headerValue("Cookie")?.toHarCookies().orEmpty(),
        headers = requestHeaders.map { HarHeader(it.key, it.value) },
        queryString = queryParams,
        bodySize = requestBody?.size?.toLong() ?: 0L,
        postData = requestText?.let {
            HarPostData(
                mimeType = requestHeaders.headerValue("Content-Type") ?: "application/octet-stream",
                // HAR 1.2 postData has no encoding field: binary goes as base64 text.
                text = it.text
            )
        }
    )

    val response = HarResponse(
        status = responseStatus ?: 0,
        headers = responseHeaders.map { HarHeader(it.key, it.value) },
        content = HarContent(
            size = responseBody?.size?.toLong() ?: 0L,
            mimeType = responseHeaders.headerValue("Content-Type") ?: "application/octet-stream",
            text = responseText?.text,
            encoding = if (responseText?.isBase64 == true) "base64" else null
        ),
        bodySize = responseBody?.size?.toLong() ?: 0L
    )

    val timings = HarTimings(
        wait = totalTime
    )

    return HarEntry(
        startedDateTime = started,
        time = totalTime,
        request = request,
        response = response,
        timings = timings,
        webSocketMessages = messages?.map { it.toHar() },
        comment = mock?.describe(),
    )
}

internal fun List<TransactionFull>.toHarFile(
    webSocketMessages: Map<Long, List<WebSocketMessage>> = emptyMap(),
): HarFile {
    return HarFile(
        log = HarLog(
            entries = this.map { it.toHarEntry(webSocketMessages[it.id]) }
        )
    )
}

/** HAR 1.2 requires fields that have default values here, so they must be encoded. */
internal val HarJson = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = false
}

class HarSource(
    val request: TransactionFull,
    val messages: List<WebSocketMessage>? = null,
)

internal suspend fun streamHarJson(
    requests: Flow<HarSource>,
    write: (String) -> Unit
) {
    write("{\"log\":{\"version\":\"1.2\",\"creator\":{\"name\":\"Axer\",\"version\":\"")
    write(BuildKonfig.VERSION_NAME)
    write("\"},\"entries\":[")
    requests.collectIndexed { index, source ->
        if (index > 0) write(",")
        writeEntry(source, write)
    }
    write("]}}")
}

private const val BASE64_STEP = 3 * 64 * 1024

private suspend fun writeEntry(source: HarSource, write: (String) -> Unit) {
    val request = source.request
    val mark = "axer-body-${Random.nextLong()}"
    val requestText = request.requestBody?.let { HarText(mark, isBase64 = !it.isUtf8()) }
    val responseText = request.responseBody?.let { HarText(mark, isBase64 = request.isImageResponse || !it.isUtf8()) }
    val entry = request.toHarEntry(source.messages, requestText, responseText)
    val bodies = listOf(request.requestBody to requestText, request.responseBody to responseText)
        .filter { (body, _) -> body != null }
    HarJson.encodeToString(HarEntry.serializer(), entry).split(mark).forEachIndexed { index, json ->
        write(json)
        val (body, text) = bodies.getOrNull(index) ?: return@forEachIndexed
        if (body != null && text != null) writeBody(body, text.isBase64, write)
    }
}

private suspend fun writeBody(body: ByteArray, isBase64: Boolean, write: (String) -> Unit) {
    var from = 0
    while (from < body.size) {
        pauseForUi()
        val to = if (isBase64) minOf(from + BASE64_STEP, body.size) else body.textEnd(from)
        if (isBase64) {
            write(Base64.Default.encode(body, from, to))
        } else {
            val quoted = HarJson.encodeToString(body.decodeToString(from, to))
            write(quoted.substring(1, quoted.length - 1))
        }
        from = to
    }
}

private suspend fun ByteArray.isUtf8(): Boolean {
    var from = 0
    while (from < size) {
        pauseForUi()
        val to = textEnd(from)
        try {
            decodeToString(from, to, throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            return false
        }
        from = to
    }
    return true
}
