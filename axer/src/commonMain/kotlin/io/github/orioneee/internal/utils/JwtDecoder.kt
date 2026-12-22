package io.github.orioneee.internal.utils

import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.logger.formateAsDate
import io.ktor.http.decodeURLQueryComponent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private val JWT = Regex("(?:eyJ[A-Za-z0-9_-]+|\\b[pst]k(?=\\.eyJ))\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*")
private val MAPBOX_PREFIXES = setOf("pk", "sk", "tk")
private val TIME_CLAIMS = setOf("exp", "iat", "nbf", "auth_time")
private const val MAX_EPOCH_SECONDS = 253_402_300_799.0

internal class DecodedJwt(val place: String, private val header: JsonObject?, private val payload: JsonObject) {
    val title: String get() = if (header == null) "Mapbox token · $place" else "JWT · $place"

    val json: String
        get() = PRETTY_JSON.encodeToString(
            JsonObject.serializer(),
            if (header == null) payload else JsonObject(mapOf("header" to header, "payload" to payload)),
        )

    fun fields(now: Long): List<Pair<String, String>> = buildList {
        header?.forEach { (name, value) -> add(name to value.display()) }
        payload.forEach { (name, value) ->
            val seconds = (value as? JsonPrimitive)?.doubleOrNull
                ?.takeIf { name in TIME_CLAIMS && it in 0.0..MAX_EPOCH_SECONDS }
            if (seconds == null) {
                add(name to value.display())
            } else {
                val time = (seconds * 1000).toLong()
                val expired = if (name == "exp" && time <= now) ", expired" else ""
                add(name to "${time.formateAsDate()}$expired (${value.display()})")
            }
        }
    }

    private fun kotlinx.serialization.json.JsonElement.display(): String =
        (this as? JsonPrimitive)?.contentOrNull ?: toString()
}

internal fun TransactionFull.jwtTokens(response: Boolean): List<DecodedJwt> {
    val found = LinkedHashMap<String, String>()
    fun search(place: String, value: String) =
        JWT.findAll(value).forEach { if (it.value !in found) found[it.value] = place }

    (if (response) responseHeaders else requestHeaders).forEach { (name, value) -> search(name, value) }
    if (!response) {
        path.substringAfter('?', "").split('&').forEach { parameter ->
            val value = parameter.substringAfter('=', "")
            search(parameter.substringBefore('='), runCatching { value.decodeURLQueryComponent() }.getOrDefault(value))
        }
    }
    return found.mapNotNull { (token, place) -> decodeJwt(place, token) }
}

internal fun decodeJwt(place: String, token: String): DecodedJwt? {
    val parts = token.split('.')
    if (parts.size != 3) return null
    val header = if (parts[0] in MAPBOX_PREFIXES) null else decodePart(parts[0]) ?: return null
    return DecodedJwt(place, header, decodePart(parts[1]) ?: return null)
}

@OptIn(ExperimentalEncodingApi::class)
private fun decodePart(part: String): JsonObject? = runCatching {
    val bytes = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(part)
    Json.parseToJsonElement(bytes.decodeToString()) as? JsonObject
}.getOrNull()
