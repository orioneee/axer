package io.github.orioneee.internal.utils

import io.github.orioneee.internal.domain.requests.data.TransactionFull
import io.github.orioneee.internal.domain.requests.formatters.BODY_TOO_LARGE_PREFIX
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** curl works these out itself; the recorded values could contradict what it sends. */
private val HEADERS_SET_BY_CURL = setOf("content-length", "transfer-encoding", "connection")

private val COMPRESSIONS = setOf("gzip", "deflate", "br", "zstd")

private val UNCAPTURED_BODY = Regex("""\(.*request body.* is not captured\)""")

/** Stands in for a body Axer did not keep: curl reports the missing file instead of sending Axer's note. */
internal const val CURL_BODY_FILE = "request-body"

/** Whether [TransactionFull.requestBody] is Axer's note about the body and not the body. */
internal val TransactionFull.isRequestBodyMissing: Boolean
    get() {
        val body = requestBody?.takeIf { it.size < 200 }?.decodeToString() ?: return false
        return body.startsWith(BODY_TOO_LARGE_PREFIX) || UNCAPTURED_BODY.matches(body)
    }

/** The request as a command for a POSIX shell. */
@OptIn(ExperimentalEncodingApi::class)
internal fun TransactionFull.toCurl(): String {
    val body = requestBody?.takeIf { it.isNotEmpty() }
    val text = body?.asTextOrNull()
    val options = mutableListOf<String>()

    when {
        // With -X HEAD curl waits for a body that never comes.
        method == "HEAD" && body == null -> options += "--head"
        method != "GET" || body != null -> options += "-X ${method.shellQuoted()}"
    }
    // Otherwise curl expands brackets in the URL.
    if (fullUrl.any { it in "[]{}" }) options += "--globoff"

    requestHeaders.forEach { (name, value) ->
        when {
            name.lowercase() in HEADERS_SET_BY_CURL -> Unit
            name.equals("Host", ignoreCase = true) && value == host -> Unit
            name.equals("Accept-Encoding", ignoreCase = true) && value.isCompressed() -> options += "--compressed"
            // "Name:" would remove the header.
            value.isEmpty() -> options += "-H ${"$name;".shellQuoted()}"
            else -> options += "-H ${"$name: $value".shellQuoted()}"
        }
    }
    if (body != null && requestHeaders.keys.none { it.equals("Content-Type", ignoreCase = true) }) {
        // Otherwise curl declares the body a form.
        options += "-H 'Content-Type:'"
    }

    var input = ""
    when {
        body == null -> Unit
        isRequestBodyMissing -> options += "--data-binary '@$CURL_BODY_FILE'"
        text != null -> options += "--data-raw ${text.shellQuoted()}"
        else -> {
            input = "echo '${Base64.Default.encode(body)}' | base64 --decode | "
            options += "--data-binary @-"
        }
    }
    return (listOf("${input}curl ${fullUrl.shellQuoted()}") + options).joinToString(" \\\n  ")
}

private fun String.isCompressed() = split(',').any { it.substringBefore(';').trim().lowercase() in COMPRESSIONS }

/** Null for bytes a shell argument can't hold. */
private fun ByteArray.asTextOrNull(): String? = try {
    decodeToString(throwOnInvalidSequence = true).takeIf { '\u0000' !in it }
} catch (_: CharacterCodingException) {
    null
}

private fun String.shellQuoted() = "'" + replace("'", "'\\''") + "'"
