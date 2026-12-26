package io.github.orioneee.internal.domain.mock

import io.ktor.http.Url
import io.ktor.http.decodeURLQueryComponent

/**
 * `host/path?query`, where `*` stands for any text.
 *
 * - An empty pattern matches everything; one that starts with `/` matches any host.
 * - A scheme (`https://`) is accepted and ignored.
 * - Without `?` the query doesn't matter. With it, the request must have the listed parameters,
 *   in any order and among others.
 */
class UrlPattern(pattern: String) {
    private val text = pattern.trim().withoutScheme()
    private val address = text.substringBefore('?')
    private val query = text.substringAfter('?', "").split('&').filter { it.isNotEmpty() }

    /** How many texts [redirect] can put in place of `*`. */
    private val wildcards: Int = address.count { it == '*' } + if ('/' in address) 0 else 1

    fun matches(host: String, path: String): Boolean {
        if (text.isEmpty()) return true
        if (captures(host, path) == null) return false
        if (query.isEmpty()) return true
        val parameters = path.substringAfter('?', "").split('&')
        return query.all { expected -> parameters.any { glob(expected, it) != null || glob(expected, it.decoded()) != null } }
    }

    /** What each `*` of the address stands for, or null when it doesn't match. A host alone ends with `/` and one more `*`. */
    private fun captures(host: String, path: String): List<String>? {
        val requestPath = path.substringBefore('?').ifEmpty { "/" }
        return when {
            address.isEmpty() -> listOf(requestPath.drop(1))
            address.startsWith("/") -> glob(address, requestPath)
            // A host alone stands for all of its requests.
            '/' !in address -> glob(address, host, ignoreCase = true)?.plus(requestPath.drop(1)) ?: glob(address, host + requestPath)
            else -> glob(address.substringBefore('/').lowercase() + "/" + address.substringAfter('/'), host.lowercase() + requestPath)
        }
    }

    /**
     * The address a matching request goes to instead:
     *
     * - `https://host:port` keeps the path; without a scheme it is the request's own.
     * - `host/path` replaces the path too, `/path` only the path. Each `*` is the text of one in the pattern, counted from the end.
     * - The query is kept, unless [target] has one.
     */
    fun redirect(target: String, scheme: String, host: String, path: String): String {
        val to = target.trim()
        val newAddress = to.withoutScheme().substringBefore('?')
        val newHost = newAddress.substringBefore('/').ifEmpty { host }
        val newPath = newAddress.substringAfter('/', "")
        val query = (if ('?' in to) to else path).substringAfter('?', "")
        return buildString {
            append(to.scheme()?.lowercase() ?: scheme).append("://").append(newHost)
            if (newPath.isEmpty()) {
                append(path.substringBefore('?').ifEmpty { "/" })
            } else {
                val parts = newPath.split('*')
                val texts = captures(host, path).orEmpty().takeLast(parts.size - 1)
                append('/')
                parts.forEachIndexed { i, part -> append(part).append(texts.getOrNull(i).takeIf { i < parts.lastIndex }.orEmpty()) }
            }
            if (query.isNotEmpty()) append('?').append(query)
        }
    }

    /** Why requests can't be sent to [target], or null. */
    fun redirectProblem(target: String): String? {
        val to = target.trim()
        val newAddress = to.withoutScheme().substringBefore('?')
        val scheme = to.scheme()
        val isValid = to.isNotEmpty() && newAddress.isNotEmpty() && to.all { it in '!'..'~' } &&
            (scheme == null || scheme.lowercase() in listOf("http", "https") && !newAddress.startsWith("/")) &&
            '*' !in newAddress.substringBefore('/') &&
            runCatching { Url(redirect(to, "https", "localhost", "/")) }.isSuccess
        return when {
            !isValid -> "Invalid redirect URL"
            newAddress.count { it == '*' } > wildcards -> "Redirect URL has more * than URL"
            else -> null
        }
    }

    private companion object {
        fun String.scheme(): String? =
            if ("://" in this) substringBefore("://").takeIf { '/' !in it && '?' !in it } else null

        fun String.withoutScheme(): String = scheme()?.let { substring(it.length + 3) } ?: this

        fun String.decoded(): String = runCatching { decodeURLQueryComponent() }.getOrDefault(this)

        /** The text of each `*`, or null. Linear in practice and safe for any pattern, unlike a regex built from user input. */
        fun glob(pattern: String, text: String, ignoreCase: Boolean = false): List<String>? {
            val found = mutableListOf<String>()
            var p = 0
            var t = 0
            var star = -1
            var start = 0
            var resume = 0
            while (t < text.length) {
                when {
                    p < pattern.length && pattern[p] == '*' -> {
                        if (star >= 0) found += text.substring(start, resume)
                        star = p++
                        start = t
                        resume = t
                    }
                    p < pattern.length && pattern[p].equals(text[t], ignoreCase) -> {
                        p++
                        t++
                    }
                    star >= 0 -> {
                        p = star + 1
                        t = ++resume
                    }
                    else -> return null
                }
            }
            if (star >= 0) found += text.substring(start, resume)
            while (p < pattern.length && pattern[p] == '*') {
                found += ""
                p++
            }
            return found.takeIf { p == pattern.length }
        }
    }
}
